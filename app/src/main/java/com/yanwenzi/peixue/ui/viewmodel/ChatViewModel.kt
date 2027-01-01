package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.Attachment
import com.yanwenzi.peixue.domain.model.ChatEvent
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.SendMessageRequest
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.ChatUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(private val repositories: AppRepositories) : ViewModel() {

    private data class Transient(
        val attachments: List<Attachment> = emptyList(),
        val isSending: Boolean = false,
        val errorMessage: String? = null,
        val unsupportedVision: Boolean = false,
    )

    private val transient = MutableStateFlow(Transient())
    private val draftFlow = MutableStateFlow("")

    val draft: StateFlow<String> = draftFlow

    val state: StateFlow<ChatUiState> = combine(
        repositories.persona.observeActivePersona(),
        repositories.chat.observeMessages(),
        repositories.settings.observeSettings(),
        transient,
    ) { persona, messages, settings, t ->
        ChatUiState(
            activePersona = persona,
            messages = messages,
            isSending = t.isSending,
            pendingAttachments = t.attachments,
            unsupportedVision = t.unsupportedVision,
            visionModelConfigured = !settings.api.visionModel.isNullOrBlank(),
            errorMessage = t.errorMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState(isLoading = true))

    fun onDraftChange(value: String) {
        draftFlow.value = value
    }

    fun addAttachment(attachment: Attachment) {
        transient.update { it.copy(attachments = it.attachments + attachment) }
    }

    fun removeAttachment(attachmentId: String) {
        transient.update { it.copy(attachments = it.attachments.filterNot { item -> item.id == attachmentId }) }
    }

    fun clearError() {
        transient.update { it.copy(errorMessage = null) }
    }

    fun send() {
        val text = draftFlow.value.trim()
        val attachments = transient.value.attachments
        if (text.isEmpty() && attachments.isEmpty()) return
        if (transient.value.isSending) return
        draftFlow.value = ""
        sendText(text, attachments)
    }

    /** 删除失败的那条消息，并按最近一条用户消息重发。 */
    fun retry(message: Message) {
        if (transient.value.isSending) return
        viewModelScope.launch {
            repositories.chat.deleteMessage(message.id)
            val source = if (message.role == MessageRole.USER) {
                message
            } else {
                state.value.messages.lastOrNull { it.role == MessageRole.USER } ?: return@launch
            }
            sendText(source.content, source.attachments)
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch { repositories.chat.deleteMessage(messageId) }
    }

    private fun sendText(text: String, attachments: List<Attachment>) {
        transient.update {
            it.copy(attachments = emptyList(), isSending = true, errorMessage = null, unsupportedVision = false)
        }
        viewModelScope.launch {
            try {
                repositories.chat.sendMessage(SendMessageRequest(text = text, attachments = attachments))
                    .collect { event ->
                        if (event is ChatEvent.Failed) {
                            val vision = event.cause.isVisionUnsupported()
                            transient.update {
                                it.copy(
                                    errorMessage = event.cause.message ?: "发送失败",
                                    unsupportedVision = vision,
                                )
                            }
                        }
                    }
            } catch (error: Exception) {
                transient.update { it.copy(errorMessage = error.message ?: "发送失败") }
            } finally {
                transient.update { it.copy(isSending = false) }
            }
        }
    }
}

/** AI 层返回「模型不支持视觉」时，聊天页要提示换模型。 */
internal fun Throwable.isVisionUnsupported(): Boolean {
    val message = message?.lowercase().orEmpty()
    return message.contains("视觉") || message.contains("vision") || message.contains("image") && message.contains("support")
}
