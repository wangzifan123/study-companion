package com.yanwenzi.peixue.ui.state

import com.yanwenzi.peixue.domain.model.*

/**
 * 各屏 UiState 统一带 loading / error；字段只增不改，C3 冻结的字段保持原名。
 * 约定：写操作产生的瞬时提示走 [ScreenUiState.errorMessage] 或各屏的 *Message 字段。
 */
interface ScreenUiState {
    val isLoading: Boolean
    val errorMessage: String?
}

data class OnboardingUiState(
    val step: Int = 0,
    val api: ApiSettings = ApiSettings(),
    val personas: List<Persona> = emptyList(),
    val selectedPersonaId: String? = null,
    val rootGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val profile: StudyProfile = StudyProfile(),
    val isTestingApi: Boolean = false,
    val apiTestMessage: String? = null,
    val apiTestPassed: Boolean? = null,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    val canContinue: Boolean
        get() = when (step) {
            0 -> api.baseUrl.isNotBlank() && api.apiKey.isNotBlank() && api.model.isNotBlank()
            1 -> selectedPersonaId != null
            2 -> true
            else -> profile.educationLevel.isNotBlank() && profile.dailyAvailableMinutes > 0
        }

    val stepCount: Int get() = 4
}

data class ChatUiState(
    val activePersona: Persona? = null,
    val messages: List<Message> = emptyList(),
    val isSending: Boolean = false,
    val pendingAttachments: List<Attachment> = emptyList(),
    val unsupportedVision: Boolean = false,
    val visionModelConfigured: Boolean = false,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    val canSend: Boolean get() = !isSending
    val streamingMessageId: String? get() = messages.firstOrNull { it.deliveryStatus == DeliveryStatus.STREAMING }?.id
}

data class MessageUiState(
    val plan: StudyPlan? = null,
    val tasks: List<TaskItem> = emptyList(),
    val aiMessages: List<Message> = emptyList(),
    val stats: StudyStats? = null,
    val activeSession: StudySession? = null,
    val todayRecords: List<PomodoroRecord> = emptyList(),
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    val roundTask: TaskItem? get() = tasks.firstOrNull { it.selectedForRound }
    val remainingTaskCount: Int get() = tasks.count { it.status != TaskStatus.DONE && it.status != TaskStatus.SKIPPED }
}

data class ContactsUiState(
    val personas: List<Persona> = emptyList(),
    val activePersonaId: String? = null,
    val personaStates: Map<String, PersonaState> = emptyMap(),
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

data class PersonaDetailUiState(
    val persona: Persona? = null,
    val personaState: PersonaState? = null,
    val memories: List<MemoryItem> = emptyList(),
    val memoryQuery: String = "",
    val diaryEntries: List<DiaryEntry> = emptyList(),
    val dreams: List<Dream> = emptyList(),
    val emotionLogs: List<EmotionLog> = emptyList(),
    val stats: StudyStats? = null,
    val reviews: List<Review> = emptyList(),
    val pendingExpressionRules: List<ExpressionRule> = emptyList(),
    val expressionRules: List<ExpressionRule> = emptyList(),
    val expressionRuns: List<ExpressionRun> = emptyList(),
    val pomodoroRecords: List<PomodoroRecord> = emptyList(),
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    val adoptedRuleCount: Int get() = expressionRules.count { it.state == ExpressionRuleState.ADOPTED }
}

data class PermissionUiState(
    val rootGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
) {
    val allGranted: Boolean get() = rootGranted && notificationAccessGranted && postNotificationsGranted
}

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val activePersonaName: String? = null,
    val permissions: PermissionUiState = PermissionUiState(),
    val lastSyncAt: Long? = null,
    val isSyncing: Boolean = false,
    val isTestingApi: Boolean = false,
    val apiTestMessage: String? = null,
    val apiTestPassed: Boolean? = null,
    val isBackupBusy: Boolean = false,
    val backupMessage: String? = null,
    val isClearing: Boolean = false,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

/** 自定义人格：问卷 → 试演 → 对照，三步共用一份草稿。 */
data class CustomPersonaUiState(
    val step: Int = 0,
    val draft: Persona? = null,
    val presets: List<Persona> = emptyList(),
    val isSaving: Boolean = false,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    val canSave: Boolean
        get() = draft != null && draft.name.isNotBlank() && draft.systemPrompt.isNotBlank()
}
