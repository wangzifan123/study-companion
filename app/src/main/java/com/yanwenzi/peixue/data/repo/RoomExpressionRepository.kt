package com.yanwenzi.peixue.data.repo

import androidx.room.withTransaction
import com.yanwenzi.peixue.data.db.ExpressionDao
import com.yanwenzi.peixue.data.db.PeixueDatabase
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.expression.ExpressionEngine
import com.yanwenzi.peixue.domain.model.ExpressionReviewAction
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.ExpressionRun
import com.yanwenzi.peixue.domain.model.ExpressionRunState
import com.yanwenzi.peixue.domain.repository.ExpressionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID

class RoomExpressionRepository(
    private val db: PeixueDatabase,
    private val dao: ExpressionDao,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) : ExpressionRepository {

    override fun observeRuns(personaId: String): Flow<List<ExpressionRun>> =
        dao.observeRuns(personaId).map { list -> list.map { it.toDomain() } }

    override fun observeRules(personaId: String, state: ExpressionRuleState?): Flow<List<ExpressionRule>> =
        dao.observeRules(personaId).map { list ->
            list.map { it.toDomain() }.filter { state == null || it.state == state }
        }

    override suspend fun getRule(ruleId: String): ExpressionRule? = dao.getRule(ruleId)?.toDomain()

    override suspend fun createLearningRun(personaId: String, sampleMessageIds: List<String>): ExpressionRun {
        val run = ExpressionRun(
            id = idFactory(),
            ownerKey = personaId,
            scopeKey = "global-chat",
            sampleMessageIds = sampleMessageIds,
            state = ExpressionRunState.PENDING,
            createdAt = clock(),
        )
        dao.upsertRun(run.toEntity())
        return run
    }

    override suspend fun saveCandidates(runId: String, rules: List<ExpressionRule>) {
        val run = dao.getRun(runId)?.toDomain() ?: throw IllegalArgumentException("Unknown run: $runId")
        val now = clock()
        db.withTransaction {
            if (rules.isNotEmpty()) {
                dao.upsertRules(rules.map { it.toEntity() })
            }
            val nextState = if (rules.isEmpty()) ExpressionRunState.DECIDED else ExpressionRunState.AWAITING_REVIEW
            dao.upsertRun(
                run.copy(
                    state = nextState,
                    decidedAt = if (rules.isEmpty()) now else null,
                    errorMessage = null,
                ).toEntity(),
            )
        }
    }

    override suspend fun reviewRule(ruleId: String, action: ExpressionReviewAction, editedRule: ExpressionRule?) {
        val current = dao.getRule(ruleId)?.toDomain() ?: return
        val now = clock()
        val reviewed: ExpressionRule = when (action) {
            ExpressionReviewAction.ADOPT -> current.copy(state = ExpressionRuleState.ADOPTED, updatedAt = now)
            ExpressionReviewAction.REJECT -> current.copy(state = ExpressionRuleState.REJECTED, updatedAt = now)
            ExpressionReviewAction.EDIT -> {
                val edited = requireNotNull(editedRule) { "编辑规则时需要提供修改后的内容" }
                edited.copy(
                    id = current.id,
                    runId = current.runId,
                    personaId = current.personaId,
                    createdAt = current.createdAt,
                    updatedAt = now,
                    state = ExpressionRuleState.ADOPTED,
                    lastInjectedAt = current.lastInjectedAt,
                    injectionCount = current.injectionCount,
                    ordinal = current.ordinal,
                )
            }
            ExpressionReviewAction.RECONSIDER -> current.copy(state = ExpressionRuleState.RECONSIDER, updatedAt = now)
            ExpressionReviewAction.RETIRE -> current.copy(state = ExpressionRuleState.RETIRED, updatedAt = now)
        }
        db.withTransaction {
            dao.upsertRule(reviewed.toEntity())
            dao.getRun(current.runId)?.toDomain()?.let { run ->
                if (run.state == ExpressionRunState.AWAITING_REVIEW) {
                    dao.upsertRun(run.copy(state = ExpressionRunState.DECIDED, decidedAt = run.decidedAt ?: now).toEntity())
                }
            }
        }
    }

    override suspend fun selectForInjection(personaId: String, limit: Int, payloadChars: Int): List<ExpressionRule> {
        val adopted = dao.getRulesByState(personaId, ExpressionRuleState.ADOPTED.name).map { it.toDomain() }
        return ExpressionEngine.selectForInjection(adopted, limit, payloadChars)
    }

    override suspend fun markInjected(ruleIds: List<String>) {
        if (ruleIds.isEmpty()) return
        dao.markInjected(ruleIds, clock().toEpochMilli())
    }

    /** Internal service helper to move a learning run through its lifecycle. */
    suspend fun updateRunState(runId: String, state: ExpressionRunState, errorMessage: String? = null) {
        val run = dao.getRun(runId)?.toDomain() ?: return
        val now = clock()
        val decided = when (state) {
            ExpressionRunState.DECIDED, ExpressionRunState.EXPIRED, ExpressionRunState.FAILED -> run.decidedAt ?: now
            else -> run.decidedAt
        }
        dao.upsertRun(run.copy(state = state, decidedAt = decided, errorMessage = errorMessage).toEntity())
    }
}
