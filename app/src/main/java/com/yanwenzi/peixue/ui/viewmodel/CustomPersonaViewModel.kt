package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.PersonaStyle
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.CustomPersonaUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

/**
 * 自定义人格：问卷 → 试演 → 对照。
 * 保存只写 [com.yanwenzi.peixue.domain.repository.PersonaRepository.upsertPersona]，
 * 试演内容由本地按风格即时生成，不发请求。
 */
class CustomPersonaViewModel(
    private val repositories: AppRepositories,
    private val draftPersonaId: String? = null,
    initialPersona: Persona? = null,
) : ViewModel() {

    // 进入编辑页时优先用导航传入的已加载人格同步起稿，避免先渲染一帧 loading 再出表单；
    // 新建时也可以直接同步生成空白草稿（预置人格稍后异步补齐，只用于第 ③ 步对照）。
    private val initialDraft: Persona? = when {
        draftPersonaId == null -> newDraft()
        initialPersona?.id == draftPersonaId -> initialPersona
        else -> null
    }

    private val local = MutableStateFlow(
        if (initialDraft != null) {
            CustomPersonaUiState(step = 0, draft = initialDraft)
        } else {
            CustomPersonaUiState(isLoading = true)
        },
    )
    val state: StateFlow<CustomPersonaUiState> = local.asStateFlow()

    init {
        viewModelScope.launch {
            if (initialDraft != null) {
                runCatching {
                    val personas = repositories.persona.observePersonas().first()
                    local.update { it.copy(presets = personas.filter { persona -> persona.isPreset }) }
                }.onFailure { error ->
                    local.update { it.copy(errorMessage = error.message) }
                }
            } else {
                runCatching {
                    val personas = repositories.persona.observePersonas().first()
                    val existing = draftPersonaId?.let { id -> personas.firstOrNull { it.id == id } }
                    local.value = CustomPersonaUiState(
                        step = 0,
                        draft = existing ?: newDraft(),
                        presets = personas.filter { it.isPreset },
                    )
                }.onFailure { error ->
                    local.update { it.copy(isLoading = false, errorMessage = error.message) }
                }
            }
        }
    }

    fun updateDraft(transform: (Persona) -> Persona) {
        local.update { state -> state.copy(draft = state.draft?.let(transform), errorMessage = null) }
    }

    fun setStep(step: Int) {
        local.update { it.copy(step = step.coerceIn(0, 2), errorMessage = null) }
    }

    fun save(onSaved: (String) -> Unit) {
        val draft = local.value.draft ?: return
        if (!local.value.canSave) {
            local.update { it.copy(errorMessage = "名字和人格提示词不能为空") }
            return
        }
        viewModelScope.launch {
            local.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching { repositories.persona.upsertPersona(draft) }
                .onSuccess {
                    local.update { it.copy(isSaving = false) }
                    onSaved(draft.id)
                }
                .onFailure { error ->
                    local.update { it.copy(isSaving = false, errorMessage = error.message) }
                }
        }
    }

    private fun newDraft() = Persona(
        id = UUID.randomUUID().toString(),
        name = "",
        tagline = "",
        isPreset = false,
        systemPrompt = "",
        style = PersonaStyle(),
        createdAt = Instant.now(),
    )
}
