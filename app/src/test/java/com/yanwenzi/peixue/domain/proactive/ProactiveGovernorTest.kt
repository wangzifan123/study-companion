package com.yanwenzi.peixue.domain.proactive

import com.yanwenzi.peixue.domain.model.CheckInMode
import com.yanwenzi.peixue.service.work.StudyWindowRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

class ProactiveGovernorTest {
    private val zone: ZoneId = ZoneId.systemDefault()
    private fun at(hour: Int, minute: Int = 0, dayOffset: Long = 0): Instant =
        Instant.parse("2026-06-01T00:00:00Z").atZone(zone).toLocalDate().plusDays(dayOffset)
            .atTime(hour, minute).atZone(zone).toInstant()

    private fun base(
        now: Instant = at(10),
        trigger: ProactiveTrigger = ProactiveTrigger.CHECK_IN,
        events: List<ProactiveEvent> = emptyList(),
        lastUserMessageAt: Instant? = null,
        lastStudySignalAt: Instant? = now.minusSeconds(120),
        hasOpenSession: Boolean = true,
        mode: CheckInMode = CheckInMode.FOLLOW_TOMATO,
        intervalMinutes: Int = 45,
        expectation: Instant? = null,
        preStudyDone: Boolean = false,
        dailyBudget: Int = 6,
    ) = ProactiveInput(
        now = now,
        trigger = trigger,
        quietHoursStart = LocalTime.of(23, 0),
        quietHoursEnd = LocalTime.of(7, 0),
        dailyBudget = dailyBudget,
        events = events,
        lastUserMessageAt = lastUserMessageAt,
        lastStudySignalAt = lastStudySignalAt,
        hasOpenStudySession = hasOpenSession,
        checkInMode = mode,
        customIntervalMinutes = intervalMinutes,
        activeExpectationExpiresAt = expectation,
        preStudyAlreadyDeliveredToday = preStudyDone,
    )

    private fun event(
        at: Instant,
        delivered: Boolean = true,
        replied: Boolean = false,
        reason: String? = null,
        epochDay: Long = at.atZone(zone).toLocalDate().toEpochDay(),
    ) = ProactiveEvent(
        id = "e-${at.toEpochMilli()}",
        personaId = "p",
        trigger = ProactiveTrigger.CHECK_IN,
        at = at,
        delivered = delivered,
        reason = reason,
        replied = replied,
        epochDay = epochDay,
    )

    @Test
    fun stuckTriggerAlwaysDeliversEvenInQuietHours() {
        val decision = ProactiveGovernor.decide(base(now = at(2), trigger = ProactiveTrigger.STUCK))
        assertTrue(decision.deliver)
        assertEquals("user_initiated", decision.reason)
    }

    @Test
    fun quietHoursDeferUntilEnd() {
        val decision = ProactiveGovernor.decide(base(now = at(23, 30), trigger = ProactiveTrigger.PRE_STUDY))
        assertFalse(decision.deliver)
        assertEquals("quiet_hours", decision.reason)
        assertNotNull(decision.deferUntil)
        assertTrue(decision.deferUntil!!.isAfter(at(23, 30)))
    }

    @Test
    fun checkInSilencedWithoutStudyActivityAndWithCustomInterval() {
        val idle = ProactiveGovernor.decide(
            base(now = at(10), hasOpenSession = false, lastStudySignalAt = at(9, 30)),
        )
        assertFalse(idle.deliver)
        assertEquals("no_study_activity", idle.reason)

        val followTomato = ProactiveGovernor.decide(
            base(now = at(10), hasOpenSession = true, mode = CheckInMode.FOLLOW_TOMATO),
        )
        assertTrue(followTomato.deliver)

        val recentSignal = ProactiveGovernor.decide(
            base(now = at(10), mode = CheckInMode.CUSTOM_INTERVAL, intervalMinutes = 45, lastStudySignalAt = at(9, 50)),
        )
        assertTrue(recentSignal.deliver)

        // No delivered event yet and last study signal was 60min ago -> interval not reached.
        val stale = ProactiveGovernor.decide(
            base(now = at(10), mode = CheckInMode.CUSTOM_INTERVAL, intervalMinutes = 45, lastStudySignalAt = at(9, 0)),
        )
        assertFalse(stale.deliver)
        assertEquals("interval_not_reached", stale.reason)
    }

    @Test
    fun preStudyOnlyOncePerDay() {
        val decision = ProactiveGovernor.decide(base(now = at(9), trigger = ProactiveTrigger.PRE_STUDY, preStudyDone = true))
        assertFalse(decision.deliver)
        assertEquals("already_delivered_today", decision.reason)
    }

