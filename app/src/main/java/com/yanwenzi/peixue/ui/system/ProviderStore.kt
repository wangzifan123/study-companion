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

/**
 * 归一化 Base URL 用于供应商匹配：trim、去掉末尾的 `/`、去掉尾部 `/v1`、host 小写。
 * 这样 `https://api.deepseek.com` 与 `https://api.deepseek.com/v1/` 会得到同一个 key。
 */
fun providerUrlKey(url: String): String {
    val trimmed = url.trim().trimEnd('/')
    if (trimmed.isEmpty()) return ""
    val schemeEnd = trimmed.indexOf("://")
    val scheme: String
    val rest: String
    if (schemeEnd >= 0) {
        scheme = trimmed.substring(0, schemeEnd).lowercase()
        rest = trimmed.substring(schemeEnd + 3)
    } else {
        scheme = ""
        rest = trimmed
    }
    val pathStart = rest.indexOf('/')
    val authority = (if (pathStart >= 0) rest.substring(0, pathStart) else rest).lowercase()
    var path = if (pathStart >= 0) rest.substring(pathStart) else ""
    path = path.trimEnd('/')
    if (path.endsWith("/v1")) path = path.removeSuffix("/v1").trimEnd('/')
    return buildString {
        if (scheme.isNotEmpty()) append(scheme).append("://")
        append(authority)
        append(path)
    }
}

/**
 * 载入时去重：同一个 [providerUrlKey] 的供应商保留信息最完整的一条
 * （优先有 API Key、已启用、可选模型更多），其余条目的空字段补到保留项上，
 * 重复项（尤其没有 Key 的）直接丢弃，activeId 指向保留项。
 */
fun dedupeProviders(state: ProviderState): ProviderState {
    if (state.providers.size <= 1) return state
    val groups = LinkedHashMap<String, MutableList<ApiProvider>>()
    state.providers.forEachIndexed { index, provider ->
        val key = providerUrlKey(provider.baseUrl).takeIf { it.isNotEmpty() } ?: "blank:${provider.id}:$index"
        groups.getOrPut(key) { mutableListOf() }.add(provider)
    }
    val keptIds = mutableMapOf<String, String>()
    val mergedProviders = ArrayList<ApiProvider>(groups.size)
    var activeId = state.activeId
    groups.values.forEach { group ->
        val keeper = group.maxWithOrNull(
            compareBy<ApiProvider>(
                { it.apiKey.isNotBlank() },
                { it.id == state.activeId },
                { it.models.size },
                { it.model.isNotBlank() },
            ),
        ) ?: return@forEach
        var merged = keeper
        group.forEach { other ->
            if (other.id == keeper.id) return@forEach
            keptIds[other.id] = keeper.id
            merged = merged.copy(
                name = merged.name.ifBlank { other.name },
                apiKey = merged.apiKey.ifBlank { other.apiKey },
                model = merged.model.ifBlank { other.model },
                visionModel = merged.visionModel?.takeIf { it.isNotBlank() } ?: other.visionModel?.takeIf { it.isNotBlank() },
                embeddingModel = merged.embeddingModel?.takeIf { it.isNotBlank() }
                    ?: other.embeddingModel?.takeIf { it.isNotBlank() },
                models = if (merged.models.isEmpty()) other.models else (merged.models + other.models).distinct(),
            )
        }
        if (group.any { it.id == state.activeId }) activeId = keeper.id
        mergedProviders += merged
    }
    val remappedActive = activeId?.let { keptIds[it] ?: it }
    return state.copy(providers = mergedProviders, activeId = remappedActive)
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
