package com.yanwenzi.peixue.ui.util

import com.yanwenzi.peixue.domain.model.ExpressionDimension
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MessageKind
import com.yanwenzi.peixue.domain.model.RelationshipMilestone
import com.yanwenzi.peixue.domain.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class FormattersTest {

    @Test
    fun `minutes are formatted for humans`() {
        assertEquals("0 分钟", formatMinutes(0))
        assertEquals("45 分钟", formatMinutes(45))
        assertEquals("1 小时", formatMinutes(60))
        assertEquals("1 小时 35 分", formatMinutes(95))
    }

    @Test
    fun `remaining seconds become mm ss and never negative`() {
        assertEquals("00:00", formatRemaining(null))
        assertEquals("02:05", formatRemaining(125))
        assertEquals("00:00", formatRemaining(-5))
    }

    @Test
    fun `percent is clamped into 0 to 100`() {
        assertEquals("50%", formatPercent(0.5f))
        assertEquals("100%", formatPercent(1.7f))
        assertEquals("0%", formatPercent(-0.2f))
    }

    @Test
    fun `day labels use today and yesterday`() {
        val today = LocalDate.of(2027, 1, 1)
        assertEquals("今天", formatDayLabel(today, today))
        assertEquals("昨天", formatDayLabel(today.minusDays(1), today))
        assertEquals("12月30日", formatDayLabel(today.minusDays(2), today))
    }

    @Test
    fun `relative time reads naturally`() {
        val now = Instant.parse("2027-01-01T12:00:00Z")
        assertEquals("刚刚", formatRelativeSince(now.minusSeconds(30), now))
        assertEquals("5 分钟前", formatRelativeSince(now.minusSeconds(300), now))
        assertEquals("2 小时前", formatRelativeSince(now.minusSeconds(7_200), now))
        assertEquals("2 天前", formatRelativeSince(now.minusSeconds(2 * 86_400), now))
    }

    @Test
    fun `sync summary states imported and skipped counts clearly`() {
        assertEquals("本次新增 3 条专注记录，跳过 2 条已存在", formatSyncSummary(3, 2))
        assertEquals("本次没有可导入的新记录（跳过 2 条已存在）", formatSyncSummary(0, 2))
        assertEquals("本次新增 1 条专注记录，跳过 0 条已存在", formatSyncSummary(1, 0))
        assertEquals("本次没有可导入的新记录（跳过 0 条已存在）", formatSyncSummary(-1, -2))
    }

    @Test
    fun `enum display names are chinese`() {
        assertEquals("主动关心", MessageKind.PROACTIVE.displayName())
        assertEquals("", MessageKind.CHAT.displayName())
        assertEquals("已完成", TaskStatus.DONE.displayName())
        assertEquals("核心", MemoryLevel.CORE.displayName())
        assertEquals("句子节奏", ExpressionDimension.SENTENCE_RHYTHM.displayName())
        assertEquals("待审核", ExpressionRuleState.PENDING.displayName())
        assertEquals("不可替代", RelationshipMilestone.IRREPLACEABLE.displayName())
    }

    @Test
    fun `relationship daily caps match the technical report`() {
        assertEquals(8.0, FAMILIARITY_DAILY_CAP, 0.0)
        assertEquals(3.5, TRUST_DAILY_CAP, 0.0)
        assertEquals(2.0, RESONANCE_DAILY_CAP, 0.0)
    }
}
