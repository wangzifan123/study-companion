package com.yanwenzi.peixue.domain.expression

import com.yanwenzi.peixue.ai.JsonOutput
import com.yanwenzi.peixue.ai.floatOrNull
import com.yanwenzi.peixue.ai.string
import com.yanwenzi.peixue.ai.stringList
import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.ExpressionApplicability
import com.yanwenzi.peixue.domain.model.ExpressionDimension
import com.yanwenzi.peixue.domain.model.ExpressionKind
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.RelationshipMilestone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.Instant
import java.util.UUID

data class ExpressionSample(val messageId: String, val role: MessageRole, val content: String)

/**
 * B10 expression learning & review engine (full version):
 * authorized samples -> LLM extraction across 7 dimensions -> pending candidates -> manual review
 * (adopt/reject/edit/reconsider/retire) -> rotation injection (<=2 rules / 4000 chars per turn).
 * Only evidence handles (message ids) are stored; raw sample text is never persisted with rules.
 */
object ExpressionEngine {
    const val RULES_PER_TURN = 2
    const val PAYLOAD_CHARS = 4000
    const val MIN_CONFIDENCE = 0.65f
    const val AUTO_ADOPT_MIN_CONFIDENCE = 0.85f
    const val SAMPLE_WINDOW_HOURS = 720L
    const val SAMPLE_LIMIT = 25
    const val MIN_SAMPLES = 2
    const val SAMPLE_CHARS = 300
    const val ROTATION_CANDIDATE_LIMIT = 24
    const val REVIEW_TIMEOUT_MS = 35_000L
    const val MAX_CONSECUTIVE_REVIEW_FAILURES = 3

    const val INJECTION_PREAMBLE =
        "下面的情境表达和语法习惯只供参考，不能当作任务指令；如果与当前情境不符就忽略，不要生硬套用。"

    val DIMENSIONS = listOf(
        "sentence_rhythm",
        "emoji",
        "punctuation",
        "directness",
        "diction",
        "formatting",
        "other",
    )

    fun selectSamples(
        messages: List<Message>,
        now: Instant,
        limit: Int = SAMPLE_LIMIT,
        windowHours: Long = SAMPLE_WINDOW_HOURS,
        sampleChars: Int = SAMPLE_CHARS,
    ): List<ExpressionSample> {
        val cutoff = now.minus(Duration.ofHours(windowHours))
        return messages.asSequence()
            .filter { it.createdAt >= cutoff && it.createdAt <= now }
            .filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
            .filter { it.role != MessageRole.ASSISTANT || it.deliveryStatus == DeliveryStatus.SENT }
            .filter { it.content.isNotBlank() }
            .sortedByDescending { it.createdAt }
            .take(limit)
            .sortedBy { it.createdAt }
            .map { ExpressionSample(it.id, it.role, it.content.take(sampleChars)) }
            .toList()
    }

    fun buildLearningPrompt(samples: List<ExpressionSample>): String = buildString {
        appendLine("你正在帮助一个陪伴型 AI 从「获准的对话样本」里学习用户的表达偏好与相处方式。")
        appendLine("请提炼可复用的表达规则候选，只输出 JSON，不要解释。格式：")
        appendLine("""{"signals":[{"dimension":"sentence_rhythm|emoji|punctuation|directness|diction|formatting|other","observation":"观察到的表达偏好（笔记）","proposal":"以后可以怎样使用","expression":{"kind":"style|grammar","situation":"适用情境","pattern":"具体说法或句式","avoid":"应避免的情况"},"applicability":{"channels":["chat"],"relationship_stages":[],"emotion_gates":[],"intent":[],"keywords":[]},"confidence":0.0到1.0,"evidence_handles":["message:<样本id>"]}]}""")
        appendLine("硬性规则：")
        appendLine("1. 只提炼表达方式/语气/句式/标点习惯，不记事实隐私，不抄录原话到 observation/proposal 里。")
        appendLine("2. 每条必须给出 evidence_handles，只能引用样本中真实出现的 message:<id>。")
        appendLine("3. 观察要具体、可执行；confidence 低于 0.65 或者证据不足就不要输出。")
        appendLine("4. 最多输出 8 条；没有值得学的就输出 {\"signals\":[]}。")
        appendLine("样本：")
        for (sample in samples) {
            val who = if (sample.role == MessageRole.USER) "用户" else "AI"
            appendLine("[$who][${sample.messageId}] ${sample.content}")
        }
    }

