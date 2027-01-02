package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.ModelSettingsUiState
import com.yanwenzi.peixue.ui.system.API_PROVIDER_PRESETS
import com.yanwenzi.peixue.ui.system.ApiConnectionTester
import com.yanwenzi.peixue.ui.system.ApiModelsResult
import com.yanwenzi.peixue.ui.system.ApiProvider
import com.yanwenzi.peixue.ui.system.ApiTestResult
import com.yanwenzi.peixue.ui.system.ProviderStore
import com.yanwenzi.peixue.ui.system.dedupeProviders
import com.yanwenzi.peixue.ui.system.presetById
import com.yanwenzi.peixue.ui.system.providerUrlKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 模型设置：管理多个 OpenAI 兼容供应商，并把「启用中」的那一个同步进
 * [ApiSettings]（发请求时后端仍然只读设置里的这一份）。
 */
class ModelSettingsViewModel(
    private val repositories: AppRepositories,
    private val providerStore: ProviderStore? = null,
) : ViewModel() {

    // 初始不置 loading：列表直接渲染已有供应商，不再先闪一条进度条。
    private val local = MutableStateFlow(ModelSettingsUiState(isLoading = false))
    val state: StateFlow<ModelSettingsUiState> = local.asStateFlow()

    private val tester = ApiConnectionTester()

    init {
        val store = providerStore
        if (store == null) {
            local.update { it.copy(isLoaded = true, isLoading = false) }
        } else {
            viewModelScope.launch {
                // 先订阅存储（首帧到达即刷新列表），再收编旧接口，避免先出现空列表闪一帧。
                launch {
                    store.state.collect { providerState ->
                        val cleaned = dedupeProviders(providerState)
                        if (cleaned != providerState) {
                            runCatching { store.update { current -> dedupeProviders(current) } }
                        }
                        local.update {
                            it.copy(
                                providers = cleaned.providers,
                                activeId = cleaned.activeId,
                                isLoaded = true,
                                isLoading = false,
                            )
                        }
                    }
                }
                runCatching { adoptExistingApi(store) }
                    .onFailure { error ->
                        local.update { it.copy(isLoaded = true, isLoading = false, errorMessage = error.message) }
                    }
            }
        }
    }

    fun startCreate(presetId: String? = null) {
        val preset = presetById(presetId)
        local.update {
            it.copy(
                draftPresetId = preset?.id,
                draft = ApiProvider(
                    id = UUID.randomUUID().toString(),
                    name = preset?.name.orEmpty(),
                    baseUrl = preset?.baseUrl.orEmpty(),
                    model = preset?.sampleModel.orEmpty(),
                ),
                message = null,
                testPassed = null,
                errorMessage = null,
            )
        }
    }

    fun startEdit(providerId: String) {
        val provider = local.value.providers.firstOrNull { it.id == providerId } ?: return
        val key = providerUrlKey(provider.baseUrl)
        local.update {
            it.copy(
                draft = provider,
                draftPresetId = API_PROVIDER_PRESETS.firstOrNull { preset -> providerUrlKey(preset.baseUrl) == key }?.id,
                message = null,
                testPassed = null,
                errorMessage = null,
            )
        }
    }

    fun applyPreset(presetId: String) {
        val preset = presetById(presetId) ?: return
        local.update { state ->
            val draft = state.draft ?: return@update state
            state.copy(
                draftPresetId = preset.id,
                draft = draft.copy(
                    name = draft.name.ifBlank { preset.name },
                    baseUrl = preset.baseUrl,
                    model = if (draft.model.isBlank() || providerUrlKey(draft.baseUrl) != providerUrlKey(preset.baseUrl)) {
                        preset.sampleModel.orEmpty()
                    } else {
                        draft.model
                    },
                ),
                message = null,
                testPassed = null,
            )
        }
    }

    fun updateDraft(transform: (ApiProvider) -> ApiProvider) {
        local.update { state -> state.copy(draft = state.draft?.let(transform), message = null, testPassed = null) }
    }

    fun cancelDraft() {
        local.update { it.copy(draft = null, draftPresetId = null, message = null, testPassed = null, errorMessage = null) }
    }

    /** 拉取草稿供应商的模型列表；只有一个候选时顺手帮用户选上。 */
    fun fetchModels() {
        val draft = local.value.draft ?: return
        if (draft.baseUrl.isBlank()) {
            local.update { it.copy(message = "请先填写 Base URL", testPassed = false) }
            return
        }
        viewModelScope.launch {
            local.update { it.copy(isFetchingModels = true, message = null, testPassed = null) }
            when (val result = tester.fetchModels(draft.baseUrl, draft.apiKey)) {
                is ApiModelsResult.Success -> local.update { state ->
                    val current = state.draft ?: return@update state
                    state.copy(
                        isFetchingModels = false,
                        testPassed = true,
                        message = "已拉取 ${result.models.size} 个模型",
                        draft = current.copy(
                            models = result.models,
                            model = current.model.ifBlank { result.models.firstOrNull().orEmpty() },
                        ),
                    )
                }

                is ApiModelsResult.Failure -> local.update {
                    it.copy(isFetchingModels = false, testPassed = false, message = result.message)
                }
            }
        }
    }

    fun testDraft() {
        val draft = local.value.draft ?: return
        viewModelScope.launch {
            local.update { it.copy(isTesting = true, message = null, testPassed = null) }
            when (val result = tester.test(draft.baseUrl, draft.apiKey)) {
                is ApiTestResult.Success -> local.update {
                    it.copy(isTesting = false, testPassed = true, message = "连接成功")
                }

                is ApiTestResult.Failure -> local.update {
                    it.copy(isTesting = false, testPassed = false, message = result.message)
                }
            }
        }
    }

    fun saveDraft() {
        val draft = local.value.draft ?: return
        if (!local.value.canSaveDraft) {
            local.update { it.copy(errorMessage = "名称、Base URL 和模型都要填") }
            return
        }
        val store = providerStore ?: return
        viewModelScope.launch {
            runCatching {
                val wasEmpty = store.current().providers.isEmpty()
                store.update { current ->
                    val providers = current.providers.filterNot { it.id == draft.id } + draft
                    dedupeProviders(current.copy(providers = providers, activeId = current.activeId ?: draft.id))
                }
                val activeId = store.current().activeId
                if (wasEmpty || activeId == draft.id) applyToSettings(draft)
            }.onSuccess {
                local.update { it.copy(draft = null, draftPresetId = null, message = "已保存「${draft.name}」", errorMessage = null) }
            }.onFailure { error ->
                local.update { it.copy(errorMessage = error.message) }
            }
        }
    }

    fun setActive(providerId: String) {
        val store = providerStore ?: return
        val provider = local.value.providers.firstOrNull { it.id == providerId } ?: return
        viewModelScope.launch {
            runCatching {
                store.update { it.copy(activeId = providerId) }
                applyToSettings(provider)
            }.onSuccess {
                local.update { it.copy(message = "已启用「${provider.name}」") }
            }.onFailure { error ->
                local.update { it.copy(errorMessage = error.message) }
            }
        }
    }

    fun delete(providerId: String) {
        val store = providerStore ?: return
        viewModelScope.launch {
            runCatching {
                store.update { current ->
                    val remaining = current.providers.filterNot { it.id == providerId }
                    val nextActive = if (current.activeId == providerId) remaining.firstOrNull()?.id else current.activeId
                    current.copy(providers = remaining, activeId = nextActive)
                }
                store.current().active?.let { applyToSettings(it) }
            }.onSuccess {
                local.update { it.copy(message = "已删除供应商") }
            }.onFailure { error ->
                local.update { it.copy(errorMessage = error.message) }
            }
        }
    }

    fun clearMessage() {
        local.update { it.copy(message = null, testPassed = null, errorMessage = null) }
    }

    private suspend fun applyToSettings(provider: ApiProvider) {
        repositories.settings.updateApiSettings(
            ApiSettings(
                baseUrl = provider.baseUrl,
                apiKey = provider.apiKey,
                model = provider.model,
                visionModel = provider.visionModel,
                embeddingModel = provider.embeddingModel,
            ),
        )
    }

    /** 老数据收编：设置里已经有接口但供应商列表是空的，就自动建成第一个供应商。 */
    private suspend fun adoptExistingApi(store: ProviderStore) {
        val api = repositories.settings.getSettings().api
        if (api.baseUrl.isBlank()) return
        val raw = store.current()
        val snapshot = dedupeProviders(raw)
        if (snapshot != raw) store.update { current -> dedupeProviders(current) }
        if (snapshot.providers.isEmpty()) {
            val key = providerUrlKey(api.baseUrl)
            val preset = API_PROVIDER_PRESETS.firstOrNull { providerUrlKey(it.baseUrl) == key }
            val seeded = ApiProvider(
                id = UUID.randomUUID().toString(),
                name = preset?.name ?: api.baseUrl.substringAfter("://").substringBefore('/'),
                baseUrl = api.baseUrl,
                apiKey = api.apiKey,
                model = api.model,
                visionModel = api.visionModel,
                embeddingModel = api.embeddingModel,
            )
            store.update { it.copy(providers = listOf(seeded), activeId = seeded.id) }
            return
        }
        if (snapshot.activeId == null || snapshot.providers.none { it.id == snapshot.activeId }) {
            val key = providerUrlKey(api.baseUrl)
            val match = snapshot.providers.firstOrNull { providerUrlKey(it.baseUrl) == key }
                ?: snapshot.providers.first()
            store.update { it.copy(activeId = match.id) }
        }
    }
}
