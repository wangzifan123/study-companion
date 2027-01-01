package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.CheckInSettings
import com.yanwenzi.peixue.domain.model.ExpressionSettings
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.domain.model.StudySchedule
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.backup.BackupManager
import com.yanwenzi.peixue.ui.state.PermissionUiState
import com.yanwenzi.peixue.ui.state.SettingsUiState
import com.yanwenzi.peixue.ui.system.ApiConnectionTester
import com.yanwenzi.peixue.ui.system.ApiTestResult
import com.yanwenzi.peixue.ui.system.PermissionInspector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repositories: AppRepositories,
    private val permissionInspector: PermissionInspector? = null,
) : ViewModel() {

    private data class Transient(
        val lastSyncAt: Long? = null,
        val isSyncing: Boolean = false,
        val isTestingApi: Boolean = false,
        val apiTestMessage: String? = null,
        val apiTestPassed: Boolean? = null,
        val isBackupBusy: Boolean = false,
        val backupMessage: String? = null,
        val isClearing: Boolean = false,
        val errorMessage: String? = null,
    )

    private val transient = MutableStateFlow(Transient())
    private val permissionState = MutableStateFlow(PermissionUiState())
    private val backupManager = BackupManager(repositories)
    private val apiTester = ApiConnectionTester()

    init {
        refreshPermissions(probeRoot = false)
    }

    val state: StateFlow<SettingsUiState> = combine(
        repositories.settings.observeSettings(),
        repositories.persona.observePersonas(),
        transient,
        permissionState,
    ) { settings, personas, t, permissions ->
        SettingsUiState(
            settings = settings,
            activePersonaName = personas.firstOrNull { it.id == settings.activePersonaId }?.name,
            permissions = permissions,
            lastSyncAt = t.lastSyncAt,
            isSyncing = t.isSyncing,
            isTestingApi = t.isTestingApi,
            apiTestMessage = t.apiTestMessage,
            apiTestPassed = t.apiTestPassed,
            isBackupBusy = t.isBackupBusy,
            backupMessage = t.backupMessage,
            isClearing = t.isClearing,
            errorMessage = t.errorMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(isLoading = true))

    fun updateApi(api: ApiSettings) = updateSettings { it.copy(api = api) }

    fun updateStudyProfile(profile: StudyProfile) = updateSettings { it.copy(studyProfile = profile) }

    fun updateSchedules(schedules: List<StudySchedule>) = updateSettings { it.copy(studySchedules = schedules) }

    fun updateCheckIn(checkIn: CheckInSettings) = updateSettings { it.copy(checkIn = checkIn) }

    fun updateExpression(expression: ExpressionSettings) = updateSettings { it.copy(expression = expression) }

    fun testApi() {
        viewModelScope.launch {
            val api = repositories.settings.getSettings().api
            transient.update { it.copy(isTestingApi = true, apiTestMessage = null, apiTestPassed = null) }
            when (val result = apiTester.test(api.baseUrl, api.apiKey)) {
                is ApiTestResult.Success -> transient.update {
                    it.copy(
                        isTestingApi = false,
                        apiTestPassed = true,
                        apiTestMessage = result.modelCount?.let { count -> "连接成功，接口返回 $count 个模型" }
                            ?: "连接成功",
                    )
                }

                is ApiTestResult.Failure -> transient.update {
                    it.copy(isTestingApi = false, apiTestPassed = false, apiTestMessage = result.message)
                }
            }
        }
    }

    fun sync() {
        viewModelScope.launch {
            transient.update { it.copy(isSyncing = true, errorMessage = null) }
            runCatching { repositories.pomodoro.syncFromTomatoToDo() }
                .onSuccess { result ->
                    transient.update { it.copy(isSyncing = false, lastSyncAt = result.syncedAt) }
                }
                .onFailure { error ->
                    transient.update { it.copy(isSyncing = false, errorMessage = error.message) }
                }
        }
    }

    /** 读一次系统权限状态；[probeRoot] 为 true 时会触发 root 授权弹窗。 */
    fun refreshPermissions(probeRoot: Boolean) {
        val inspector = permissionInspector ?: return
        viewModelScope.launch {
            val root = if (probeRoot) inspector.probeRoot() else permissionState.value.rootGranted
            permissionState.value = PermissionUiState(
                rootGranted = root,
                notificationAccessGranted = inspector.notificationListenerEnabled(),
                postNotificationsGranted = inspector.postNotificationsGranted(),
            )
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            transient.update { it.copy(isClearing = true, errorMessage = null) }
            runCatching { repositories.settings.clearAllData() }
                .onSuccess {
                    transient.update {
                        it.copy(isClearing = false, backupMessage = "已清空全部数据，将回到首次启动引导")
                    }
                }
                .onFailure { error ->
                    transient.update { it.copy(isClearing = false, errorMessage = error.message) }
                }
        }
    }

    /** [write] 负责把 JSON 写进用户选定的文件（SAF 输出流）。 */
    fun exportBackup(write: suspend (String) -> Unit) {
        viewModelScope.launch {
            transient.update { it.copy(isBackupBusy = true, backupMessage = null, errorMessage = null) }
            try {
                val json = backupManager.exportJson()
                write(json)
                transient.update {
                    it.copy(isBackupBusy = false, backupMessage = "备份已导出（含 API Key，请妥善保管）")
                }
            } catch (error: Exception) {
                transient.update { it.copy(isBackupBusy = false, errorMessage = "导出失败：${error.message}") }
            }
        }
    }

    fun importBackup(text: String) {
        viewModelScope.launch {
            transient.update { it.copy(isBackupBusy = true, backupMessage = null, errorMessage = null) }
            try {
                val result = backupManager.importJson(text)
                val warning = if (result.warnings.isEmpty()) "" else "；${result.warnings.first()}"
                transient.update { it.copy(isBackupBusy = false, backupMessage = result.summary + warning) }
            } catch (error: Exception) {
                transient.update { it.copy(isBackupBusy = false, errorMessage = "导入失败：${error.message}") }
            }
        }
    }

    fun dismissMessages() {
        transient.update { it.copy(backupMessage = null, apiTestMessage = null, errorMessage = null) }
    }

    private fun updateSettings(transform: (com.yanwenzi.peixue.domain.model.AppSettings) -> com.yanwenzi.peixue.domain.model.AppSettings) {
        viewModelScope.launch {
            runCatching {
                val current = repositories.settings.getSettings()
                repositories.settings.updateSettings(transform(current))
            }.onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }
}
