package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.AppSettings
import com.yanwenzi.peixue.domain.model.OnboardingProgress
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun getSettings(): AppSettings
    suspend fun updateSettings(settings: AppSettings)
    suspend fun updateApiSettings(settings: ApiSettings)
    suspend fun updateOnboarding(progress: OnboardingProgress)
    suspend fun clearAllData()
}
