package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.ExpressionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class FakeExpressionRepository(private val store: FakeStore) : ExpressionRepository {
    override fun observeRuns(personaId: String): Flow<List<ExpressionRun>> =
        store.expressionRuns.map { runs -> runs.filter { it.ownerKey == personaId }.sortedByDescending(ExpressionRun::createdAt) }

    override fun observeRules(personaId: String, state: ExpressionRuleState?): Flow<List<ExpressionRule>> =
        store.expressionRules.map { rules ->
            rules.filter { it.personaId == personaId && (state == null || it.state == state) }.sortedBy(ExpressionRule::ordinal)
        }

    override suspend fun getRule(ruleId: String): ExpressionRule? = store.expressionRules.value.firstOrNull { it.id == ruleId }

    override suspend fun createLearningRun(personaId: String, sampleMessageIds: List<String>): ExpressionRun {
        val run = ExpressionRun(
            id = UUID.randomUUID().toString(),
            ownerKey = personaId,
            scopeKey = "global-chat",
            sampleMessageIds = sampleMessageIds,
            state = ExpressionRunState.AWAITING_REVIEW,
            createdAt = store.now,
        )
        store.expressionRuns.value += run
        return run
    }

    override suspend fun saveCandidates(runId: String, rules: List<ExpressionRule>) {
        require(store.expressionRuns.value.any { it.id == runId }) { "Unknown run: $runId" }
        val ids = rules.mapTo(mutableSetOf(), ExpressionRule::id)
        store.expressionRules.value = store.expressionRules.value.filterNot { it.id in ids } + rules
    }

    override suspend fun reviewRule(ruleId: String, action: ExpressionReviewAction, editedRule: ExpressionRule?) {
        val current = getRule(ruleId) ?: return
        val reviewed = when (action) {
            ExpressionReviewAction.ADOPT -> current.copy(state = ExpressionRuleState.ADOPTED, updatedAt = store.now)
            ExpressionReviewAction.REJECT -> current.copy(state = ExpressionRuleState.REJECTED, updatedAt = store.now)
            ExpressionReviewAction.EDIT -> requireNotNull(editedRule) { "Edited rule is required" }
                .copy(id = ruleId, state = ExpressionRuleState.ADOPTED, updatedAt = store.now)
            ExpressionReviewAction.RECONSIDER -> current.copy(state = ExpressionRuleState.RECONSIDER, updatedAt = store.now)
            ExpressionReviewAction.RETIRE -> current.copy(state = ExpressionRuleState.RETIRED, updatedAt = store.now)
        }
        store.expressionRules.value = store.expressionRules.value.map { if (it.id == ruleId) reviewed else it }
    }

    override suspend fun selectForInjection(personaId: String, limit: Int, payloadChars: Int): List<ExpressionRule> {
        var remaining = payloadChars
        return store.expressionRules.value
            .filter { it.personaId == personaId && it.state == ExpressionRuleState.ADOPTED }
            .sortedWith(compareBy(ExpressionRule::lastInjectedAt, ExpressionRule::ordinal))
            .filter { rule ->
                val size = rule.payloadLength()
                val fits = size <= remaining
                if (fits) remaining -= size
                fits
            }
            .take(limit)
    }

    override suspend fun markInjected(ruleIds: List<String>) {
        val ids = ruleIds.toSet()
        store.expressionRules.value = store.expressionRules.value.map {
            if (it.id in ids) it.copy(lastInjectedAt = store.now, injectionCount = it.injectionCount + 1) else it
        }
    }

    private fun ExpressionRule.payloadLength(): Int = observation.length + proposal.length + situation.length + pattern.length + avoid.length
}
