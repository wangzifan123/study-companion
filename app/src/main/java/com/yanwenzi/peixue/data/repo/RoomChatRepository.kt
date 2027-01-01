package com.yanwenzi.peixue.data.repo

import com.yanwenzi.peixue.ai.AiContentPart
import com.yanwenzi.peixue.ai.AiErrorKind
import com.yanwenzi.peixue.ai.AiException
import com.yanwenzi.peixue.ai.AiMessage
import com.yanwenzi.peixue.ai.AttachmentLoader
import com.yanwenzi.peixue.ai.ChatCompletionRequest
import com.yanwenzi.peixue.ai.MultimodalInput
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.ai.PromptAssembler
import com.yanwenzi.peixue.ai.PromptInput
import com.yanwenzi.peixue.ai.PromptState
import com.yanwenzi.peixue.data.db.MessageDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.companion.AffectDynamics
import com.yanwenzi.peixue.domain.companion.RelationshipEngine
import com.yanwenzi.peixue.domain.expression.ReplyReviewer
import com.yanwenzi.peixue.domain.model.ChatEvent
import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.MemoryQuery
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageKind
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.SendMessageRequest
import com.yanwenzi.peixue.domain.repository.ChatRepository
import com.yanwenzi.peixue.domain.repository.ExpressionRepository
import com.yanwenzi.peixue.domain.repository.PersonaRepository
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import com.yanwenzi.peixue.service.ConversationHooks
import com.yanwenzi.peixue.service.NoOpConversationHooks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Real chat repository (B1/B7/B10/B13/B15): persists the global chat timeline, retrieves memories,
 * selects expression rules for rotation injection, assembles the budgeted prompt, streams the
 * OpenAI-compatible response, records only actually-injected material, and runs companion hooks.
 */
