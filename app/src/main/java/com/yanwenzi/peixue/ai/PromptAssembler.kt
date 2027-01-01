package com.yanwenzi.peixue.ai

import com.yanwenzi.peixue.domain.expression.ExpressionEngine
import com.yanwenzi.peixue.domain.memory.MemoryEngine
import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.Persona

data class PromptBudget(
    val maxTotalChars: Int = 12_000,
    val maxMemoryChars: Int = 2_400,
    val maxExpressionChars: Int = 4_000,
    val maxStateChars: Int = 1_200,
    val maxRecentChars: Int = 4_500,
    val maxRecentMessages: Int = 20,
)

/** Dynamic per-turn state section (date, study progress, emotion, relationship). */
data class PromptState(
    val dateLine: String = "",
    val studyLine: String = "",
    val emotionLine: String = "",
    val relationshipLine: String = "",
    val extra: String = "",
) {
    fun render(): String = buildList {
        if (dateLine.isNotBlank()) add("日期：$dateLine")
        if (studyLine.isNotBlank()) add("学习：$studyLine")
        if (emotionLine.isNotBlank()) add(emotionLine)
        if (relationshipLine.isNotBlank()) add(relationshipLine)
        if (extra.isNotBlank()) add(extra)
    }.joinToString("\n")
}

data class PromptInput(
    val persona: Persona,
    val memories: List<MemoryItem> = emptyList(),
    val expressionRules: List<ExpressionRule> = emptyList(),
    val state: PromptState = PromptState(),
    val recentMessages: List<Message> = emptyList(),
    val currentUserText: String,
    val currentAttachments: List<AiContentPart> = emptyList(),
    val responseInstruction: String? = null,
)

data class AssembledPrompt(
    val messages: List<AiMessage>,
    val injectedMemoryIds: List<String>,
    val injectedExpressionRuleIds: List<String>,
    val systemPrompt: String,
    val totalChars: Int,
)

/**
 * B13 prompt assembly with a static, cache-friendly prefix:
 * 1) persona.systemPrompt verbatim (never rewritten for a persona)
 * 2) memory section (top-k within budget)
 * 3) expression rules section (<= budget, fixed preamble)
 * 4) current-turn dynamic state
 * followed by the most recent N messages and the current user turn (with multimodal parts).
 */
class PromptAssembler(private val budget: PromptBudget = PromptBudget()) {

    fun assemble(input: PromptInput): AssembledPrompt {
        var memoryBudget = budget.maxMemoryChars
        var expressionBudget = budget.maxExpressionChars
        var stateBudget = budget.maxStateChars
        var recentBudget = budget.maxRecentChars

        var system = buildSystem(input, memoryBudget, expressionBudget, stateBudget)
        var memoryIds = includedMemoryIds(input.memories, memoryBudget)
        var ruleIds = includedRuleIds(input.expressionRules, expressionBudget)
        var currentText = input.currentUserText
        var recent = selectRecent(input.recentMessages, recentBudget, budget.maxRecentMessages)

        fun totalChars(): Int = system.length +
            recent.sumOf { it.content.sumOf { part -> (part as? AiContentPart.Text)?.text?.length ?: 0 } } +
            currentText.length + input.currentAttachments.sumOf { (it as? AiContentPart.Text)?.text?.length ?: 0 }

        // Shrink dynamic sections (never the static persona prefix) until the total fits the budget.
        var guard = 0
        while (totalChars() > budget.maxTotalChars && guard < 8) {
            guard++
            when {
                recent.isNotEmpty() -> {
                    recentBudget = (recentBudget * 0.6).toInt()
                    recent = if (recentBudget <= 40) emptyList() else selectRecent(input.recentMessages, recentBudget, budget.maxRecentMessages)
                }
                memoryBudget > 0 -> {
                    memoryBudget = (memoryBudget * 0.6).toInt()
                    memoryIds = includedMemoryIds(input.memories, memoryBudget)
                    system = buildSystem(input, memoryBudget, expressionBudget, stateBudget)
                }
                expressionBudget > 0 -> {
                    expressionBudget = (expressionBudget * 0.6).toInt()
                    ruleIds = includedRuleIds(input.expressionRules, expressionBudget)
                    system = buildSystem(input, memoryBudget, expressionBudget, stateBudget)
                }
                stateBudget > 0 -> {
                    stateBudget = (stateBudget * 0.5).toInt()
                    system = buildSystem(input, memoryBudget, expressionBudget, stateBudget)
                }
                else -> {
                    // Last resort: clip the current user text (attachments are already capped at load time).
                    val others = system.length +
                        recent.sumOf { message -> message.content.sumOf { (it as? AiContentPart.Text)?.text?.length ?: 0 } } +
                        input.currentAttachments.sumOf { (it as? AiContentPart.Text)?.text?.length ?: 0 }
                    val allowed = (budget.maxTotalChars - others).coerceAtLeast(80)
                    if (currentText.length > allowed) currentText = currentText.take(allowed) + "…（已截断）"
                    break
                }
            }
        }

        val messages = ArrayList<AiMessage>()
        messages += AiMessage.system(system)
        for (message in recent) messages += message
        val currentParts = ArrayList<AiContentPart>()
        currentParts += AiContentPart.Text(currentText)
        currentParts += input.currentAttachments
        messages += AiMessage("user", currentParts)

        val total = system.length +
            recent.sumOf { it.content.sumOf { part -> (part as? AiContentPart.Text)?.text?.length ?: 0 } } +
            currentParts.sumOf { (it as? AiContentPart.Text)?.text?.length ?: 0 }

        return AssembledPrompt(
            messages = messages,
            injectedMemoryIds = memoryIds,
            injectedExpressionRuleIds = ruleIds,
            systemPrompt = system,
            totalChars = total,
        )
    }

