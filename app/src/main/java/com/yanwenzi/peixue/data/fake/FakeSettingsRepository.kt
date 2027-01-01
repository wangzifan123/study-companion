package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class FakeSettingsRepository(private val store: FakeStore) : SettingsRepository {
    override fun observeSettings(): Flow<AppSettings> = store.settings
    override suspend fun getSettings(): AppSettings = store.settings.value
    override suspend fun updateSettings(settings: AppSettings) { store.settings.value = settings }
    override suspend fun updateApiSettings(settings: ApiSettings) {
        store.settings.value = store.settings.value.copy(api = settings)
    }
    override suspend fun updateOnboarding(progress: OnboardingProgress) {
        store.settings.value = store.settings.value.copy(onboarding = progress)
    }
    override suspend fun clearAllData() = store.clearUserData()
}
