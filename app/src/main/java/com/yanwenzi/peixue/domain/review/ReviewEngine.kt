package com.yanwenzi.peixue.domain.review

import com.yanwenzi.peixue.ai.JsonOutput
import com.yanwenzi.peixue.ai.floatOrNull
import com.yanwenzi.peixue.ai.string
import com.yanwenzi.peixue.ai.stringList
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MemoryStatus
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.ReviewKind
import java.time.Instant
import java.util.UUID

data class ParsedLongReview(
    val text: String,
    val summary: String,
    val memoryItems: List<MemoryItem>,
)

/** B6 review engine: 30s–1min short review and 3–5min long review + daily summary memorization. */
object ReviewEngine {
    val SHORT_QUESTIONS = listOf(
        "这一轮完成了什么？",
        "哪里卡住了？",
        "现在状态怎么样？",
        "下一轮想怎么调整？",
    )

    fun buildShortReviewPrompt(persona: Persona, taskTitle: String?, minutes: Int?, userAnswer: String? = null): String = buildString {
        appendLine("你是${persona.name}。一轮番茄钟刚结束，请做一个 30 秒到 1 分钟的快问复盘，语气像${persona.style.tone.ifBlank { "朋友" }}。")
        appendLine("本轮：${taskTitle ?: "未指定任务"}${minutes?.let { "，约 $it 分钟" } ?: ""}。")
        appendLine("快问只围绕四件事：完成了什么、卡在哪里、现在状态、下一轮怎么调。只问一个最关键的问题，或对用户的回答给一句简短回应，不超过 60 字。")
        if (!userAnswer.isNullOrBlank()) {
            appendLine("用户的回答：${userAnswer.take(1000)}")
            appendLine("请用 1–2 句接住并给出下一轮的一个小调整，只输出回复。")
        }
    }

    fun parseShortReview(raw: String): String = raw.trim().trim('"', '“', '”').take(1000)

    fun buildLongReviewPrompt(
        persona: Persona,
        date: String,
        studySummary: String,
        tasksSummary: String,
        conversationDigest: String,
        trigger: String,
    ): String = buildString {
        appendLine("你是${persona.name}。现在进行一次 3–5 分钟的长复盘（触发原因：$trigger）。")
        appendLine("请结合今天的学习记录与对话，写一段温和、具体、不评判的复盘，并把值得长期记住的当日总结提炼出来。")
        appendLine("只输出 JSON，不要解释，格式：")
        appendLine("""{"review":"给用户看的复盘正文（150–350字）","summary":"一句话的当日总结，将存入长期记忆","memories":[{"content":"值得记住的当日事实或感受","keywords":["关键词"],"importance":0.0到1.0,"confidence":0.0到1.0}]}""")
        appendLine("规则：memories 最多 3 条，没有就输出 []；不编造记录里没有发生的事；review 要包含一个明天可执行的小建议。")
        appendLine("日期：$date")
        appendLine("学习数据：$studySummary")
        appendLine("今日待办：$tasksSummary")
        appendLine("当日对话摘要：")
        appendLine(conversationDigest.take(3000).ifBlank { "（今天没有聊天记录）" })
    }

    fun buildDailySummaryPrompt(persona: Persona, date: String, reviewText: String): String = buildString {
        appendLine("你是${persona.name}。请把今天的复盘压缩成一条可以存入长期记忆的当日总结（第三人称、60 字以内）。")
        appendLine("日期：$date")
        appendLine("复盘内容：${reviewText.take(1500)}")
        appendLine("只输出总结正文。")
    }

    fun parseLongReview(
        raw: String,
        now: Instant,
        reviewId: String,
        includeMemories: Boolean = true,
        idFactory: () -> String = { UUID.randomUUID().toString() },
    ): ParsedLongReview {
        val obj = JsonOutput.parseObject(raw)
        if (obj == null) {
            val plain = raw.trim()
            if (plain.isEmpty()) throw IllegalArgumentException("复盘内容为空")
            return ParsedLongReview(
                text = plain.take(2000),
                summary = plain.take(80),
                memoryItems = if (includeMemories) listOf(
                    buildMemory(plain.take(120), emptyList(), 0.6f, 0.7f, reviewId, now, idFactory()),
                ) else emptyList(),
            )
        }
        val reviewText = obj.string("review").trim().ifBlank { obj.string("text").trim() }
        if (reviewText.isEmpty()) throw IllegalArgumentException("复盘缺少 review 字段")
        val summary = obj.string("summary").trim().ifBlank { reviewText.take(60) }
        val memories = ArrayList<MemoryItem>()
        if (includeMemories) {
            val array = obj["memories"] as? kotlinx.serialization.json.JsonArray
            if (array != null) {
                for (element in array) {
                    val item = element as? kotlinx.serialization.json.JsonObject ?: continue
                    val content = item.string("content").trim()
                    if (content.isEmpty()) continue
                    memories += buildMemory(
                        content = content.take(160),
                        keywords = item.stringList("keywords").take(8),
                        importance = (item.floatOrNull("importance") ?: 0.55f).coerceIn(0f, 1f),
                        confidence = (item.floatOrNull("confidence") ?: 0.7f).coerceIn(0f, 1f),
                        reviewId = reviewId,
                        now = now,
                        id = idFactory(),
                    )
                }
            }
            if (memories.isEmpty()) {
                memories += buildMemory(summary.take(120), emptyList(), 0.6f, 0.75f, reviewId, now, idFactory())
            }
        }
        return ParsedLongReview(reviewText.take(2000), summary.take(200), memories)
    }

    private fun buildMemory(
        content: String,
        keywords: List<String>,
        importance: Float,
        confidence: Float,
        reviewId: String,
        now: Instant,
        id: String,
    ): MemoryItem = MemoryItem(
        id = id,
        content = content,
        keywords = keywords,
        level = MemoryLevel.STABLE,
        importance = importance,
        confidence = confidence,
        status = MemoryStatus.ACTIVE,
        createdAt = now,
        updatedAt = now,
        sourceMessageIds = emptyList(),
        evidenceHandles = listOf("review:$reviewId"),
    )

    fun reviewKindForTrigger(trigger: String): ReviewKind = when (trigger) {
        "today_stop", "segment_end" -> ReviewKind.LONG
        "daily_settlement" -> ReviewKind.DAILY_SUMMARY
        else -> ReviewKind.SHORT
    }
}
