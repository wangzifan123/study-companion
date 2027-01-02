package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.ConversationItem
import com.yanwenzi.peixue.ui.state.ConversationUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 类 QQ 的消息列表：每个人格是一条会话，点进去才是聊天页。
 * 聊天记录全局只有一条，所以预览取「这个人格最近说过的那条」。
 */
class ConversationListViewModel(private val repositories: AppRepositories) : ViewModel() {

    val state: StateFlow<ConversationUiState> = combine(
        repositories.persona.observePersonas(),
        repositories.settings.observeSettings(),
        repositories.chat.observeMessages(),
    ) { personas, settings, messages ->
        ConversationUiState(
            conversations = personas.map { persona ->
                ConversationItem(
                    persona = persona,
                    lastMessage = messages.lastOrNull { it.personaId == persona.id },
                    isActive = persona.id == settings.activePersonaId,
                )
            },
            aiMessages = messages
                .filter { it.role == MessageRole.ASSISTANT }
                .sortedByDescending { it.createdAt },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConversationUiState(isLoading = true))

    /** 打开会话：切换到这个人格（只换头像与语气，历史共用）后进入聊天页。 */
    fun open(personaId: String, onOpened: () -> Unit) {
        viewModelScope.launch {
            runCatching { repositories.persona.activatePersona(personaId) }
            onOpened()
        }
    }
}
