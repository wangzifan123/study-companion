package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.ExpressionReviewAction
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.ExpressionRun
import kotlinx.coroutines.flow.Flow

interface ExpressionRepository {
    fun observeRuns(personaId: String): Flow<List<ExpressionRun>>
    fun observeRules(personaId: String, state: ExpressionRuleState? = null): Flow<List<ExpressionRule>>
    suspend fun getRule(ruleId: String): ExpressionRule?
    suspend fun createLearningRun(personaId: String, sampleMessageIds: List<String>): ExpressionRun
    suspend fun saveCandidates(runId: String, rules: List<ExpressionRule>)
    suspend fun reviewRule(ruleId: String, action: ExpressionReviewAction, editedRule: ExpressionRule? = null)
    suspend fun selectForInjection(personaId: String, limit: Int, payloadChars: Int): List<ExpressionRule>
    suspend fun markInjected(ruleIds: List<String>)
}