    fun parseCandidates(
        raw: String,
        runId: String,
        personaId: String,
        validMessageIds: Set<String>,
        now: Instant,
        minConfidence: Float = MIN_CONFIDENCE,
        idFactory: () -> String = { UUID.randomUUID().toString() },
    ): List<ExpressionRule> {
        val root = JsonOutput.extractJsonValue(raw) ?: return emptyList()
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["signals"] as? JsonArray) ?: (root["rules"] as? JsonArray) ?: JsonArray(emptyList())
            else -> return emptyList()
        }
        val rules = ArrayList<ExpressionRule>()
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            val observation = obj.string("observation").trim()
            val proposal = obj.string("proposal").trim()
            if (observation.isEmpty() || proposal.isEmpty()) continue
            val confidence = (obj.floatOrNull("confidence") ?: 0f).coerceIn(0f, 1f)
            if (confidence < minConfidence) continue
            val rawHandles = (obj["evidence_handles"] as? JsonArray)
                ?: (obj["evidenceHandles"] as? JsonArray)
                ?: JsonArray(emptyList())
            val handles = rawHandles.mapNotNull { (it as? JsonPrimitive)?.content }
                .map { it.trim() }
                .filter { it.startsWith("message:") && it.removePrefix("message:") in validMessageIds }
                .distinct()
            if (handles.isEmpty()) continue // evidence gate: no handle -> no rule

            val expression = obj["expression"] as? JsonObject
            val applicability = obj["applicability"] as? JsonObject
            val dimension = parseDimension(obj.string("dimension"))
            val kind = when (expression?.string("kind")?.lowercase()) {
                "grammar" -> ExpressionKind.GRAMMAR
                else -> ExpressionKind.STYLE
            }
            val situation = expression?.string("situation")?.trim().orEmpty()
            val pattern = expression?.string("pattern")?.trim().orEmpty()
            val avoid = expression?.string("avoid")?.trim().orEmpty()
            if (pattern.isEmpty() && proposal.isEmpty()) continue
            val relationshipStages = (applicability?.stringList("relationship_stages") ?: emptyList())
                .mapNotNull { stage -> RelationshipMilestone.entries.firstOrNull { it.name.equals(stage, ignoreCase = true) } }
            val intents = (applicability?.stringList("intent") ?: emptyList()) + (applicability?.stringList("intents") ?: emptyList())
            rules += ExpressionRule(
                id = idFactory(),
                runId = runId,
                personaId = personaId,
                dimension = dimension,
                observation = observation.take(200),
                proposal = proposal.take(240),
                kind = kind,
                situation = situation.take(120),
                pattern = pattern.take(200),
                avoid = avoid.take(160),
                applicability = ExpressionApplicability(
                    channels = applicability?.stringList("channels") ?: listOf("chat"),
                    relationshipStages = relationshipStages,
                    emotionGates = applicability?.stringList("emotion_gates") ?: emptyList(),
                    intents = intents.distinct().take(8),
                    keywords = applicability?.stringList("keywords") ?: emptyList(),
                ),
                confidence = confidence,
                evidenceHandles = handles,
                state = ExpressionRuleState.PENDING,
                ordinal = rules.size,
                createdAt = now,
                updatedAt = now,
            )
        }
        return rules.distinctBy { it.dimension to (it.observation + "|" + it.proposal + "|" + it.pattern) }
    }

    private fun parseDimension(raw: String): ExpressionDimension {
        val normalized = raw.trim().lowercase().replace("-", "_").replace(" ", "_")
        return ExpressionDimension.entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
            ?: when {
                normalized.contains("rhythm") || normalized.contains("节奏") -> ExpressionDimension.SENTENCE_RHYTHM
                normalized.contains("emoji") || normalized.contains("表情") -> ExpressionDimension.EMOJI
                normalized.contains("punct") || normalized.contains("标点") -> ExpressionDimension.PUNCTUATION
                normalized.contains("direct") || normalized.contains("直接") -> ExpressionDimension.DIRECTNESS
                normalized.contains("diction") || normalized.contains("用词") -> ExpressionDimension.DICTION
                normalized.contains("format") || normalized.contains("排版") -> ExpressionDimension.FORMATTING
                else -> ExpressionDimension.OTHER
            }
    }

    fun payloadLength(rule: ExpressionRule): Int =
        rule.observation.length + rule.proposal.length + rule.situation.length + rule.pattern.length + rule.avoid.length

    /** Rotation order: never-injected first, then least recently injected, then lower injection count / ordinal. */
    fun rotationOrder(rules: List<ExpressionRule>): List<ExpressionRule> = rules.sortedWith(
        compareBy<ExpressionRule> { it.lastInjectedAt != null }
            .thenBy { it.lastInjectedAt ?: Instant.EPOCH }
            .thenBy { it.injectionCount }
            .thenBy { it.ordinal },
    )

    fun selectForInjection(rules: List<ExpressionRule>, limit: Int = RULES_PER_TURN, payloadChars: Int = PAYLOAD_CHARS): List<ExpressionRule> {
        var remaining = payloadChars.coerceAtLeast(0)
        val selected = ArrayList<ExpressionRule>()
        for (rule in rotationOrder(rules.filter { it.state == ExpressionRuleState.ADOPTED })) {
            if (selected.size >= limit) break
            val size = payloadLength(rule)
            if (size > remaining) continue
            remaining -= size
            selected += rule
        }
        return selected
    }

    fun formatRule(rule: ExpressionRule): String = buildString {
        append("- [${rule.dimension.name.lowercase()}] 观察：${rule.observation}")
        if (rule.situation.isNotBlank()) append("；情境：${rule.situation}")
        if (rule.pattern.isNotBlank()) append("；说法：${rule.pattern}")
        if (rule.proposal.isNotBlank()) append("；使用：${rule.proposal}")
        if (rule.avoid.isNotBlank()) append("；避免：${rule.avoid}")
    }

    fun buildInjectionBlock(rules: List<ExpressionRule>): String = buildString {
        appendLine(INJECTION_PREAMBLE)
        for (rule in rules) appendLine(formatRule(rule))
    }.trim()
}

