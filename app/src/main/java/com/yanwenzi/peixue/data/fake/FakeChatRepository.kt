package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.ChatRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class FakeChatRepository(private val store: FakeStore) : ChatRepository {
    override fun observeMessages(): Flow<List<Message>> = store.messages.map { it.sortedBy(Message::createdAt) }

    override fun observeMessage(messageId: String): Flow<Message?> =
        store.messages.map { messages -> messages.firstOrNull { it.id == messageId } }

    override fun sendMessage(request: SendMessageRequest): Flow<ChatEvent> = flow {
        val personaId = store.settings.value.activePersonaId ?: store.personas.value.first().id
        val userMessage = Message(
            id = UUID.randomUUID().toString(),
            personaId = personaId,
            role = MessageRole.USER,
            content = request.text,
            attachments = request.attachments,
            kind = request.kind,
            createdAt = store.now,
        )
        val assistantId = UUID.randomUUID().toString()
        val streamingMessage = Message(
            id = assistantId,
            personaId = personaId,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAt = store.now,
            deliveryStatus = DeliveryStatus.STREAMING,
        )
        store.messages.value += listOf(userMessage, streamingMessage)
        emit(ChatEvent.Started(userMessage, streamingMessage))

        val reply = when {
            request.text.contains("学不动") -> "辛苦你了，我们先不逼自己。可以只再学 10 分钟、换一科、休息 5 分钟，或者今天到此为止。你选哪一个都可以。"
            request.attachments.isNotEmpty() -> "我收到附件了。这里是 Fake 演示回复；接入真实 AI 后会根据附件内容继续讨论。"
            else -> "我在呢。我们先把下一步缩小：选一个 25 分钟能完成的小任务，做完后再看状态，不提前给自己加量。"
        }
        reply.chunked(10).forEach { chunk ->
            delay(25)
            store.messages.value = store.messages.value.map { message ->
                if (message.id == assistantId) message.copy(content = message.content + chunk) else message
            }
            emit(ChatEvent.Delta(assistantId, chunk))
        }
        val completed = store.messages.value.first { it.id == assistantId }.copy(deliveryStatus = DeliveryStatus.SENT)
        store.messages.value = store.messages.value.map { if (it.id == assistantId) completed else it }
        emit(ChatEvent.Completed(completed))
    }

    override suspend fun deleteMessage(messageId: String) {
        store.messages.value = store.messages.value.filterNot { it.id == messageId }
    }

    override suspend fun clearMessages() { store.messages.value = emptyList() }
}
