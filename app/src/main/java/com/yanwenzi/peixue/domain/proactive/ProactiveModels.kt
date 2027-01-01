package com.yanwenzi.peixue.domain.proactive

import com.yanwenzi.peixue.domain.model.CheckInMode
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.PersonaState
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

enum class ProactiveTrigger { PRE_STUDY, CHECK_IN, STUCK, SCHEDULED_CHECK }

data class ProactiveEvent(
    val id: String,
    val personaId: String,
    val trigger: ProactiveTrigger,
    val at: Instant,
    val delivered: Boolean,
    val reason: String? = null,
    val messageId: String? = null,
    val replied: Boolean = false,
    val epochDay: Long,
)

data class ProactiveDecision(
    val deliver: Boolean,
    val reason: String,
    val deferUntil: Instant? = null,
)

data class ProactiveInput(
    val now: Instant,
    val trigger: ProactiveTrigger,
    val quietHoursStart: LocalTime,
    val quietHoursEnd: LocalTime,
    val dailyBudget: Int,
    /** Events of this persona from the last 24h (delivered + silenced), ascending by time. */
    val events: List<ProactiveEvent>,
    val lastUserMessageAt: Instant?,
    val lastStudySignalAt: Instant?,
    val hasOpenStudySession: Boolean,
    val checkInMode: CheckInMode,
    val customIntervalMinutes: Int,
    val activeExpectationExpiresAt: Instant? = null,
    val preStudyAlreadyDeliveredToday: Boolean = false,
)

data class ProactiveHealth(
    val delivered24h: Int,
    val replied24h: Int,
    val silenced24h: Int,
    val replyRate: Float,
    val lastDeliveredAt: Instant?,
)

/**
 * B5 frequency governance: quiet hours (defer only), daily budget split into morning/noon/evening
 * segments, unreplied auto pause, cooldown, afterglow, expectation slot and deterministic silence.
 */
object ProactiveGovernor {
    const val BASE_COOLDOWN_MINUTES = 30L
    const val UNREPLIED_REPLY_WINDOW_MINUTES = 45L
    const val AFTERGLOW_HARD_MINUTES = 15L
    const val AFTERGLOW_SOFT_MINUTES = 45L
    const val UNREPLIED_PAUSE_THRESHOLD = 2
    const val SKIP_COOLDOWN_MINUTES = 10L
    const val EXPECTATION_MIN_TTL_MINUTES = 20L
    const val EXPECTATION_MAX_TTL_MINUTES = 45L
    const val TOMATO_SIGNAL_FRESH_MINUTES = 15L

    fun decide(input: ProactiveInput): ProactiveDecision {
        // User-initiated call for help always goes through: never silence "学不动了".
        if (input.trigger == ProactiveTrigger.STUCK) {
            return ProactiveDecision(deliver = true, reason = "user_initiated")
        }

        val zone = ZoneId.systemDefault()
        val nowTime = input.now.atZone(zone).toLocalTime()
        if (isQuietHour(nowTime, input.quietHoursStart, input.quietHoursEnd)) {
            return ProactiveDecision(
                deliver = false,
                reason = "quiet_hours",
                deferUntil = quietHoursEndInstant(input.now, input.quietHoursEnd, zone),
            )
        }

        // Deterministic silence: only check in when there is real study activity.
        if (input.trigger == ProactiveTrigger.CHECK_IN || input.trigger == ProactiveTrigger.SCHEDULED_CHECK) {
            val studyActive = input.hasOpenStudySession || withinMinutes(input.lastStudySignalAt, input.now, TOMATO_SIGNAL_FRESH_MINUTES)
            if (!studyActive) {
                return ProactiveDecision(deliver = false, reason = "no_study_activity")
            }
            if (input.checkInMode == CheckInMode.CUSTOM_INTERVAL) {
                val interval = input.customIntervalMinutes.coerceAtLeast(5).toLong()
                val lastTouch = maxOfNullable(input.lastStudySignalAt, input.events.noneOrNull { it.delivered }?.at)
                if (lastTouch != null && !withinMinutes(lastTouch, input.now, interval)) {
                    return ProactiveDecision(deliver = false, reason = "interval_not_reached")
                }
            }
        }

        if (input.trigger == ProactiveTrigger.PRE_STUDY && input.preStudyAlreadyDeliveredToday) {
            return ProactiveDecision(deliver = false, reason = "already_delivered_today")
        }

        // Expectation slot: still waiting for the user to answer a pending expectation -> stay silent.
        val expectation = input.activeExpectationExpiresAt
        if (expectation != null && input.now < expectation) {
            return ProactiveDecision(deliver = false, reason = "expectation_pending")
        }

        // Afterglow after a user message: don't interrupt an ongoing conversation.
        val sinceUser = input.lastUserMessageAt?.let { Duration.between(it, input.now).toMinutes() }
        if (sinceUser != null) {
            if (sinceUser < AFTERGLOW_HARD_MINUTES) {
                return ProactiveDecision(deliver = false, reason = "afterglow")
            }
            if (sinceUser < AFTERGLOW_SOFT_MINUTES && input.trigger != ProactiveTrigger.PRE_STUDY) {
                return ProactiveDecision(deliver = false, reason = "afterglow_soft")
            }
        }

        val delivered = input.events.filter { it.delivered }
        val lastDelivered = delivered.maxByOrNull { it.at }
        if (lastDelivered != null) {
            val sinceDelivered = Duration.between(lastDelivered.at, input.now).toMinutes()
            if (sinceDelivered < BASE_COOLDOWN_MINUTES) {
                return ProactiveDecision(deliver = false, reason = "cooldown")
            }
            if (!lastDelivered.replied && sinceDelivered < UNREPLIED_REPLY_WINDOW_MINUTES) {
                return ProactiveDecision(deliver = false, reason = "awaiting_reply_cooldown")
            }
        }

        val unrepliedTrailing = delivered.sortedByDescending { it.at }.takeWhile { !it.replied }.size
        if (unrepliedTrailing >= UNREPLIED_PAUSE_THRESHOLD) {
            return ProactiveDecision(deliver = false, reason = "unreplied_pause")
        }

        // Skip cooldown: after a recent silence decision, don't re-evaluate on every wake-up.
        val lastEvent = input.events.maxByOrNull { it.at }
        if (lastEvent != null && !lastEvent.delivered &&
            lastEvent.reason != "quiet_hours" &&
            Duration.between(lastEvent.at, input.now).toMinutes() < SKIP_COOLDOWN_MINUTES
        ) {
            return ProactiveDecision(deliver = false, reason = "skip_cooldown")
        }

        // Daily budget split across morning / afternoon / evening-ish segments.
        if (input.dailyBudget <= 0) return ProactiveDecision(deliver = false, reason = "daily_budget_zero")
        val today = input.now.atZone(zone).toLocalDate().toEpochDay()
        val deliveredToday = delivered.filter { it.epochDay == today }
        if (deliveredToday.size >= input.dailyBudget) {
            return ProactiveDecision(deliver = false, reason = "daily_budget")
        }
        val segment = segmentOf(input.now.atZone(zone).hour)
        val segmentCap = maxOf(1, (input.dailyBudget + 2) / 3)
        val segmentCount = deliveredToday.count { segmentOf(it.at.atZone(zone).hour) == segment }
        if (segmentCount >= segmentCap) {
            return ProactiveDecision(deliver = false, reason = "segment_budget")
        }

        return ProactiveDecision(deliver = true, reason = "deliver")
    }

