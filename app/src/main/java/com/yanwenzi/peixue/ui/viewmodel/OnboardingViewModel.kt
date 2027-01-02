package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.OnboardingProgress
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.OnboardingUiState
import com.yanwenzi.peixue.ui.system.API_PROVIDER_PRESETS
import com.yanwenzi.peixue.ui.system.ApiConnectionTester
import com.yanwenzi.peixue.ui.system.ApiModelsResult
import com.yanwenzi.peixue.ui.system.ApiProvider
import com.yanwenzi.peixue.ui.system.ApiTestResult
import com.yanwenzi.peixue.ui.system.PermissionInspector
import com.yanwenzi.peixue.ui.system.ProviderStore
import com.yanwenzi.peixue.ui.system.dedupeProviders
import com.yanwenzi.peixue.ui.system.presetById
import com.yanwenzi.peixue.ui.system.providerUrlKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 首次启动 4 步。每走一步都把进度写回设置，中断后从当前步继续。
 * 第 ① 步选好接口后会自动拉取模型列表，并把这一套接口存成第一个模型供应商。
 */
class OnboardingViewModel(
    private val repositories: AppRepositories,
    private val permissionInspector: PermissionInspector? = null,
    private val providerStore: ProviderStore? = null,
) : ViewModel() {

    private val local = MutableStateFlow(OnboardingUiState(isLoading = true))
    val state: StateFlow<OnboardingUiState> = local.asStateFlow()

    private val apiTester = ApiConnectionTester()

    init {
        // 订阅人格列表：只更新 personas，空列表不能覆盖已经拿到的非空快照。
        viewModelScope.launch {
            repositories.persona.observePersonas().collect { personas ->
                local.update { state ->
                    if (personas.isNotEmpty() || state.personas.isEmpty()) {
                        state.copy(personas = personas)
                    } else {
                        state
                    }
                }
            }
        }
        // 初始化：在同一个协程里按顺序读 settings 和 personas.first()，
        // 拿到人格后再结束 loading 并整体填充 state，避免两步之间出现空白。
        viewModelScope.launch {
            runCatching {
                val settings = repositories.settings.getSettings()
                val personas = repositories.persona.observePersonas().first()
                // 已经完成过引导（从设置里「重新走一遍」进来）：从第 ① 步重新开始，并且随时可以退出。
                val replay = settings.onboarding.completed
                val apiKey = providerUrlKey(settings.api.baseUrl)
                val presetId = API_PROVIDER_PRESETS
                    .firstOrNull { providerUrlKey(it.baseUrl) == apiKey && apiKey.isNotEmpty() }?.id
                local.update { current ->
                    OnboardingUiState(
                        step = if (replay) 0 else settings.onboarding.currentStep.coerceIn(0, 3),
                        api = settings.api,
                        presetId = presetId,
                        isReplay = replay,
                        personas = personas.ifEmpty { current.personas },
                        selectedPersonaId = settings.activePersonaId ?: personas.firstOrNull()?.id,
                        profile = settings.studyProfile,
                        notificationAccessGranted = permissionInspector?.notificationListenerEnabled() ?: false,
                        postNotificationsGranted = permissionInspector?.postNotificationsGranted() ?: false,
                        isLoading = false,
                    )
                }
                if (local.value.step == 2) refreshPermissions(probeRoot = true)
                // 只有存过真实凭据（有 Key 或命中预设）才自动拉模型，避免对占位地址发无谓请求。
                val hasCredentials = settings.api.apiKey.isNotBlank() || presetId != null
                if (local.value.step == 0 && settings.api.baseUrl.isNotBlank() && hasCredentials) fetchModels()
            }.onFailure { error ->
                local.update { it.copy(isLoading = false, errorMessage = error.message) }
            }
        }
    }

    fun updateApi(api: ApiSettings) {
        val previous = local.value.api
        val urlChanged = providerUrlKey(previous.baseUrl) != providerUrlKey(api.baseUrl)
        local.update {
            it.copy(
                api = api,
                presetId = if (urlChanged) null else it.presetId,
                apiTestMessage = null,
                apiTestPassed = null,
                availableModels = if (urlChanged) emptyList() else it.availableModels,
                modelFetchMessage = if (urlChanged) null else it.modelFetchMessage,
            )
        }
    }

    /** 点一下预设：填好 Base URL，剩下只需要粘贴 Key。 */
    fun applyPreset(presetId: String) {
        val preset = presetById(presetId) ?: return
        local.update { state ->
            val api = state.api.copy(
                baseUrl = preset.baseUrl,
                model = if (state.api.model.isBlank() || state.presetId != preset.id) {
                    preset.sampleModel.orEmpty()
                } else {
                    state.api.model
                },
            )
            state.copy(
                api = api,
                presetId = preset.id,
                availableModels = emptyList(),
                apiTestMessage = null,
                apiTestPassed = null,
                modelFetchMessage = null,
            )
        }
    }

    fun fetchModels() {
        val api = local.value.api
        if (api.baseUrl.isBlank()) return
        viewModelScope.launch {
            local.update { it.copy(isFetchingModels = true, modelFetchMessage = null) }
            when (val result = apiTester.fetchModels(api.baseUrl, api.apiKey)) {
                is ApiModelsResult.Success -> local.update { state ->
                    state.copy(
                        isFetchingModels = false,
                        availableModels = result.models,
                        modelFetchMessage = "已拉取 ${result.models.size} 个模型，点下面的名字即可选用",
                        api = state.api.copy(model = state.api.model.ifBlank { result.models.firstOrNull().orEmpty() }),
                    )
                }

                is ApiModelsResult.Failure -> local.update {
                    it.copy(isFetchingModels = false, modelFetchMessage = result.message)
                }
            }
        }
    }

    fun testApi() {
        val api = local.value.api
        viewModelScope.launch {
            local.update { it.copy(isTestingApi = true, apiTestMessage = null, apiTestPassed = null) }
            when (val result = apiTester.test(api.baseUrl, api.apiKey)) {
                is ApiTestResult.Success -> local.update {
                    it.copy(
                        isTestingApi = false,
                        apiTestPassed = true,
                        apiTestMessage = result.modelCount?.let { count -> "连接成功，接口返回 $count 个模型" }
                            ?: "连接成功",
                    )
                }

                is ApiTestResult.Failure -> local.update {
                    it.copy(isTestingApi = false, apiTestPassed = false, apiTestMessage = result.message)
                }
            }
        }
    }

    fun selectPersona(personaId: String) {
        local.update { it.copy(selectedPersonaId = personaId) }
    }

    fun updateProfile(profile: StudyProfile) {
        local.update { it.copy(profile = profile) }
    }

    fun goToStep(step: Int) {
        val target = step.coerceIn(0, 3)
        val leavingApiStep = local.value.step == 0 && target != 0
        // 重走引导时不把 completed 改回 false，否则中途退出会被强制弹回引导页。
        val keepCompleted = local.value.isReplay
        local.update { it.copy(step = target, errorMessage = null) }
        viewModelScope.launch {
            runCatching { repositories.settings.updateOnboarding(OnboardingProgress(target, completed = keepCompleted)) }
                .onFailure { error -> local.update { it.copy(errorMessage = error.message) } }
        }
        if (leavingApiStep) persistProvider()
        if (target == 2) refreshPermissions(probeRoot = true)
    }

    fun next() {
        if (local.value.canContinue) goToStep(local.value.step + 1)
    }

    fun back() {
        goToStep(local.value.step - 1)
    }

    fun refreshPermissions(probeRoot: Boolean) {
        val inspector = permissionInspector ?: return
        viewModelScope.launch {
            val root = if (probeRoot) inspector.probeRoot() else local.value.rootGranted
            local.update {
                it.copy(
                    rootGranted = root,
                    notificationAccessGranted = inspector.notificationListenerEnabled(),
                    postNotificationsGranted = inspector.postNotificationsGranted(),
                )
            }
        }
    }

    fun finish(onDone: () -> Unit) {
        val snapshot = local.value
        viewModelScope.launch {
            runCatching {
                val current = repositories.settings.getSettings()
                repositories.settings.updateSettings(
                    current.copy(
                        api = snapshot.api,
                        activePersonaId = snapshot.selectedPersonaId ?: current.activePersonaId,
                        studyProfile = snapshot.profile,
                        onboarding = OnboardingProgress(currentStep = 3, completed = true),
                    ),
                )
                // finish 只写一次供应商：与离开第 ① 步时写入的是同一条（同一个 id）。
                persistProviderNow()
            }.onSuccess { onDone() }
                .onFailure { error -> local.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun clearError() {
        local.update { it.copy(errorMessage = null) }
    }

    /** 把第 ① 步填的接口存成模型供应商，之后在设置 → 模型设置里可以继续加。 */
    private fun persistProvider() {
        if (providerStore == null) return
        viewModelScope.launch {
            runCatching { persistProviderNow() }
                .onFailure { error -> local.update { it.copy(errorMessage = error.message) } }
        }
    }

    private suspend fun persistProviderNow() {
        val store = providerStore ?: return
        val api = local.value.api
        if (api.baseUrl.isBlank()) return
        val key = providerUrlKey(api.baseUrl)
        val snapshot = dedupeProviders(store.current())
        val matched = snapshot.providers.firstOrNull { providerUrlKey(it.baseUrl) == key }
        val models = local.value.availableModels.ifEmpty { matched?.models.orEmpty() }
        val provider = if (matched != null) {
            matched.copy(
                baseUrl = api.baseUrl,
                apiKey = api.apiKey,
                model = api.model,
                visionModel = api.visionModel ?: matched.visionModel,
                embeddingModel = api.embeddingModel ?: matched.embeddingModel,
                models = models,
            )
        } else {
            val preset = presetById(local.value.presetId)?.takeIf { providerUrlKey(it.baseUrl) == key }
                ?: API_PROVIDER_PRESETS.firstOrNull { providerUrlKey(it.baseUrl) == key }
            ApiProvider(
                id = UUID.randomUUID().toString(),
                name = preset?.name ?: api.baseUrl.substringAfter("://").substringBefore('/'),
                baseUrl = api.baseUrl,
                apiKey = api.apiKey,
                model = api.model,
                visionModel = api.visionModel,
                embeddingModel = api.embeddingModel,
                models = models,
            )
        }
        store.update { current ->
            val base = dedupeProviders(current)
            val providers = base.providers.filterNot { providerUrlKey(it.baseUrl) == key } + provider
            base.copy(providers = providers, activeId = provider.id)
        }
    }
}
