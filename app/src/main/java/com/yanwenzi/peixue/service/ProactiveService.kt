package com.yanwenzi.peixue.service

import com.yanwenzi.peixue.ai.AiException
import com.yanwenzi.peixue.ai.AiMessage
import com.yanwenzi.peixue.ai.ChatCompletionRequest
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.data.db.MessageDao
import com.yanwenzi.peixue.data.db.PersonaDao
import com.yanwenzi.peixue.data.db.PlanDao
import com.yanwenzi.peixue.data.db.PomodoroDao
import com.yanwenzi.peixue.data.db.ProactiveDao
import com.yanwenzi.peixue.data.db.SessionDao
import com.yanwenzi.peixue.data.db.TaskDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageKind
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.plan.StudyPlanEngine
import com.yanwenzi.peixue.domain.proactive.ProactiveDecision
import com.yanwenzi.peixue.domain.proactive.ProactiveEvent
import com.yanwenzi.peixue.domain.proactive.ProactiveGovernor
import com.yanwenzi.peixue.domain.proactive.ProactiveInput
import com.yanwenzi.peixue.domain.proactive.ProactivePrompts
import com.yanwenzi.peixue.domain.proactive.ProactiveTrigger
import com.yanwenzi.peixue.domain.repository.PersonaRepository
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

interface ProactiveNotifier {
    suspend fun notify(title: String, body: String, messageId: String)
}

object NoOpProactiveNotifier : ProactiveNotifier {
    override suspend fun notify(title: String, body: String, messageId: String) = Unit
}

sealed interface ProactiveResult {
    data class Delivered(val event: ProactiveEvent, val message: Message) : ProactiveResult
    data class Silenced(val decision: ProactiveDecision, val event: ProactiveEvent) : ProactiveResult
    data class Failed(val trigger: ProactiveTrigger, val message: String, val event: ProactiveEvent?) : ProactiveResult
}

/**
 * B5 proactive engine runtime: three touchpoints (pre-study, check-in, "学不动了"), frequency
 * governance (daily budget / quiet hours / unanswered pause / cooldown / afterglow / expectation
 * slot / deterministic silence), delivery into the global message timeline and notifications.
 */