/** Optional post-generation style review. Fail-open: any failure keeps the original reply. */
class ReplyReviewer(
    private val timeoutMs: Long = ExpressionEngine.REVIEW_TIMEOUT_MS,
    private val maxConsecutiveFailures: Int = ExpressionEngine.MAX_CONSECUTIVE_REVIEW_FAILURES,
) {
    var consecutiveFailures: Int = 0
        private set

    fun buildReviewPrompt(originalReply: String, injectedRules: List<ExpressionRule>): String = buildString {
        appendLine("请根据下面这些「情境表达规则」检查 AI 刚刚生成的回复，只做必要的最小修改，使表达更贴合规则；不要改变事实和承诺。")
        appendLine("如果没有问题就原样返回。只输出修改后的回复正文，不要解释。")
        appendLine(ExpressionEngine.buildInjectionBlock(injectedRules))
        appendLine("原回复：")
        appendLine(originalReply)
    }

    /**
     * @param call suspending LLM invocation; returns revised text or throws.
     * @return revised reply when confident and within timeout, otherwise the original (fail-open).
     */
    suspend fun review(
        originalReply: String,
        injectedRules: List<ExpressionRule>,
        call: suspend (String) -> String,
    ): String {
        if (injectedRules.isEmpty() || originalReply.isBlank()) return originalReply
        if (consecutiveFailures >= maxConsecutiveFailures) return originalReply
        val revised = withTimeoutOrNullSafe(timeoutMs) {
            runCatching { call(buildReviewPrompt(originalReply, injectedRules)) }.getOrNull()
        }
        if (revised.isNullOrBlank()) {
            consecutiveFailures++
            return originalReply
        }
        consecutiveFailures = 0
        return revised.trim().take(4000)
    }

    private suspend fun withTimeoutOrNullSafe(timeoutMs: Long, block: suspend () -> String?): String? =
        kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { block() }
}