    fun isQuietHour(now: LocalTime, start: LocalTime, end: LocalTime): Boolean {
        if (start == end) return false
        return if (start < end) {
            !now.isBefore(start) && now.isBefore(end)
        } else {
            // crosses midnight, e.g. 23:00 -> 07:00
            !now.isBefore(start) || now.isBefore(end)
        }
    }

    fun quietHoursEndInstant(now: Instant, end: LocalTime, zone: ZoneId): Instant {
        val zoned = now.atZone(zone)
        var endAt = zoned.toLocalDate().atTime(end).atZone(zone)
        if (!endAt.toInstant().isAfter(now)) endAt = zoned.toLocalDate().plusDays(1).atTime(end).atZone(zone)
        return endAt.toInstant()
    }

    fun segmentOf(hour: Int): Int = when (hour) {
        in 5..11 -> 0 // morning
        in 12..17 -> 1 // afternoon
        else -> 2 // evening / late night
    }

    fun expectationExpiry(createdAt: Instant, ttlMinutes: Long = 30L): Instant =
        createdAt.plus(Duration.ofMinutes(ttlMinutes.coerceIn(EXPECTATION_MIN_TTL_MINUTES, EXPECTATION_MAX_TTL_MINUTES)))

    fun health(events: List<ProactiveEvent>): ProactiveHealth {
        val delivered = events.filter { it.delivered }
        val replied = delivered.count { it.replied }
        return ProactiveHealth(
            delivered24h = delivered.size,
            replied24h = replied,
            silenced24h = events.size - delivered.size,
            replyRate = if (delivered.isEmpty()) 0f else replied.toFloat() / delivered.size,
            lastDeliveredAt = delivered.maxByOrNull { it.at }?.at,
        )
    }

    private fun withinMinutes(instant: Instant?, now: Instant, minutes: Long): Boolean {
        if (instant == null) return false
        val diff = Duration.between(instant, now).toMinutes()
        return diff in 0..minutes
    }

    private fun maxOfNullable(a: Instant?, b: Instant?): Instant? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    private inline fun <T> List<T>.noneOrNull(predicate: (T) -> Boolean): T? = lastOrNull(predicate)
}

/** Prompt builders for the three touchpoints. */
object ProactivePrompts {
    fun build(
        trigger: ProactiveTrigger,
        persona: Persona,
        state: PersonaState,
        contextLine: String,
        lastUserMessage: String? = null,
    ): String = buildString {
        appendLine("你是${persona.name}。现在是 App 的主动触点时刻（类型：${trigger.name}）。请写一条发给用户的消息。")
        appendLine("要求：不超过 60 字；自然、有分寸，不评判、不催促；只输出要发送的消息正文。")
        appendLine("关系阶段：${state.relationship.milestone.name}；${com.yanwenzi.peixue.domain.companion.AffectDynamics.describe(state.emotion)}")
        when (trigger) {
            ProactiveTrigger.PRE_STUDY ->
                appendLine("场景：到了学习时段。先打个招呼，再邀请用户一起把今天/这个时段要学什么定下来（可以结合历史和当前任务清单）。")
            ProactiveTrigger.CHECK_IN, ProactiveTrigger.SCHEDULED_CHECK ->
                appendLine("场景：学习中探班。根据下面的学习状态给一句简短的关心或提醒（喝水、活动一下、别硬撑），不要打断太久。")
            ProactiveTrigger.STUCK ->
                appendLine("场景：用户点了「学不动了」。先共情一两句，再给出四个最小可行选项：再学 10 分钟 / 换一科 / 休息 5 分钟 / 今天到此为止。语气要像真的站在用户这边。")
        }
        if (!contextLine.isBlank()) appendLine("当前状态：$contextLine")
        if (!lastUserMessage.isNullOrBlank()) appendLine("用户最近的话：${lastUserMessage.take(300)}")
    }
}
