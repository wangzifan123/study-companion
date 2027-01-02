package com.yanwenzi.peixue.ui.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface ApiTestResult {
    data class Success(val modelCount: Int?) : ApiTestResult
    data class Failure(val message: String) : ApiTestResult
}

sealed interface ApiModelsResult {
    data class Success(val models: List<String>) : ApiModelsResult
    data class Failure(val message: String) : ApiModelsResult
}

/**
 * 「测试连接」与「获取模型列表」：都只发一次 GET {baseUrl}/models。
 * 真正的对话请求由 AI 层（B1）负责，这里不缓存、不落盘、不打印密钥。
 */
class ApiConnectionTester(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun test(baseUrl: String, apiKey: String): ApiTestResult = withContext(Dispatchers.IO) {
        when (val response = get(baseUrl, apiKey)) {
            is HttpResult.Failure -> ApiTestResult.Failure(response.message)
            is HttpResult.Success -> ApiTestResult.Success(parseModels(response.body).size.takeIf { it > 0 })
        }
    }

    /** 拉取可选模型（OpenAI 兼容的 `data[].id`）。 */
    suspend fun fetchModels(baseUrl: String, apiKey: String): ApiModelsResult = withContext(Dispatchers.IO) {
        when (val response = get(baseUrl, apiKey)) {
            is HttpResult.Failure -> ApiModelsResult.Failure(response.message)
            is HttpResult.Success -> {
                val models = parseModels(response.body)
                if (models.isEmpty()) {
                    ApiModelsResult.Failure("接口没有返回模型列表，请手动填写模型名")
                } else {
                    ApiModelsResult.Success(models)
                }
            }
        }
    }

    private sealed interface HttpResult {
        data class Success(val body: String) : HttpResult
        data class Failure(val message: String) : HttpResult
    }

    private fun get(baseUrl: String, apiKey: String): HttpResult {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return HttpResult.Failure("Base URL 需要以 http:// 或 https:// 开头")
        }
        val request = runCatching {
            Request.Builder()
                .url("$trimmed/models")
                .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer ${apiKey.trim()}") }
                .get()
                .build()
        }.getOrElse { return HttpResult.Failure("Base URL 格式不正确") }

        return runCatching {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    HttpResult.Failure("HTTP ${response.code}：密钥或地址可能不正确")
                } else {
                    HttpResult.Success(body)
                }
            }
        }.getOrElse { error -> HttpResult.Failure(error.message ?: "网络请求失败") }
    }

    private fun parseModels(body: String): List<String> = runCatching {
        val root = Json.parseToJsonElement(body).jsonObject
        val array = root["data"]?.jsonArray ?: root["models"]?.jsonArray
        array?.mapNotNull { element ->
            val obj = element.jsonObject
            (obj["id"] ?: obj["name"])?.jsonPrimitive?.content
        }?.distinct()?.sorted().orEmpty()
    }.getOrDefault(emptyList())
}
