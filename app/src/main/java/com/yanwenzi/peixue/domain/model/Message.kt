package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class Message(
    val id: String,
    val personaId: String,
    val role: MessageRole,
    val content: String,
    val createdAt: Instant,
    val kind: MessageKind = MessageKind.CHAT,
    val attachments: List<Attachment> = emptyList(),
    val injectedMemoryIds: List<String> = emptyList(),
    val injectedExpressionRuleIds: List<String> = emptyList(),
    val deliveryStatus: DeliveryStatus = DeliveryStatus.SENT,
    val errorMessage: String? = null,
)

enum class MessageRole { USER, ASSISTANT, SYSTEM }
enum class MessageKind { CHAT, PROACTIVE, PLAN, SHORT_REVIEW, LONG_REVIEW }
enum class DeliveryStatus { SENDING, STREAMING, SENT, FAILED }

sealed interface Attachment {
    val id: String
    val displayName: String
    val mimeType: String

    data class Image(
        override val id: String,
        override val displayName: String,
        override val mimeType: String = "image/*",
        val contentUri: String,
    ) : Attachment

    data class TextFile(
        override val id: String,
        override val displayName: String,
        override val mimeType: String,
        val contentUri: String,
        val text: String,
    ) : Attachment
}
