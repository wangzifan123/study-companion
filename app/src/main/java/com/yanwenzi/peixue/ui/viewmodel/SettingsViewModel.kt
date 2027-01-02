package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yanwenzi.peixue.domain.model.AppSettings
import com.yanwenzi.peixue.domain.model.AppearanceSettings
import com.yanwenzi.peixue.domain.model.CheckInSettings
import com.yanwenzi.peixue.domain.model.ExpressionSettings
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.domain.model.StudySchedule
import com.yanwenzi.peixue.domain.model.SyncResult
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.backup.BackupManager
import com.yanwenzi.peixue.ui.state.PermissionUiState
import com.yanwenzi.peixue.ui.state.SettingsUiState
import com.yanwenzi.peixue.ui.system.PermissionInspector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 设置主页只负责分类导航与「权限 / 提醒 / 表达学习 / 数据」这些页面；
 * 模型供应商在 [ModelSettingsViewModel] 里单独管理。
 */
class SettingsViewModel(
    private val repositories: AppRepositories,
    private val permissionInspector: PermissionInspector? = null,
) : ViewModel() {

    private data class Transient(
        val isSyncing: Boolean = false,
        val isBackupBusy: Boolean = false,
        val backupMessage: String? = null,
        val isClearing: Boolean = false,
        val errorMessage: String? = null,
    )

    private val transient = MutableStateFlow(Transient())
    private val permissionState = MutableStateFlow(PermissionUiState())
    private val backupManager = BackupManager(repositories)

    init {
        refreshPermissions(probeRoot = false)
    }

    val state: StateFlow<SettingsUiState> = combine(
        repositories.settings.observeSettings(),
        transient,
        permissionState,
    ) { settings, t, permissions ->
        SettingsUiState(
            settings = settings,
            permissions = permissions,
            lastSyncAt = settings.lastSyncAt,
            lastSyncImportedCount = settings.lastSyncImportedCount,
            lastSyncSkippedCount = settings.lastSyncSkippedCount,
            isSyncing = t.isSyncing,
            isBackupBusy = t.isBackupBusy,
            backupMessage = t.backupMessage,
            isClearing = t.isClearing,
            errorMessage = t.errorMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(isLoading = true))

    fun updateStudyProfile(profile: StudyProfile) = updateSettings { it.copy(studyProfile = profile) }

    fun updateSchedules(schedules: List<StudySchedule>) = updateSettings { it.copy(studySchedules = schedules) }

    fun updateCheckIn(checkIn: CheckInSettings) = updateSettings { it.copy(checkIn = checkIn) }

    fun updateExpression(expression: ExpressionSettings) = updateSettings { it.copy(expression = expression) }

    fun updateAppearance(appearance: AppearanceSettings) = updateSettings { it.copy(appearance = appearance) }

    fun sync() {
        viewModelScope.launch {
            transient.update { it.copy(isSyncing = true, errorMessage = null) }
            val result = runCatching { repositories.pomodoro.syncFromTomatoToDo() }
                .getOrElse { error ->
                    SyncResult(
                        importedCount = 0,
                        skippedCount = 0,
                        syncedAt = System.currentTimeMillis(),
                        error = error.message?.trim()?.takeIf { it.isNotEmpty() } ?: "读取番茄ToDo失败",
                    )
                }
            val syncError = result.error
            runCatching {
                val current = repositories.settings.getSettings()
                if (syncError != null) {
                    // 失败只记录错误原因，保留上一次成功的同步时间与计数。
                    repositories.settings.updateSettings(current.copy(lastSyncError = syncError))
                } else {
                    repositories.settings.updateSettings(
                        current.copy(
                            lastSyncAt = result.syncedAt,
                            lastSyncImportedCount = result.importedCount.coerceAtLeast(0),
                            lastSyncSkippedCount = result.skippedCount.coerceAtLeast(0),
                            lastSyncError = null,
                        ),
                    )
                }
            }
            if (syncError != null) {
                transient.update {
                    it.copy(isSyncing = false, errorMessage = "番茄ToDo 同步失败：$syncError")
                }
            } else {
                transient.update { it.copy(isSyncing = false, errorMessage = null) }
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
        transient.update { it.copy(backupMessage = null, errorMessage = null) }
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            runCatching {
                val current = repositories.settings.getSettings()
                repositories.settings.updateSettings(transform(current))
            }.onFailure { error -> transient.update { it.copy(errorMessage = error.message) } }
        }
    }
}
