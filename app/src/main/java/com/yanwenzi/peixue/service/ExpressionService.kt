package com.yanwenzi.peixue.service

import com.yanwenzi.peixue.ai.AiException
import com.yanwenzi.peixue.ai.AiMessage
import com.yanwenzi.peixue.ai.ChatCompletionRequest
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.data.db.MessageDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.repo.RoomExpressionRepository
import com.yanwenzi.peixue.domain.expression.ExpressionEngine
import com.yanwenzi.peixue.domain.model.ExpressionReviewAction
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.ExpressionRun
import com.yanwenzi.peixue.domain.model.ExpressionRunState
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.UUID

sealed interface ExpressionLearnOutcome {
    data class Success(val run: ExpressionRun, val candidates: List<ExpressionRule>) : ExpressionLearnOutcome
    data class Failure(val message: String, val runId: String? = null) : ExpressionLearnOutcome
}

/**
 * B10 expression learning service: authorized recent samples -> LLM (7 dimensions) -> pending
 * candidates awaiting manual review. Raw sample text is not persisted with candidates, only
 * evidence handles. Auto-adoption is off by default and requires >= 0.85 confidence when enabled.
 */
class ExpressionService(
    private val repository: RoomExpressionRepository,
    private val messageDao: MessageDao,
    private val settingsRepository: SettingsRepository,
    private val client: OpenAiCompatibleClient,
    private val clock: () -> Instant = { Instant.now() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun learnFromRecent(personaId: String): ExpressionLearnOutcome {
        val settings = settingsRepository.getSettings()
        if (!settings.expression.learningEnabled) {
            return ExpressionLearnOutcome.Failure("表达学习已在设置中关闭")
        }
        val now = clock()
        val messages = messageDao.getRecent(160).map { it.toDomain() }
        val samples = ExpressionEngine.selectSamples(messages, now)
        if (samples.size < ExpressionEngine.MIN_SAMPLES) {
            return ExpressionLearnOutcome.Failure("最近可学习的对话太少（至少需要 ${ExpressionEngine.MIN_SAMPLES} 条）")
        }
        val run = repository.createLearningRun(personaId, samples.map { it.messageId })
        repository.updateRunState(run.id, ExpressionRunState.LEARNING)
        if (settings.api.baseUrl.isBlank() || settings.api.apiKey.isBlank() || settings.api.model.isBlank()) {
            repository.updateRunState(run.id, ExpressionRunState.FAILED, "未配置 AI 接口")
            return ExpressionLearnOutcome.Failure("还没有配置 AI 接口，无法学习表达", run.id)
        }
        val prompt = ExpressionEngine.buildLearningPrompt(samples)
        val raw = try {
            client.chat(
                api = settings.api,
                request = ChatCompletionRequest(
                    model = settings.api.model,
                    messages = listOf(
                        AiMessage.system("你是表达风格分析助手，只输出合法 JSON。"),
                        AiMessage.user(prompt),
                    ),
                    stream = false,
                    temperature = 0.2,
                ),
            ).content
        } catch (e: AiException) {
            repository.updateRunState(run.id, ExpressionRunState.FAILED, e.userMessage)
            return ExpressionLearnOutcome.Failure(e.userMessage, run.id)
        } catch (e: Exception) {
            repository.updateRunState(run.id, ExpressionRunState.FAILED, e.message ?: "学习失败")
            return ExpressionLearnOutcome.Failure(e.message ?: "学习失败", run.id)
        }
        val validIds = samples.map { it.messageId }.toSet()
        val parsed = ExpressionEngine.parseCandidates(
            raw = raw,
            runId = run.id,
            personaId = personaId,
            validMessageIds = validIds,
            now = now,
            minConfidence = settings.expression.minimumConfidence,
            idFactory = idFactory,
        )
        val autoAdopt = settings.expression.autoAdoptEnabled
        val rules = parsed.map { rule ->
            if (autoAdopt && rule.confidence >= ExpressionEngine.AUTO_ADOPT_MIN_CONFIDENCE) {
                rule.copy(state = ExpressionRuleState.ADOPTED)
            } else {
                rule
            }
        }
        repository.saveCandidates(run.id, rules)
        if (rules.isNotEmpty() && rules.all { it.state == ExpressionRuleState.ADOPTED }) {
            repository.updateRunState(run.id, ExpressionRunState.DECIDED)
        }
        val updatedRun = repository.observeRuns(personaId).first().firstOrNull { it.id == run.id } ?: run
        return ExpressionLearnOutcome.Success(updatedRun, rules)
    }

    suspend fun reviewRule(ruleId: String, action: ExpressionReviewAction, editedRule: ExpressionRule? = null) {
        repository.reviewRule(ruleId, action, editedRule)
    }
}