    @Test
    fun expectationSlotSilencesUntilAnsweredOrExpired() {
        val pending = ProactiveGovernor.decide(base(now = at(10), expectation = at(10, 30)))
        assertFalse(pending.deliver)
        assertEquals("expectation_pending", pending.reason)

        val expired = ProactiveGovernor.decide(base(now = at(10), expectation = at(9, 50)))
        assertTrue(expired.deliver)
    }

    @Test
    fun afterglowAndCooldownAndUnrepliedPause() {
        val hard = ProactiveGovernor.decide(base(now = at(10), lastUserMessageAt = at(9, 50)))
        assertFalse(hard.deliver)
        assertEquals("afterglow", hard.reason)

        val softPreStudy = ProactiveGovernor.decide(
            base(now = at(10), trigger = ProactiveTrigger.PRE_STUDY, lastUserMessageAt = at(9, 30)),
        )
        assertTrue(softPreStudy.deliver)

        val softCheckIn = ProactiveGovernor.decide(
            base(now = at(10), lastUserMessageAt = at(9, 30)),
        )
        assertFalse(softCheckIn.deliver)
        assertEquals("afterglow_soft", softCheckIn.reason)

        val cooldown = ProactiveGovernor.decide(
            base(now = at(10), events = listOf(event(at(9, 45), replied = true))),
        )
        assertFalse(cooldown.deliver)
        assertEquals("cooldown", cooldown.reason)

        val awaiting = ProactiveGovernor.decide(
            base(now = at(10), events = listOf(event(at(9, 20), replied = false))),
        )
        assertFalse(awaiting.deliver)
        assertEquals("awaiting_reply_cooldown", awaiting.reason)

        val twoUnreplied = ProactiveGovernor.decide(
            base(now = at(12), events = listOf(event(at(10, 0), replied = false), event(at(11, 0), replied = false))),
        )
        // last delivered was 60min ago (>45 so not awaiting_reply_cooldown), but trailing unreplied >= 2
        assertFalse(twoUnreplied.deliver)
        assertEquals("unreplied_pause", twoUnreplied.reason)
    }

    @Test
    fun skipCooldownAfterRecentSilenceExceptQuietHours() {
        val decision = ProactiveGovernor.decide(
            base(now = at(10), events = listOf(event(at(9, 55), delivered = false, reason = "no_study_activity"))),
        )
        assertFalse(decision.deliver)
        assertEquals("skip_cooldown", decision.reason)

        val afterQuiet = ProactiveGovernor.decide(
            base(now = at(10), events = listOf(event(at(9, 55), delivered = false, reason = "quiet_hours"))),
        )
        assertTrue(afterQuiet.deliver)
    }

    @Test
    fun dailyBudgetAndSegmentBudget() {
        val events = (0 until 6).map { index ->
            event(at(8 + index, 0), replied = true)
        }
        val daily = ProactiveGovernor.decide(base(now = at(20), events = events, dailyBudget = 6))
        assertFalse(daily.deliver)
        assertEquals("daily_budget", daily.reason)

        // budget 3 -> segment cap = (3+2)/3 = 1 per morning/afternoon/evening; morning already used.
        val morningEvents = listOf(event(at(8, 0), replied = true))
        val segment = ProactiveGovernor.decide(base(now = at(9), events = morningEvents, dailyBudget = 3))
        assertFalse(segment.deliver)
        assertEquals("segment_budget", segment.reason)
    }

    @Test
    fun quietHoursWrapAroundMidnightAndWindowRules() {
        assertTrue(ProactiveGovernor.isQuietHour(LocalTime.of(23, 30), LocalTime.of(23, 0), LocalTime.of(7, 0)))
        assertTrue(ProactiveGovernor.isQuietHour(LocalTime.of(2, 0), LocalTime.of(23, 0), LocalTime.of(7, 0)))
        assertFalse(ProactiveGovernor.isQuietHour(LocalTime.of(12, 0), LocalTime.of(23, 0), LocalTime.of(7, 0)))
        assertFalse(ProactiveGovernor.isQuietHour(LocalTime.of(8, 0), LocalTime.of(8, 0), LocalTime.of(8, 0)))

        val expire = ProactiveGovernor.expectationExpiry(at(10))
        assertEquals(at(10, 30), expire)

        assertTrue(StudyWindowRules.inPreStudyWindow(LocalTime.of(19, 5), LocalTime.of(19, 0), LocalTime.of(21, 0)))
        assertFalse(StudyWindowRules.inPreStudyWindow(LocalTime.of(20, 0), LocalTime.of(19, 0), LocalTime.of(21, 0)))
        assertFalse(StudyWindowRules.inPreStudyWindow(LocalTime.of(18, 59), LocalTime.of(19, 0), LocalTime.of(21, 0)))
        assertTrue(StudyWindowRules.inPreStudyWindow(LocalTime.of(23, 10), LocalTime.of(23, 0), LocalTime.of(1, 0)))
    }
}
