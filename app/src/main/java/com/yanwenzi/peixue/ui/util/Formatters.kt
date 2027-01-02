package com.yanwenzi.peixue.ui.util

import com.yanwenzi.peixue.domain.model.ExpressionDimension
import com.yanwenzi.peixue.domain.model.ExpressionKind
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MessageKind
import com.yanwenzi.peixue.domain.model.RelationshipMilestone
import com.yanwenzi.peixue.domain.model.ReviewKind
import com.yanwenzi.peixue.domain.model.TaskStatus
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM月dd日")
private val fullFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM月dd日 HH:mm")
private val syncDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

fun formatTime(instant: Instant): String = timeFormatter.format(instant.atZone(ZoneId.systemDefault()))

fun formatDateTime(instant: Instant): String = fullFormatter.format(instant.atZone(ZoneId.systemDefault()))

fun formatSyncDateTime(instant: Instant): String = syncDateTimeFormatter.format(instant.atZone(ZoneId.systemDefault()))

/** 番茄ToDo 同步结果的一句话说明：明确新增与跳过条数，新增为 0 时也要讲清楚。 */
fun formatSyncSummary(importedCount: Int, skippedCount: Int): String {
    val imported = importedCount.coerceAtLeast(0)
    val skipped = skippedCount.coerceAtLeast(0)
    return if (imported > 0) {
        "本次新增 $imported 条专注记录，跳过 $skipped 条已存在"
    } else {
        "本次没有可导入的新记录（跳过 $skipped 条已存在）"
    }
}

fun formatDate(date: LocalDate): String = dateFormatter.format(date)

/** 今天 / 昨天 / 具体日期，用于时间线分组。 */
fun formatDayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "今天"
    today.minusDays(1) -> "昨天"
    else -> formatDate(date)
}

fun formatDayLabel(instant: Instant, today: LocalDate = LocalDate.now()): String =
    formatDayLabel(instant.atZone(ZoneId.systemDefault()).toLocalDate(), today)

fun formatMinutes(minutes: Int): String = when {
    minutes <= 0 -> "0 分钟"
    minutes < 60 -> "$minutes 分钟"
    else -> {
        val hours = minutes / 60
        val rest = minutes % 60
        if (rest == 0) "$hours 小时" else "$hours 小时 $rest 分"
    }
}

fun formatRemaining(seconds: Int?): String {
    val safe = (seconds ?: 0).coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

fun formatRelativeSince(instant: Instant, now: Instant = Instant.now()): String {
    val duration = Duration.between(instant, now)
    val minutes = duration.toMinutes()
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        minutes < 60 * 24 -> "${minutes / 60} 小时前"
        else -> "${minutes / (60 * 24)} 天前"
    }
}

fun formatPercent(ratio: Float): String = "${(ratio.coerceIn(0f, 1f) * 100).toInt()}%"

fun MessageKind.displayName(): String = when (this) {
    MessageKind.CHAT -> ""
    MessageKind.PROACTIVE -> "主动关心"
    MessageKind.PLAN -> "学习计划"
    MessageKind.SHORT_REVIEW -> "轮末快问"
    MessageKind.LONG_REVIEW -> "整段复盘"
}

fun TaskStatus.displayName(): String = when (this) {
    TaskStatus.TODO -> "待开始"
    TaskStatus.IN_PROGRESS -> "进行中"
    TaskStatus.DONE -> "已完成"
    TaskStatus.SKIPPED -> "已跳过"
}

fun MemoryLevel.displayName(): String = when (this) {
    MemoryLevel.RAW_EVENT -> "事件"
    MemoryLevel.STABLE -> "稳定"
    MemoryLevel.CORE -> "核心"
}

fun ReviewKind.displayName(): String = when (this) {
    ReviewKind.SHORT -> "轮末快问"
    ReviewKind.LONG -> "整段复盘"
    ReviewKind.DAILY_SUMMARY -> "当日总结"
}

fun ExpressionDimension.displayName(): String = when (this) {
    ExpressionDimension.SENTENCE_RHYTHM -> "句子节奏"
    ExpressionDimension.EMOJI -> "表情"
    ExpressionDimension.PUNCTUATION -> "标点"
    ExpressionDimension.DIRECTNESS -> "直接程度"
    ExpressionDimension.DICTION -> "用词"
    ExpressionDimension.FORMATTING -> "排版"
    ExpressionDimension.OTHER -> "其它"
}

fun ExpressionKind.displayName(): String = when (this) {
    ExpressionKind.STYLE -> "风格"
    ExpressionKind.GRAMMAR -> "语法"
}

fun ExpressionRuleState.displayName(): String = when (this) {
    ExpressionRuleState.PENDING -> "待审核"
    ExpressionRuleState.ADOPTED -> "已采纳"
    ExpressionRuleState.REJECTED -> "已拒绝"
    ExpressionRuleState.RECONSIDER -> "待重审"
    ExpressionRuleState.RETIRED -> "已退休"
}

fun RelationshipMilestone.displayName(): String = when (this) {
    RelationshipMilestone.NEW_ACQUAINTANCE -> "初识"
    RelationshipMilestone.WARMING_UP -> "升温"
    RelationshipMilestone.FAMILIAR -> "熟悉"
    RelationshipMilestone.TRUSTED -> "信任"
    RelationshipMilestone.CLOSE -> "亲近"
    RelationshipMilestone.RESONANT -> "共鸣"
    RelationshipMilestone.COMPANION -> "陪伴"
    RelationshipMilestone.LONG_TERM -> "长期"
    RelationshipMilestone.IRREPLACEABLE -> "不可替代"
}

/** 关系三轴的每日上限（技术报告 §6 A：8 / 3.5 / 2），仅用于进度展示。 */
const val FAMILIARITY_DAILY_CAP = 8.0
const val TRUST_DAILY_CAP = 3.5
const val RESONANCE_DAILY_CAP = 2.0
