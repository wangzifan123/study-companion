package com.yanwenzi.peixue.ui.system

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 一个模型供应商（OpenAI 兼容接口）。
 * 前端自己管理「多个供应商」，真正发请求时仍只用 [com.yanwenzi.peixue.domain.model.ApiSettings]，
 * 所以这里不改任何契约：启用某个供应商时把它的地址/密钥/模型同步进设置即可。
 */
@Serializable
data class ApiProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String = "",
    val models: List<String> = emptyList(),
    val model: String = "",
    val visionModel: String? = null,
    val embeddingModel: String? = null,
)

@Serializable
data class ProviderState(
    val providers: List<ApiProvider> = emptyList(),
    val activeId: String? = null,
) {
    val active: ApiProvider? get() = providers.firstOrNull { it.id == activeId }
}

interface ProviderStore {
    val state: Flow<ProviderState>
    suspend fun update(transform: (ProviderState) -> ProviderState)
    suspend fun current(): ProviderState = state.first()
}

/** 真实的本地持久化（DataStore），文件在应用私有目录里。 */
class DataStoreProviderStore(context: Context) : ProviderStore {

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override val state: Flow<ProviderState> = appContext.providerDataStore.data.map { preferences ->
        preferences[STATE_KEY]?.let { raw ->
            runCatching { json.decodeFromString<ProviderState>(raw) }.getOrNull()
        } ?: ProviderState()
    }

    override suspend fun update(transform: (ProviderState) -> ProviderState) {
        appContext.providerDataStore.edit { preferences ->
            val current = preferences[STATE_KEY]
                ?.let { raw -> runCatching { json.decodeFromString<ProviderState>(raw) }.getOrNull() }
                ?: ProviderState()
            preferences[STATE_KEY] = json.encodeToString(ProviderState.serializer(), transform(current))
        }
    }

    private companion object {
        val STATE_KEY = stringPreferencesKey("provider_state")
    }
}

/** 预览与单测用的内存实现。 */
class InMemoryProviderStore(initial: ProviderState = ProviderState()) : ProviderStore {

    private val flow = MutableStateFlow(initial)

    override val state: Flow<ProviderState> = flow

    override suspend fun update(transform: (ProviderState) -> ProviderState) {
        flow.value = transform(flow.value)
    }
}

private val Context.providerDataStore: DataStore<Preferences> by preferencesDataStore(name = "api_providers")
