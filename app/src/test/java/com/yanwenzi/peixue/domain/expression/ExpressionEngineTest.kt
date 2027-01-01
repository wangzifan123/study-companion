package com.yanwenzi.peixue.domain.expression

import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.ExpressionDimension
import com.yanwenzi.peixue.domain.model.ExpressionKind
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ExpressionEngineTest {
    private val now: Instant = Instant.parse("2026-04-01T10:00:00Z")

    private fun rule(
        id: String,
        observation: String = "观察",
        proposal: String = "建议",
        pattern: String = "说法",
        state: ExpressionRuleState = ExpressionRuleState.ADOPTED,
        lastInjectedAt: Instant? = null,
        injectionCount: Int = 0,
        ordinal: Int = 0,
    ) = ExpressionRule(
        id = id,
        runId = "run-1",
        personaId = "persona-friend",
        dimension = ExpressionDimension.DICTION,
        observation = observation,
        proposal = proposal,
        kind = ExpressionKind.STYLE,
        situation = "聊天",
        pattern = pattern,
        confidence = 0.8f,
        state = state,
        ordinal = ordinal,
        createdAt = now,
        updatedAt = now,
        lastInjectedAt = lastInjectedAt,
        injectionCount = injectionCount,
    )

    @Test
    fun selectSamplesFiltersWindowRoleAndDeliveryStatus() {
        fun message(id: String, role: MessageRole, content: String, at: Instant, status: DeliveryStatus = DeliveryStatus.SENT) = Message(
            id = id,
            personaId = "p",
            role = role,
            content = content,
            createdAt = at,
            deliveryStatus = status,
        )
        val messages = listOf(
            message("u1", MessageRole.USER, "最近的用户消息", now.minusSeconds(60)),
            message("a1", MessageRole.ASSISTANT, "成功回复", now.minusSeconds(120)),
            message("a2", MessageRole.ASSISTANT, "失败回复", now.minusSeconds(180), DeliveryStatus.FAILED),
            message("u2", MessageRole.USER, "太久以前", now.minusSeconds(31 * 24 * 3600L)),
            message("s1", MessageRole.SYSTEM, "系统消息", now.minusSeconds(30)),
        )
        val samples = ExpressionEngine.selectSamples(messages, now)
        assertEquals(listOf("a1", "u1"), samples.map { it.messageId })
    }

    @Test
    fun parseCandidatesEnforcesEvidenceAndConfidence() {
        val raw = """
            ```json
            {"signals":[
              {"dimension":"sentence_rhythm","observation":"喜欢短句","proposal":"多用短句","expression":{"kind":"style","situation":"日常","pattern":"短句+语气词","avoid":"长段落"},"confidence":0.8,"evidence_handles":["message:u1"]},
              {"dimension":"emoji","observation":"爱用emoji","proposal":"适度用emoji","expression":{"kind":"style","pattern":"句尾emoji"},"confidence":0.5,"evidence_handles":["message:u1"]},
              {"dimension":"punctuation","observation":"没证据","proposal":"无","expression":{"pattern":"..."},"confidence":0.9,"evidence_handles":["message:ghost"]},
              {"dimension":"unknown-dim","observation":"用词直接","proposal":"直接说","expression":{"kind":"grammar","pattern":"直说"},"confidence":0.7,"evidence_handles":["message:a1"]}
            ]}
            ```
        """.trimIndent()
        var counter = 0
        val rules = ExpressionEngine.parseCandidates(raw, "run-1", "persona-friend", setOf("u1", "a1"), now) { "r${counter++}" }
        assertEquals(2, rules.size)
        assertEquals(ExpressionDimension.SENTENCE_RHYTHM, rules[0].dimension)
        assertEquals(listOf("message:u1"), rules[0].evidenceHandles)
        assertEquals(ExpressionRuleState.PENDING, rules[0].state)
        assertEquals(ExpressionDimension.OTHER, rules[1].dimension)
        assertEquals(ExpressionKind.GRAMMAR, rules[1].kind)
        assertEquals(listOf("r0", "r1"), rules.map { it.id })
    }

    @Test
    fun selectForInjectionRotatesAndRespectsBudget() {
        val never = rule("never", ordinal = 3)
        val oldInjected = rule("old", lastInjectedAt = now.minusSeconds(3600), injectionCount = 5, ordinal = 0)
        val recentInjected = rule("recent", lastInjectedAt = now.minusSeconds(60), injectionCount = 1, ordinal = 1)
        val pending = rule("pending", state = ExpressionRuleState.PENDING, ordinal = -1)
        val adopted = listOf(recentInjected, oldInjected, never, pending)

        val selected = ExpressionEngine.selectForInjection(adopted, limit = 2, payloadChars = 4000)
        assertEquals(listOf("never", "old"), selected.map { it.id })

        // Payload too small for two rules fits only one.
        val one = ExpressionEngine.selectForInjection(adopted, limit = 2, payloadChars = ExpressionEngine.payloadLength(never) + 1)
        assertEquals(listOf("never"), one.map { it.id })

        val block = ExpressionEngine.buildInjectionBlock(listOf(never))
        assertTrue(block.contains(ExpressionEngine.INJECTION_PREAMBLE))
        assertTrue(block.contains("观察：观察"))
        assertTrue(ExpressionEngine.rotationOrder(listOf(recentInjected, oldInjected, never)).first().id == "never")
    }

    @Test
    fun replyReviewerIsFailOpenAndCircuitsAfterThreeFailures() = runTest {
        val reviewer = ReplyReviewer(timeoutMs = 1000, maxConsecutiveFailures = 3)
        val rules = listOf(rule("r1"))
        var calls = 0
        // Success path returns revised reply.
        val ok = reviewer.review("原回复", rules) { calls++; "修改后的回复" }
        assertEquals("修改后的回复", ok)
        assertEquals(0, reviewer.consecutiveFailures)

        // Failing call keeps original and increments counter.
        var last = ""
        repeat(3) { last = reviewer.review("原回复", rules) { throw IllegalStateException("boom") } }
        assertEquals("原回复", last)
        assertEquals(3, reviewer.consecutiveFailures)

        // Circuit open: no more model calls.
        var calledAfterOpen = false
        val stillOriginal = reviewer.review("原回复", rules) { calledAfterOpen = true; "不该被调用" }
        assertEquals("原回复", stillOriginal)
        assertFalse(calledAfterOpen)
        assertTrue(calls == 1)
    }
}
