package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.persona.PresetPersonas
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.ContactsUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ContactsViewModel(private val repositories: AppRepositories) : ViewModel() {

    private data class Transient(val errorMessage: String? = null)

    private val transient = MutableStateFlow(Transient())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val personaStates: Flow<Map<String, PersonaState>> = repositories.persona.observePersonas()
        .flatMapLatest { personas ->
            if (personas.isEmpty()) {
                flowOf(emptyMap())
            } else {
                combine(personas.map { repositories.persona.observePersonaState(it.id) }) { states ->
                    personas.map { it.id }.zip(states.toList()).toMap()
                }
            }
        }

    val state: StateFlow<ContactsUiState> = combine(
        repositories.persona.observePersonas(),
        repositories.settings.observeSettings(),
        personaStates,
        transient,
    ) { personas, settings, states, t ->
        ContactsUiState(
            personas = personas,
            activePersonaId = settings.activePersonaId,
            personaStates = states,
            errorMessage = t.errorMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContactsUiState(isLoading = true))

    fun activate(personaId: String) {
        viewModelScope.launch {
            runCatching { repositories.persona.activatePersona(personaId) }
                .onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun deletePersona(persona: Persona, onDeleted: (() -> Unit)? = null) {
        viewModelScope.launch {
            runCatching {
                val count = repositories.persona.observePersonas().first().size
                if (count <= 1) throw IllegalStateException("至少保留一个人格，不能删除")
                repositories.persona.deletePersona(persona.id)
            }.onSuccess {
                transient.update { it.copy(errorMessage = null) }
                onDeleted?.invoke()
            }.onFailure { error ->
                transient.update { it.copy(errorMessage = error.message ?: "删除失败") }
            }
        }
    }

    /** 拖拽排序：按传入顺序保存 sortOrder。 */
    fun reorderPersonas(orderedIds: List<String>) {
        viewModelScope.launch {
            runCatching { repositories.persona.reorderPersonas(orderedIds) }
                .onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    /** 只补回缺失的预置人格（按 PresetPersonas 原始内容）；已存在的预置/自定义不覆盖不重置。 */
    fun restoreDefaultPersonas(onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            runCatching {
                PresetPersonas.all.forEach { preset ->
                    if (repositories.persona.getPersona(preset.id) == null) {
                        repositories.persona.upsertPersona(preset)
                    }
                }
            }.onSuccess {
                transient.update { it.copy(errorMessage = null) }
                onDone?.invoke()
            }.onFailure { error ->
                transient.update { it.copy(errorMessage = error.message ?: "恢复默认人格失败") }
            }
        }
    }

    /**
     * 换头像：[avatarUri] 传 null 表示恢复成名字首字。
     * 统一写回 persona 仓库（observePersonas / observeActivePersona 都会同步到联系人、聊天页、消息页）。
     */
    fun updateAvatar(persona: Persona, avatarUri: String?) {
        viewModelScope.launch {
            runCatching {
                val current = repositories.persona.getPersona(persona.id) ?: persona
                repositories.persona.upsertPersona(current.copy(avatarUri = avatarUri))
            }.onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun clearError() {
        transient.update { it.copy(errorMessage = null) }
    }
}