class RoomChatRepository(
    private val messages: MessageDao,
    private val settingsRepository: SettingsRepository,
    private val personaRepository: PersonaRepository,
    private val memoryRepository: RoomMemoryRepository,
    private val expressionRepository: ExpressionRepository,
    private val client: OpenAiCompatibleClient,
    private val attachmentLoader: AttachmentLoader,
    private val hooks: ConversationHooks = NoOpConversationHooks,
    private val promptAssembler: PromptAssembler = PromptAssembler(),
    private val replyReviewer: ReplyReviewer = ReplyReviewer(),
    private val clock: () -> Instant = { Instant.now() },
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val onMemoriesInjected: suspend (List<String>) -> Unit = {},
) : ChatRepository {
    override fun observeMessages(): Flow<List<Message>> =
        messages.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeMessage(messageId: String): Flow<Message?> =
        messages.observeById(messageId).map { it?.toDomain() }

    override fun sendMessage(request: SendMessageRequest): Flow<ChatEvent> = channelFlow {
        val now = clock()
        val settings = settingsRepository.getSettings()
        val persona = settings.activePersonaId?.let { personaRepository.getPersona(it) }
            ?: personaRepository.observeActivePersona().first()
        if (persona == null) {
            send(ChatEvent.Failed(null, AiException(AiErrorKind.NOT_CONFIGURED, "还没有可用的人格")))
            return@channelFlow
        }
        val userId = idFactory()
        val assistantId = idFactory()
        val userMessage = Message(
            id = userId,
            personaId = persona.id,
            role = MessageRole.USER,
            content = request.text,
            createdAt = now,
            kind = request.kind,
            attachments = request.attachments,
            deliveryStatus = DeliveryStatus.SENT,
        )
        val placeholder = Message(
            id = assistantId,
            personaId = persona.id,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAt = now,
            deliveryStatus = DeliveryStatus.STREAMING,
        )
        messages.upsert(userMessage.toEntity())
        messages.upsert(placeholder.toEntity())
        send(ChatEvent.Started(userMessage, placeholder))

        runCatching { hooks.onUserMessage(persona.id, request.text, now) }
        val accumulated = StringBuilder()
        try {
            val attachmentParts = MultimodalInput.buildContentParts(request.attachments, attachmentLoader)
            val attachmentText = attachmentParts.filterIsInstance<AiContentPart.Text>().joinToString("\n") { it.text }
            val queryText = request.text.ifBlank { attachmentText }.take(1000)
            val memories = if (queryText.isNotBlank()) {
                runCatching { memoryRepository.search(MemoryQuery(text = queryText, limit = 6)) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val rules = if (settings.expression.learningEnabled) {
                runCatching {
                    expressionRepository.selectForInjection(
                        persona.id,
                        settings.expression.rulesPerTurn,
                        settings.expression.payloadChars,
                    )
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val state = personaRepository.observePersonaState(persona.id).first()
            val recent = messages.getRecent((settings.recentContextCount + 4).coerceAtMost(80))
                .map { it.toDomain() }
                .filter { it.id != assistantId && it.id != userId }
                .sortedBy { it.createdAt }
            val promptState = PromptState(
                dateLine = now.atZone(zone).toLocalDate().toString(),
                studyLine = buildStudyLine(settings),
                emotionLine = AffectDynamics.describe(state.emotion),
                relationshipLine = RelationshipEngine.describe(state.relationship, persona.relationshipEnabled),
            )
            val assembled = promptAssembler.assemble(
                PromptInput(
                    persona = persona,
                    memories = memories,
                    expressionRules = rules,
                    state = promptState,
                    recentMessages = recent,
                    currentUserText = request.text,
                    currentAttachments = attachmentParts,
                    responseInstruction = buildTurnInstruction(request),
                ),
            )
            val api = settings.api
            var lastPersistedLength = 0
            val result = client.chat(
                api = api,
                request = ChatCompletionRequest(
                    model = api.model,
                    messages = assembled.messages,
                    stream = true,
                    temperature = 0.8,
                ),
                onDelta = { delta ->
                    accumulated.append(delta)
                    if (accumulated.length - lastPersistedLength >= 40) {
                        lastPersistedLength = accumulated.length
                        messages.upsert(
                            placeholder.copy(content = accumulated.toString(), deliveryStatus = DeliveryStatus.STREAMING).toEntity(),
                        )
                    }
                    send(ChatEvent.Delta(assistantId, delta))
                },
            )
            var finalText = result.content.ifBlank { accumulated.toString() }
            val injectedRules = rules.filter { it.id in assembled.injectedExpressionRuleIds.toSet() }
            if (settings.expression.styleReviewEnabled && injectedRules.isNotEmpty()) {
                finalText = replyReviewer.review(finalText, injectedRules) { prompt ->
                    client.chat(
                        api = api,
                        request = ChatCompletionRequest(
                            model = api.model,
                            messages = listOf(AiMessage.user(prompt)),
                            stream = false,
                            temperature = 0.3,
                        ),
                    ).content
                }
            }
            val completed = placeholder.copy(
                content = finalText,
                deliveryStatus = DeliveryStatus.SENT,
                injectedMemoryIds = assembled.injectedMemoryIds,
                injectedExpressionRuleIds = assembled.injectedExpressionRuleIds,
                errorMessage = null,
            )
            messages.upsert(completed.toEntity())
            // Only rules that actually entered the model request are counted as injected.
            if (assembled.injectedExpressionRuleIds.isNotEmpty()) {
                runCatching { expressionRepository.markInjected(assembled.injectedExpressionRuleIds) }
            }
            if (assembled.injectedMemoryIds.isNotEmpty()) {
                runCatching { onMemoriesInjected(assembled.injectedMemoryIds) }
            }
            send(ChatEvent.Completed(completed))
            runCatching { hooks.onAssistantReply(persona.id, request.text, finalText, now) }
        } catch (e: CancellationException) {
            runCatching {
                messages.upsert(
                    placeholder.copy(
                        content = accumulated.toString(),
                        deliveryStatus = DeliveryStatus.FAILED,
                        errorMessage = "请求已取消",
                    ).toEntity(),
                )
            }
            throw e
        } catch (t: Throwable) {
            val errorMessage = when (t) {
                is AiException -> t.userMessage
                else -> t.message?.takeIf { it.isNotBlank() } ?: "发送失败，请稍后重试"
            }
            messages.upsert(
                placeholder.copy(
                    content = accumulated.toString(),
                    deliveryStatus = DeliveryStatus.FAILED,
                    errorMessage = errorMessage,
                ).toEntity(),
            )
            send(ChatEvent.Failed(assistantId, t))
        }
    }

    override suspend fun deleteMessage(messageId: String) {
        messages.deleteById(messageId)
    }

    override suspend fun clearMessages() {
        messages.clear()
    }

    private fun buildStudyLine(settings: com.yanwenzi.peixue.domain.model.AppSettings): String {
        val profile = settings.studyProfile
        val parts = ArrayList<String>()
        if (profile.educationLevel.isNotBlank()) parts += "学段：${profile.educationLevel}"
        if (profile.subjects.isNotEmpty()) parts += "科目：${profile.subjects.joinToString("、")}"
        parts += "每天可学约 ${profile.dailyAvailableMinutes} 分钟"
        if (profile.goal.isNotBlank()) parts += "目标：${profile.goal.take(120)}"
        return parts.joinToString("；")
    }

    private fun buildTurnInstruction(request: SendMessageRequest): String? {
        val text = request.text
        return when {
            text.contains("学不动") || text.contains("不想学") || text.contains("坚持不下去") ->
                "用户现在很想放弃学习（说了类似“学不动了”的话）。先共情一两句，再把下一步变小，并给出四个选项：再学 10 分钟 / 换一科 / 休息 5 分钟 / 今天到此为止。语气真诚，不要长篇说教。"
            request.kind == MessageKind.SHORT_REVIEW ->
                "现在是一轮结束后的 30 秒–1 分钟快问复盘：只问一个最关键的问题，或对用户的回答给一句简短回应。"
            request.kind == MessageKind.LONG_REVIEW ->
                "现在进行 3–5 分钟的长复盘：温和、具体、不评判，最后给一个明天可执行的小建议。"
            request.attachments.any { it is com.yanwenzi.peixue.domain.model.Attachment.Image } ->
                "用户发来了图片，请结合图片内容和文字一起回应；如果看不清或没有收到图片内容，如实说明。"
            else -> null
        }
    }
}
