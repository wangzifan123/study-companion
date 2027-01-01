package com.yanwenzi.peixue.domain.memory

import com.yanwenzi.peixue.ai.JsonOutput
import com.yanwenzi.peixue.ai.floatOrNull
import com.yanwenzi.peixue.ai.string
import com.yanwenzi.peixue.ai.stringList
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MemoryStatus
import com.yanwenzi.peixue.domain.model.Message
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * B7 memory engine (pure logic): extraction prompt/parse with evidence gating, dedupe,
 * importance decay & sleep maintenance, and injection rules.
 */
object MemoryEngine {
    const val MIN_EXTRACTION_CONFIDENCE = 0.6f
    const val RAW_EVENT_RETENTION_DAYS = 45L
    const val STABLE_DECAY_DAYS = 90L
    const val STABLE_DECAY_FACTOR = 0.85f
    const val ARCHIVE_IMPORTANCE_THRESHOLD = 0.2f
    const val DEDUPE_JACCARD = 0.82

    fun buildExtractionPrompt(history: List<Pair<String, String>>): String = buildString {
        appendLine("你是记忆整理助手。请从下面的对话里抽取【用户】值得长期记住的事实、偏好、近况、目标与重要事件。")
        appendLine("只输出 JSON，不要解释。格式：")
        appendLine("""{"memories":[{"content":"一条独立、完整、第三人称的事实","keywords":["关键词1","关键词2"],"importance":0.0到1.0,"confidence":0.0到1.0,"evidenceHandles":["message:<消息id>"]}]}""")
        appendLine("规则：")
        appendLine("1. 每条记忆必须给出 evidenceHandles，且只能引用对话里真实出现的 message:<id>。")
        appendLine("2. 不要记录寒暄、一次性任务进度或 AI 自己说的话；只记录关于用户、可复用的事实。")
        appendLine("3. 证据不足就不要输出；没有可记的就输出 {\"memories\":[]}。")
        appendLine("4. 每条 content 不超过 120 字；最多 8 条。")
        appendLine("对话：")
        for ((role, text) in history) {
            appendLine("[$role] $text")
        }
    }

    fun formatHistory(messages: List<Message>): List<Pair<String, String>> = messages
        .filter { it.role.name != "SYSTEM" && it.content.isNotBlank() }
        .map { "${it.role.name.lowercase()} message:${it.id}" to it.content.take(600) }

