package com.yanwenzi.peixue.data.repo

import com.yanwenzi.peixue.data.datastore.SettingsStore
import com.yanwenzi.peixue.data.db.PeixueDatabase
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.AppSettings
import com.yanwenzi.peixue.domain.model.OnboardingProgress
import com.yanwenzi.peixue.domain.persona.PresetPersonas
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class RoomSettingsRepository(
    private val store: SettingsStore,
    private val db: PeixueDatabase,
    private val onAfterClear: suspend () -> Unit,
) : SettingsRepository {
    override fun observeSettings(): Flow<AppSettings> = store.data

    override suspend fun getSettings(): AppSettings = store.read()

    override suspend fun updateSettings(settings: AppSettings) {
        store.write(settings)
    }

    override suspend fun updateApiSettings(settings: ApiSettings) {
        val current = store.read()
        store.write(current.copy(api = settings))
    }

    override suspend fun updateOnboarding(progress: OnboardingProgress) {
        val current = store.read()
        store.write(current.copy(onboarding = progress))
    }

    override suspend fun clearAllData() {
        withContext(Dispatchers.IO) {
            store.clear()
            db.clearAllTables()
        }
        onAfterClear()
        store.write(AppSettings(activePersonaId = PresetPersonas.FRIEND_ID))
    }
}
