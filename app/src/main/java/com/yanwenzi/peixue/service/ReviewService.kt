package com.yanwenzi.peixue.service

import com.yanwenzi.peixue.ai.AiMessage
import com.yanwenzi.peixue.ai.ChatCompletionRequest
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.data.db.MessageDao
import com.yanwenzi.peixue.data.db.PlanDao
import com.yanwenzi.peixue.data.db.PomodoroDao
import com.yanwenzi.peixue.data.db.ReviewDao
import com.yanwenzi.peixue.data.db.TaskDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.domain.memory.MemoryEngine
import com.yanwenzi.peixue.domain.model.MemoryQuery
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.Review
import com.yanwenzi.peixue.domain.model.ReviewKind
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.domain.plan.StudyPlanEngine
import com.yanwenzi.peixue.domain.review.ReviewEngine
import com.yanwenzi.peixue.domain.repository.MemoryRepository
import com.yanwenzi.peixue.domain.repository.PersonaRepository
import com.yanwenzi.peixue.domain.repository.ReviewRepository
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import java.util.UUID

/**
 * B6 review orchestration: short round review answers, long review with daily summary stored to
 * memory, and the end-of-day settlement review.
 */
class ReviewService(
    private val reviewRepository: ReviewRepository,
    private val reviewDao: ReviewDao,
    private val taskDao: TaskDao,
    private val planDao: PlanDao,
    private val messageDao: MessageDao,
    private val pomodoroDao: PomodoroDao,
    private val memoryRepository: MemoryRepository,
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    private val client: OpenAiCompatibleClient,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    /** 30s–1min short review: one focused follow-up question / response after a pomodoro round. */
    suspend fun shortReviewReply(taskTitle: String?, minutes: Int?, userAnswer: String? = null): String {
        val persona = personaRepository.observeActivePersona().first() ?: return ReviewEngine.SHORT_QUESTIONS.first()
        val settings = settingsRepository.getSettings()
        if (settings.api.baseUrl.isBlank() || settings.api.apiKey.isBlank() || settings.api.model.isBlank()) {
            return ReviewEngine.SHORT_QUESTIONS.first()
        }
        val prompt = ReviewEngine.buildShortReviewPrompt(persona, taskTitle, minutes, userAnswer)
        val raw = client.chat(
            api = settings.api,
            request = ChatCompletionRequest(
                model = settings.api.model,
                messages = listOf(AiMessage.system(persona.systemPrompt), AiMessage.user(prompt)),
                stream = false,
                temperature = 0.6,
                maxTokens = 200,
            ),
        ).content
        return ReviewEngine.parseShortReview(raw)
    }

    /**
     * 3–5min long review + daily summary saved to memory.
     * @param trigger "today_stop", "segment_end" (long) or "daily_settlement" (daily summary).
     */
    suspend fun completeLongReview(
        trigger: String,
        personaId: String? = null,
        sessionId: String? = null,
        date: LocalDate = clock().atZone(zone).toLocalDate(),
    ): Review? {
        val persona = personaId?.let { personaRepository.getPersona(it) }
            ?: personaRepository.observeActivePersona().first()
            ?: return null
        val settings = settingsRepository.getSettings()
        if (settings.api.baseUrl.isBlank() || settings.api.apiKey.isBlank() || settings.api.model.isBlank()) return null

        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val records = pomodoroDao.getAll().filter { it.startDate >= dayStart && it.startDate < dayEnd }
        val minutes = records.sumOf { it.minutes }
        val plan = planDao.getForDate(date.toEpochDay())?.let { taskDao.getByPlan(it.id) }.orEmpty()
        val messages = messageDao.getAll()
            .filter { it.createdAt in dayStart until dayEnd && it.role != MessageRole.SYSTEM.name && it.content.isNotBlank() }
            .map { it.toDomain() }
        val digest = messages.joinToString("\n") { message ->
            val who = if (message.role == MessageRole.USER) "用户" else "我"
            "$who：${message.content.take(200)}"
        }
        val studySummary = "专注 $minutes 分钟（${records.size} 个番茄）"
        val tasksSummary = if (plan.isEmpty()) "（无待办记录）" else StudyPlanEngine.tasksToPromptSummary(
            plan.map { it.toDomain() },
        )
        val prompt = ReviewEngine.buildLongReviewPrompt(
            persona = persona,
            date = date.toString(),
            studySummary = studySummary,
            tasksSummary = tasksSummary,
            conversationDigest = digest,
            trigger = trigger,
        )
        val raw = client.chat(
            api = settings.api,
            request = ChatCompletionRequest(
                model = settings.api.model,
                messages = listOf(
                    AiMessage.system("你是${persona.name}，负责写复盘。只输出合法 JSON。"),
                    AiMessage.user(prompt),
                ),
                stream = false,
                temperature = 0.5,
            ),
        ).content
        val now = clock()
        val reviewId = idFactory()
        val parsed = ReviewEngine.parseLongReview(raw, now, reviewId, includeMemories = true, idFactory = idFactory)
        val kind = when (trigger) {
            "daily_settlement" -> ReviewKind.DAILY_SUMMARY
            else -> ReviewKind.LONG
        }
        val review = Review(
            id = reviewId,
            sessionId = sessionId,
            kind = kind,
            text = parsed.text,
            answers = mapOf("trigger" to trigger, "summary" to parsed.summary),
            createdAt = now,
        )
        reviewRepository.upsertReview(review)
        if (parsed.memoryItems.isNotEmpty()) {
            val existing = memoryRepository.search(MemoryQuery(limit = 50))
            val merged = MemoryEngine.mergeWithExisting(parsed.memoryItems, existing, now)
            merged.forEach { memoryRepository.upsertMemory(it) }
        }
        return review
    }

    suspend fun dailyReview(date: LocalDate): Review? = reviewDao.getDailyKind(
        ReviewKind.DAILY_SUMMARY.name,
        date.atStartOfDay(zone).toInstant().toEpochMilli(),
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
    )?.toDomain()
}