    /**
     * Parses LLM extraction output. Every candidate needs at least one evidence handle that points
     * to a real message id in [validMessageIds]; otherwise it is dropped.
     */
    fun parseExtracted(
        raw: String,
        validMessageIds: Set<String>,
        now: Instant,
        idFactory: () -> String = { UUID.randomUUID().toString() },
    ): List<MemoryItem> {
        val root = JsonOutput.extractJsonValue(raw) ?: return emptyList()
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> root["memories"] as? JsonArray ?: JsonArray(emptyList())
            else -> return emptyList()
        }
        val validHandles = validMessageIds.mapTo(HashSet()) { id ->
            if (id.startsWith("message:") || id.startsWith("message/")) id.replaceFirst("message/", "message:") else "message:$id"
        }
        val results = ArrayList<MemoryItem>()
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            val content = obj.string("content").trim()
            if (content.isEmpty()) continue
            val confidence = (obj.floatOrNull("confidence") ?: 0f).coerceIn(0f, 1f)
            if (confidence < MIN_EXTRACTION_CONFIDENCE) continue
            val rawHandles = (obj["evidenceHandles"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.content }
                ?: listOfNotNull(obj.string("evidence").takeIf { it.isNotBlank() })
            val handles = rawHandles.mapNotNull { normalizeHandle(it) }.filter { id -> id in validHandles }
            if (handles.isEmpty()) continue
            val messageIds = handles.map { it.removePrefix("message:") }.distinct()
            val importance = (obj.floatOrNull("importance") ?: 0.5f).coerceIn(0f, 1f)
            val keywords = obj.stringList("keywords").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12)
            results += MemoryItem(
                id = idFactory(),
                content = content.take(200),
                keywords = keywords,
                level = MemoryLevel.STABLE,
                importance = importance,
                confidence = confidence,
                status = MemoryStatus.ACTIVE,
                createdAt = now,
                updatedAt = now,
                sourceMessageIds = messageIds,
                evidenceHandles = handles,
            )
        }
        return results.distinctBy { normalizeContent(it.content) }
    }

    private fun normalizeHandle(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("message:")) {
            trimmed.takeIf { it.length > "message:".length }
        } else if (trimmed.startsWith("message/")) {
            "message:" + trimmed.removePrefix("message/")
        } else {
            null
        }
    }

    /**
     * Deduplicates new candidates against existing memories and each other.
     * Returns the items that should be persisted (merged updates keep the existing id).
     */
    fun mergeWithExisting(
        candidates: List<MemoryItem>,
        existing: List<MemoryItem>,
        now: Instant,
    ): List<MemoryItem> {
        val pool = existing.filter { it.status == MemoryStatus.ACTIVE }.toMutableList()
        val result = ArrayList<MemoryItem>()
        for (candidate in candidates) {
            val matchIndex = pool.indexOfFirst { isDuplicate(it, candidate) }
            if (matchIndex < 0) {
                pool += candidate
                result += candidate
                continue
            }
            val current = pool[matchIndex]
            val merged = current.copy(
                content = if (candidate.content.length > current.content.length) candidate.content else current.content,
                keywords = (current.keywords + candidate.keywords).distinct().take(16),
                importance = (maxOf(current.importance, candidate.importance) + 0.05f).coerceAtMost(1f),
                confidence = maxOf(current.confidence, candidate.confidence),
                status = MemoryStatus.ACTIVE,
                updatedAt = now,
                sourceMessageIds = (current.sourceMessageIds + candidate.sourceMessageIds).distinct(),
                evidenceHandles = (current.evidenceHandles + candidate.evidenceHandles).distinct(),
            )
            pool[matchIndex] = merged
            result.removeAll { it.id == merged.id }
            result += merged
        }
        return result
    }

    fun isDuplicate(a: MemoryItem, b: MemoryItem): Boolean {
        if (normalizeContent(a.content) == normalizeContent(b.content)) return true
        val tokensA = TextTokenizer.tokenize(a.content).toSet()
        val tokensB = TextTokenizer.tokenize(b.content).toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false
        val intersection = tokensA.count { it in tokensB }
        val union = tokensA.size + tokensB.size - intersection
        return union > 0 && intersection.toDouble() / union >= DEDUPE_JACCARD
    }

    private fun normalizeContent(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }

    /**
     * Sleep maintenance: merges duplicates inside the active set, decays old important memories
     * (90 days without access) and archives stale raw events (45 days) or low-importance memories.
     * CORE memories are never auto-archived.
     */
    fun maintain(items: List<MemoryItem>, now: Instant): List<MemoryItem> {
        val active = items.filter { it.status == MemoryStatus.ACTIVE }.toMutableList()
        // 1) merge duplicates among active items
        val unique = ArrayList<MemoryItem>()
        for (item in active.sortedByDescending { it.importance }) {
            val duplicate = unique.firstOrNull { isDuplicate(it, item) }
            if (duplicate == null) {
                unique += item
            } else {
                val index = unique.indexOf(duplicate)
                unique[index] = duplicate.copy(
                    importance = maxOf(duplicate.importance, item.importance),
                    updatedAt = now,
                    sourceMessageIds = (duplicate.sourceMessageIds + item.sourceMessageIds).distinct(),
                    evidenceHandles = (duplicate.evidenceHandles + item.evidenceHandles).distinct(),
                    keywords = (duplicate.keywords + item.keywords).distinct(),
                )
            }
        }
        val archivedIds = items.filter { it.status == MemoryStatus.ACTIVE }.map { it.id }.toSet() - unique.map { it.id }.toSet()

        // 2) decay & archive
        val updated = ArrayList<MemoryItem>()
        for (item in unique) {
            val lastTouched = item.lastAccessedAt ?: item.updatedAt
            val idleDays = Duration.between(lastTouched, now).toDays().coerceAtLeast(0)
            when (item.level) {
                MemoryLevel.CORE -> updated += item
                MemoryLevel.RAW_EVENT -> {
                    val ageDays = Duration.between(item.createdAt, now).toDays()
                    updated += if (ageDays >= RAW_EVENT_RETENTION_DAYS) {
                        item.copy(status = MemoryStatus.ARCHIVED, updatedAt = now)
                    } else {
                        item
                    }
                }
                MemoryLevel.STABLE -> {
                    var next = item
                    if (idleDays >= STABLE_DECAY_DAYS) {
                        val steps = (idleDays / STABLE_DECAY_DAYS).coerceAtLeast(1L).toInt()
                        var importance = item.importance
                        repeat(steps) { importance *= STABLE_DECAY_FACTOR }
                        next = next.copy(importance = importance, updatedAt = now)
                    }
                    if (next.importance < ARCHIVE_IMPORTANCE_THRESHOLD) {
                        next = next.copy(status = MemoryStatus.ARCHIVED, updatedAt = now)
                    }
                    updated += next
                }
            }
        }
        // keep untouched items (deleted/archived) unchanged in returned set only if changed elsewhere
        val unchanged = items.filter { it.status != MemoryStatus.ACTIVE || it.id in archivedIds }
        return (updated + unchanged).distinctBy { it.id }
    }

    /** Text appended to the memory section so the model never fabricates a memory. */
    const val NO_RECALL_INSTRUCTION =
        "如果下面的记忆里没有与当前话题相关的内容，不要编造或假装记得；如实说你这次没想起来（不记得）。"

    fun tokenizeForIndex(item: MemoryItem): String = TextTokenizer.segment(item.content + " " + item.keywords.joinToString(" "))
}