    private fun buildSystem(input: PromptInput, memoryBudget: Int, expressionBudget: Int, stateBudget: Int): String = buildString {
        // 1. Frozen persona system prompt verbatim.
        append(input.persona.systemPrompt)
        append("\n\n")

        // 2. Memory section.
        append("【记忆区】\n")
        append(MemoryEngine.NO_RECALL_INSTRUCTION)
        append("\n")
        val memLines = memoryLines(input.memories, memoryBudget - 80)
        if (memLines.isNotEmpty()) {
            memLines.forEach { append(it).append("\n") }
        } else {
            append("（本次没有召回到相关记忆）\n")
        }

        // 3. Expression rules section.
        if (input.expressionRules.isNotEmpty()) {
            val block = buildExpressionBlock(input.expressionRules, expressionBudget)
            if (block.isNotBlank()) {
                append("\n【表达规则区】\n")
                append(block).append("\n")
            }
        }

        // 4. Current-turn state (+ optional extra instruction such as a proactive trigger).
        val stateText = input.state.render()
        if (stateText.isNotBlank()) {
            append("\n【当轮状态】\n")
            append(stateText.take(stateBudget)).append("\n")
        }
        if (!input.responseInstruction.isNullOrBlank()) {
            append("\n【本轮要求】\n")
            append(input.responseInstruction.take(stateBudget.coerceAtLeast(300))).append("\n")
        }
    }

    private fun memoryLines(memories: List<MemoryItem>, maxChars: Int): List<String> {
        val lines = ArrayList<String>()
        var used = 0
        for (memory in memories) {
            val line = "- ${memory.content}"
            if (used + line.length + 1 > maxChars) break
            used += line.length + 1
            lines += line
        }
        return lines
    }

    fun includedMemoryIds(memories: List<MemoryItem>, maxChars: Int = budget.maxMemoryChars): List<String> {
        val ids = ArrayList<String>()
        var used = 0
        for (memory in memories) {
            val line = "- ${memory.content}"
            if (used + line.length + 1 > maxChars - 80) break
            used += line.length + 1
            ids += memory.id
        }
        return ids
    }

    private fun buildExpressionBlock(rules: List<ExpressionRule>, maxChars: Int): String {
        if (maxChars <= 0) return ""
        val lines = ArrayList<String>()
        var used = ExpressionEngine.INJECTION_PREAMBLE.length + 1
        for (rule in rules) {
            val line = ExpressionEngine.formatRule(rule)
            if (used + line.length + 1 > maxChars) continue
            used += line.length + 1
            lines += line
        }
        if (lines.isEmpty()) return ""
        return buildString {
            appendLine(ExpressionEngine.INJECTION_PREAMBLE)
            lines.forEach { appendLine(it) }
        }.trim()
    }

    fun includedRuleIds(rules: List<ExpressionRule>, maxChars: Int = budget.maxExpressionChars): List<String> {
        val ids = ArrayList<String>()
        var used = ExpressionEngine.INJECTION_PREAMBLE.length + 1
        for (rule in rules) {
            val line = ExpressionEngine.formatRule(rule)
            if (used + line.length + 1 > maxChars) continue
            used += line.length + 1
            ids += rule.id
        }
        return ids
    }

    private fun selectRecent(messages: List<Message>, maxChars: Int, maxCount: Int): List<AiMessage> {
        if (maxChars <= 0 || maxCount <= 0) return emptyList()
        val eligible = messages.filter {
            it.role != MessageRole.SYSTEM &&
                it.content.isNotBlank() &&
                (it.role != MessageRole.ASSISTANT || it.deliveryStatus == DeliveryStatus.SENT)
        }
        val picked = ArrayList<AiMessage>()
        var used = 0
        for (message in eligible.sortedByDescending { it.createdAt }.take(maxCount)) {
            val role = if (message.role == MessageRole.USER) "user" else "assistant"
            var text = message.content
            val remaining = maxChars - used
            if (remaining <= 0) break
            if (text.length > remaining) {
                if (used == 0) text = text.take(remaining) else break
            }
            used += text.length
            picked += AiMessage(role, listOf(AiContentPart.Text(text)))
        }
        return picked.reversed()
    }
}
