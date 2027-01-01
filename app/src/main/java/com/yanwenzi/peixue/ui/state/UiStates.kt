package com.yanwenzi.peixue.ui.state

import com.yanwenzi.peixue.domain.model.*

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
    val profile: StudyProfile = StudyProfile(),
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
}

data class ChatUiState(
    val activePersona: Persona? = null,
    val messages: List<Message> = emptyList(),
    val isSending: Boolean = false,
    val unsupportedVision: Boolean = false,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

data class MessageUiState(
    val plan: StudyPlan? = null,
    val tasks: List<TaskItem> = emptyList(),
    val aiMessages: List<Message> = emptyList(),
    val stats: StudyStats? = null,
    val activeSession: StudySession? = null,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

data class ContactsUiState(
    val personas: List<Persona> = emptyList(),
    val activePersonaId: String? = null,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

data class PersonaDetailUiState(
    val persona: Persona? = null,
    val personaState: PersonaState? = null,
    val memories: List<MemoryItem> = emptyList(),
    val diaryEntries: List<DiaryEntry> = emptyList(),
    val dreams: List<Dream> = emptyList(),
    val stats: StudyStats? = null,
    val reviews: List<Review> = emptyList(),
    val pendingExpressionRules: List<ExpressionRule> = emptyList(),
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState

data class PermissionUiState(
    val rootGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val permissions: PermissionUiState = PermissionUiState(),
    val lastSyncAt: Long? = null,
    override val isLoading: Boolean = false,
    override val errorMessage: String? = null,
) : ScreenUiState
