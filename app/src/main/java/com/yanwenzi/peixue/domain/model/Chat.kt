package com.yanwenzi.peixue.domain.model

data class SendMessageRequest(
    val text: String,
    val attachments: List<Attachment> = emptyList(),
    val kind: MessageKind = MessageKind.CHAT,
)

sealed interface ChatEvent {
    data class Started(val userMessage: Message, val assistantMessage: Message) : ChatEvent
    data class Delta(val messageId: String, val text: String) : ChatEvent
    data class Completed(val message: Message) : ChatEvent
    data class Failed(val messageId: String?, val cause: Throwable) : ChatEvent
}

data class SyncResult(
    val importedCount: Int,
    val skippedCount: Int = 0,
    val syncedAt: Long,
    /** 同步失败时的可读原因；成功时为 null，默认 null 兼容旧调用。 */
    val error: String? = null,
)
