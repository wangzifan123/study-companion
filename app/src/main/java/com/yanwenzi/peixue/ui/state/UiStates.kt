package com.yanwenzi.peixue.ui.state

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.ui.system.ApiProvider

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
    val presetId: String? = null,
    val personas: List<Persona> = emptyList(),
    val selectedPersonaId: String? = null,
    val rootGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val profile: StudyProfile = StudyProfile(),
    val isTestingApi: Boolean = false,
    val apiTestMessage: String? = null,
    val apiTestPassed: Boolean? = null,
    val availableModels: List<String> = emptyList(),
    val isFetchingModels: Boolean = false,
    val modelFetchMessage: String? = null,
    /** true 表示已经完成过引导，这次是从设置里「重新走一遍」进来的，可以随时退出。 */
    val isReplay: Boolean = false,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    /** 本机服务（如 Ollama）可以不要 Key，所以这里只要求地址与模型。 */
    val canContinue: Boolean
        get() = when (step) {
            0 -> api.baseUrl.isNotBlank() && api.model.isNotBlank()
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
    val isSyncingTomato: Boolean = false,
    val syncError: String? = null,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    val roundTask: TaskItem? get() = tasks.firstOrNull { it.selectedForRound }
    val remainingTaskCount: Int get() = tasks.count { it.status != TaskStatus.DONE && it.status != TaskStatus.SKIPPED }
}

/** 消息列表里的一条会话：头像 + 名字 + 最后一条消息预览。 */
data class ConversationItem(
    val persona: Persona,
    val lastMessage: Message? = null,
    val isActive: Boolean = false,
)

/** 消息页：当前启用联系人的会话 + AI 主动消息时间线。 */
data class ConversationUiState(
    val conversations: List<ConversationItem> = emptyList(),
    /** AI 主动发出的消息（仅 assistant 角色，按时间倒序），用于消息页时间线。 */
    val aiMessages: List<Message> = emptyList(),
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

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
    val permissions: PermissionUiState = PermissionUiState(),
    val lastSyncAt: Long? = null,
    val lastSyncImportedCount: Int? = null,
    val lastSyncSkippedCount: Int? = null,
    val isSyncing: Boolean = false,
    val isBackupBusy: Boolean = false,
    val backupMessage: String? = null,
    val isClearing: Boolean = false,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

/** 模型设置：供应商列表 + 新增/编辑草稿（草稿为 null 时显示列表）。 */
data class ModelSettingsUiState(
    val providers: List<ApiProvider> = emptyList(),
    val activeId: String? = null,
    val draft: ApiProvider? = null,
    val draftPresetId: String? = null,
    val isFetchingModels: Boolean = false,
    val isTesting: Boolean = false,
    val message: String? = null,
    val testPassed: Boolean? = null,
    /** 是否已经收到过供应商存储的首帧；首帧前不显示空列表提示，避免闪一帧。 */
    val isLoaded: Boolean = false,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState {
    val active: ApiProvider? get() = providers.firstOrNull { it.id == activeId }
    val isEditing: Boolean get() = draft != null
    val canSaveDraft: Boolean
        get() = draft != null && draft.name.isNotBlank() && draft.baseUrl.isNotBlank() && draft.model.isNotBlank()
}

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
