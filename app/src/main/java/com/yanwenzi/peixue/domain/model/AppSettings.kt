package com.yanwenzi.peixue.domain.model

import java.time.LocalTime

data class AppSettings(
    val api: ApiSettings = ApiSettings(),
    val activePersonaId: String? = null,
    val onboarding: OnboardingProgress = OnboardingProgress(),
    val studyProfile: StudyProfile = StudyProfile(),
    val studySchedules: List<StudySchedule> = emptyList(),
    val checkIn: CheckInSettings = CheckInSettings(),
    val expression: ExpressionSettings = ExpressionSettings(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val recentContextCount: Int = 20,
    /** 最近一次番茄ToDo 同步的结果（持久化，重启后仍可展示同步了什么）。 */
    val lastSyncAt: Long? = null,
    val lastSyncImportedCount: Int? = null,
    val lastSyncSkippedCount: Int? = null,
    /** 最近一次番茄ToDo 同步失败的原因；成功或从未失败时为 null。 */
    val lastSyncError: String? = null,
)

data class ApiSettings(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val visionModel: String? = null,
    val embeddingModel: String? = null,
)

data class OnboardingProgress(
    val currentStep: Int = 0,
    val completed: Boolean = false,
)

data class StudyProfile(
    val educationLevel: String = "",
    val subjects: List<String> = emptyList(),
    val dailyAvailableMinutes: Int = 120,
    val goal: String = "",
)

data class StudySchedule(
    val id: String,
    val start: LocalTime,
    val end: LocalTime,
    val enabled: Boolean = true,
    val reminderEnabled: Boolean = true,
)

enum class CheckInMode { FOLLOW_TOMATO, CUSTOM_INTERVAL }

data class CheckInSettings(
    val mode: CheckInMode = CheckInMode.FOLLOW_TOMATO,
    val intervalMinutes: Int = 45,
    val quietHoursStart: LocalTime = LocalTime.of(23, 0),
    val quietHoursEnd: LocalTime = LocalTime.of(7, 0),
    val dailyBudget: Int = 6,
)

data class ExpressionSettings(
    val learningEnabled: Boolean = true,
    val autoAdoptEnabled: Boolean = false,
    val minimumConfidence: Float = 0.65f,
    val rulesPerTurn: Int = 2,
    val payloadChars: Int = 4000,
    val styleReviewEnabled: Boolean = false,
)
