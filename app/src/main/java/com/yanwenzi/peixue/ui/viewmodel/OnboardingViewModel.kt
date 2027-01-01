package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.OnboardingProgress
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.state.OnboardingUiState
import com.yanwenzi.peixue.ui.system.ApiConnectionTester
import com.yanwenzi.peixue.ui.system.ApiTestResult
import com.yanwenzi.peixue.ui.system.PermissionInspector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 首次启动 4 步。每走一步都把进度写回设置，中断后从当前步继续。
 */
class OnboardingViewModel(
    private val repositories: AppRepositories,
    private val permissionInspector: PermissionInspector? = null,
) : ViewModel() {

    private val local = MutableStateFlow(OnboardingUiState(isLoading = true))
    val state: StateFlow<OnboardingUiState> = local.asStateFlow()

    private val apiTester = ApiConnectionTester()

    init {
        viewModelScope.launch {
            runCatching {
                val settings = repositories.settings.getSettings()
                val personas = repositories.persona.observePersonas().first()
                local.value = OnboardingUiState(
                    step = settings.onboarding.currentStep.coerceIn(0, 3),
                    api = settings.api,
                    personas = personas,
                    selectedPersonaId = settings.activePersonaId ?: personas.firstOrNull()?.id,
                    profile = settings.studyProfile,
                    notificationAccessGranted = permissionInspector?.notificationListenerEnabled() ?: false,
                    postNotificationsGranted = permissionInspector?.postNotificationsGranted() ?: false,
                )
                if (local.value.step == 2) refreshPermissions(probeRoot = true)
            }.onFailure { error ->
                local.update { it.copy(isLoading = false, errorMessage = error.message) }
            }
        }
        viewModelScope.launch {
            repositories.persona.observePersonas().collect { personas ->
                local.update { it.copy(personas = personas) }
            }
        }
    }

    fun updateApi(api: ApiSettings) {
        local.update { it.copy(api = api, apiTestMessage = null, apiTestPassed = null) }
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
        local.update { it.copy(step = target, errorMessage = null) }
        viewModelScope.launch {
            runCatching { repositories.settings.updateOnboarding(OnboardingProgress(target, completed = false)) }
        }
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
            }.onSuccess { onDone() }
                .onFailure { error -> local.update { it.copy(errorMessage = error.message) } }
        }
    }

    fun clearError() {
        local.update { it.copy(errorMessage = null) }
    }
}
