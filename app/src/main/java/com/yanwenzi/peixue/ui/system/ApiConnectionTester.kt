package com.yanwenzi.peixue.ui.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface ApiTestResult {
    data class Success(val modelCount: Int?) : ApiTestResult
    data class Failure(val message: String) : ApiTestResult
}

/**
 * 首次启动 / 设置页的「测试连接」：只发一次 GET {baseUrl}/models 验证地址与密钥。
 * 真正的对话请求由 AI 层（B1）负责，这里不缓存、不落盘、不打印密钥。
 */
class ApiConnectionTester(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun test(baseUrl: String, apiKey: String): ApiTestResult = withContext(Dispatchers.IO) {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return@withContext ApiTestResult.Failure("Base URL 需要以 http:// 或 https:// 开头")
        }
        if (apiKey.isBlank()) return@withContext ApiTestResult.Failure("请先填写 API Key")
        val request = runCatching {
            Request.Builder()
                .url("$trimmed/models")
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .get()
                .build()
        }.getOrElse { return@withContext ApiTestResult.Failure("Base URL 格式不正确") }

        runCatching {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    ApiTestResult.Failure("HTTP ${response.code}：密钥或地址可能不正确")
                } else {
                    ApiTestResult.Success(parseModelCount(body))
                }
            }
        }.getOrElse { error ->
            ApiTestResult.Failure(error.message ?: "网络请求失败")
        }
    }

    private fun parseModelCount(body: String): Int? = runCatching {
        Json.parseToJsonElement(body).jsonObject["data"]?.jsonArray?.size
    }.getOrNull()
}