class ProactiveService(
    private val proactiveDao: ProactiveDao,
    private val messageDao: MessageDao,
    private val personaDao: PersonaDao,
    private val personaRepository: PersonaRepository,
    private val sessionDao: SessionDao,
    private val pomodoroDao: PomodoroDao,
    private val planDao: PlanDao,
    private val taskDao: TaskDao,
    private val settingsRepository: SettingsRepository,
    private val client: OpenAiCompatibleClient,
    private val notifier: ProactiveNotifier = NoOpProactiveNotifier,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    suspend fun evaluate(
        trigger: ProactiveTrigger,
        userTextForStuck: String? = null,
        personaIdOverride: String? = null,
    ): ProactiveResult {
        val now = clock()
        val settings = settingsRepository.getSettings()
        val persona = personaIdOverride?.let { personaDao.getById(it)?.toDomain() }
            ?: personaRepository.observeActivePersona().first()
            ?: return ProactiveResult.Failed(trigger, "还没有可用的人格", null)
        val stateEntity = personaDao.getState(persona.id)
        val state = stateEntity?.toDomain() ?: PersonaState(persona.id)

        val since = now.minus(Duration.ofHours(24)).toEpochMilli()
        val events = proactiveDao.getEventsSince(persona.id, since).map { it.toDomain() }
        val todayEpochDay = now.atZone(zone).toLocalDate().toEpochDay()
        val recentMessages = messageDao.getRecent(40).map { it.toDomain() }
        val lastUserMessage = recentMessages.filter { it.role == MessageRole.USER }.maxByOrNull { it.createdAt }
        val openSession = sessionDao.getOpenSession()
        val latestSession = sessionDao.getLatestBetween(since, now.toEpochMilli() + 1)
        val lastStudySignalAt = listOfNotNull(
            openSession?.let { Instant.ofEpochMilli(it.startAt) },
            latestSession?.let { Instant.ofEpochMilli(it.endAt ?: it.startAt) },
        ).maxOrNull()
        val preStudyToday = events.any {
            it.delivered && it.trigger == ProactiveTrigger.PRE_STUDY && it.epochDay == todayEpochDay
        }
        val input = ProactiveInput(
            now = now,
            trigger = trigger,
            quietHoursStart = settings.checkIn.quietHoursStart,
            quietHoursEnd = settings.checkIn.quietHoursEnd,
            dailyBudget = settings.checkIn.dailyBudget,
            events = events,
            lastUserMessageAt = lastUserMessage?.createdAt,
            lastStudySignalAt = lastStudySignalAt,
            hasOpenStudySession = openSession != null,
            checkInMode = settings.checkIn.mode,
            customIntervalMinutes = settings.checkIn.intervalMinutes,
            activeExpectationExpiresAt = state.activeExpectation?.expiresAt,
            preStudyAlreadyDeliveredToday = preStudyToday,
        )
        val decision = ProactiveGovernor.decide(input)
        if (!decision.deliver) {
            val event = ProactiveEvent(
                id = idFactory(),
                personaId = persona.id,
                trigger = trigger,
                at = now,
                delivered = false,
                reason = decision.reason,
                messageId = null,
                replied = false,
                epochDay = todayEpochDay,
            )
            proactiveDao.insert(event.toEntity())
            return ProactiveResult.Silenced(decision, event)
        }

        val contextLine = buildContextLine(trigger, settings.checkIn.mode.name, now, openSession?.remainingSeconds, settings)
        val prompt = ProactivePrompts.build(
            trigger = trigger,
            persona = persona,
            state = state,
            contextLine = contextLine,
            lastUserMessage = userTextForStuck ?: lastUserMessage?.content,
        )
        val reply: String = try {
            client.chat(
                api = settings.api,
                request = ChatCompletionRequest(
                    model = settings.api.model,
                    messages = listOf(
                        AiMessage.system(persona.systemPrompt),
                        AiMessage.user(prompt),
                    ),
                    stream = false,
                    temperature = 0.7,
                    maxTokens = 200,
                ),
            ).content.trim()
        } catch (e: AiException) {
            val event = ProactiveEvent(
                id = idFactory(),
                personaId = persona.id,
                trigger = trigger,
                at = now,
                delivered = false,
                reason = "llm_error:${e.kind.name}",
                messageId = null,
                replied = false,
                epochDay = todayEpochDay,
            )
            proactiveDao.insert(event.toEntity())
            return ProactiveResult.Failed(trigger, e.userMessage, event)
        } catch (e: Exception) {
            val event = ProactiveEvent(
                id = idFactory(),
                personaId = persona.id,
                trigger = trigger,
                at = now,
                delivered = false,
                reason = "error",
                messageId = null,
                replied = false,
                epochDay = todayEpochDay,
            )
            proactiveDao.insert(event.toEntity())
            return ProactiveResult.Failed(trigger, e.message ?: "主动消息生成失败", event)
        }
        if (reply.isBlank()) {
            val event = ProactiveEvent(
                id = idFactory(),
                personaId = persona.id,
                trigger = trigger,
                at = now,
                delivered = false,
                reason = "empty_reply",
                messageId = null,
                replied = false,
                epochDay = todayEpochDay,
            )
            proactiveDao.insert(event.toEntity())
            return ProactiveResult.Silenced(ProactiveDecision(false, "empty_reply"), event)
        }

        val message = Message(
            id = idFactory(),
            personaId = persona.id,
            role = MessageRole.ASSISTANT,
            content = reply.take(500),
            createdAt = now,
            kind = MessageKind.PROACTIVE,
            deliveryStatus = DeliveryStatus.SENT,
        )
        messageDao.upsert(message.toEntity())
        val event = ProactiveEvent(
            id = idFactory(),
            personaId = persona.id,
            trigger = trigger,
            at = now,
            delivered = true,
            reason = decision.reason,
            messageId = message.id,
            replied = false,
            epochDay = todayEpochDay,
        )
        proactiveDao.insert(event.toEntity())
        // Active expectation slot (TTL 20–45 min) after a pre-study/check-in proactive message.
        if (trigger == ProactiveTrigger.PRE_STUDY || trigger == ProactiveTrigger.CHECK_IN) {
            val expiresAt = ProactiveGovernor.expectationExpiry(now, 30L)
            val updated = state.copy(
                activeExpectation = com.yanwenzi.peixue.domain.model.ActiveExpectation(
                    text = reply.take(120),
                    createdAt = now,
                    expiresAt = expiresAt,
                ),
            )
            personaDao.upsertState(updated.toEntity(stateEntity?.dailyResetEpochDay ?: todayEpochDay))
        }
        runCatching { notifier.notify(persona.name, reply.take(120), message.id) }
        return ProactiveResult.Delivered(event, message)
    }

    suspend fun onStuck(userText: String, personaId: String? = null): ProactiveResult =
        evaluate(ProactiveTrigger.STUCK, userTextForStuck = userText, personaIdOverride = personaId)

    suspend fun healthMetrics(personaId: String): com.yanwenzi.peixue.domain.proactive.ProactiveHealth {
        val now = clock()
        val events = proactiveDao.getEventsSince(personaId, now.minus(Duration.ofHours(24)).toEpochMilli())
            .map { it.toDomain() }
        return ProactiveGovernor.health(events)
    }

    private suspend fun buildContextLine(
        trigger: ProactiveTrigger,
        checkInMode: String,
        now: Instant,
        openRemainingSeconds: Int?,
        settings: com.yanwenzi.peixue.domain.model.AppSettings,
    ): String {
        val local = now.atZone(zone)
        val date = local.toLocalDate()
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val records = pomodoroDao.getAll().filter { it.startDate >= dayStart && it.startDate < dayEnd }
        val todayMinutes = records.sumOf { it.minutes }
        val parts = ArrayList<String>()
        parts += "现在 ${local.toLocalTime().toString().take(5)}"
        parts += "今天已专注 $todayMinutes 分钟（${records.size} 个番茄）"
        if (openRemainingSeconds != null) parts += "当前番茄钟剩余约 ${(openRemainingSeconds + 59) / 60} 分钟"
        planDao.getForDate(date.toEpochDay())?.let { plan ->
            val tasks = taskDao.getByPlan(plan.id).map { it.toDomain() }
            val done = tasks.count { it.status == com.yanwenzi.peixue.domain.model.TaskStatus.DONE }
            parts += "今日待办 ${done}/${tasks.size} 完成"
            StudyPlanEngine.pickNextTask(tasks)?.let { parts += "下一项：${it.title}" }
        }
        if (trigger == ProactiveTrigger.PRE_STUDY) {
            val schedule = settings.studySchedules.firstOrNull { it.enabled && it.reminderEnabled }
            if (schedule != null) parts += "学习时段 ${schedule.start}–${schedule.end}"
        }
        parts += "探班模式：$checkInMode"
        return parts.joinToString("；")
    }
}
