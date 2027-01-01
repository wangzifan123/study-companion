package com.yanwenzi.peixue.ai

import com.yanwenzi.peixue.domain.model.ApiSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object OpenAiUrls {
    private fun baseWithoutEndpoint(base: String): String {
        val trimmed = base.trim().trimEnd('/')
        return trimmed.removeSuffix("/chat/completions").trimEnd('/')
    }

    private fun hasPath(base: String): Boolean = runCatching {
        val path = URI(base).path
        !path.isNullOrBlank() && path != "/"
    }.getOrDefault(base.substringAfter("://", "").contains("/"))

    fun chatCompletions(base: String): String {
        val trimmed = base.trim().trimEnd('/')
        if (trimmed.endsWith("/chat/completions")) return trimmed
        val root = baseWithoutEndpoint(base)
        return if (hasPath(root)) "$root/chat/completions" else "$root/v1/chat/completions"
    }

    fun models(base: String): String {
        val root = baseWithoutEndpoint(base)
        return if (hasPath(root)) "$root/models" else "$root/v1/models"
    }

    fun embeddings(base: String): String {
        val root = baseWithoutEndpoint(base)
        return if (hasPath(root)) "$root/embeddings" else "$root/v1/embeddings"
    }
}

/**
 * B1: OpenAI-compatible client (/chat/completions with optional SSE streaming, /models, /embeddings).
 * Handles base URL normalisation, bearer auth, timeouts, retries for 429/5xx/network, error
 * classification and vision-unsupported detection.
 */
class OpenAiCompatibleClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val retryDelayMs: Long = 500L,
    private val maxRetries: Int = 2,
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    suspend fun chat(
        api: ApiSettings,
        request: ChatCompletionRequest,
        onDelta: suspend (String) -> Unit = {},
    ): ChatCompletionResult {
        ensureConfigured(api)
        val hasImages = request.messages.any { message -> message.content.any { it is AiContentPart.ImageUrl } }
        val effectiveModel = if (hasImages && !api.visionModel.isNullOrBlank()) api.visionModel!! else request.model.ifBlank { api.model }
        val effective = request.copy(model = effectiveModel)
        val url = OpenAiUrls.chatCompletions(api.baseUrl)
        val payload = buildChatPayload(effective).toString()

        if (!request.stream) {
            val text = executeForText(url, api.apiKey, payload, hasImages)
            return OpenAiResponseParser.parseCompletion(text)
        }

        var emitted = false
        return try {
            executeStream(url, api.apiKey, payload, hasImages) { delta ->
                emitted = true
                onDelta(delta)
            }
        } catch (e: AiException) {
            // Streaming may be unsupported by some gateways: fall back to a non-streaming call.
            if (!emitted && e.isRetryable()) {
                val text = executeForText(url, api.apiKey, payload, hasImages)
                val result = OpenAiResponseParser.parseCompletion(text)
                onDelta(result.content)
                result
            } else {
                throw e
            }
        }
    }

    suspend fun listModels(api: ApiSettings): List<String> {
        ensureConfigured(api, requireModel = false)
        val url = OpenAiUrls.models(api.baseUrl)
        val request = Request.Builder().url(url).get().header("Authorization", "Bearer ${api.apiKey}").build()
        val body = executeRequest(request)
        val element = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: throw AiException(AiErrorKind.PARSE, "模型列表响应不是 JSON")
        val data = element["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { item ->
            ((item as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull
        }
    }

    suspend fun embeddings(api: ApiSettings, inputs: List<String>): List<FloatArray> {
        ensureConfigured(api, requireModel = false)
        val model = api.embeddingModel?.takeIf { it.isNotBlank() }
            ?: throw AiException(AiErrorKind.NOT_CONFIGURED, "未配置 embedding 模型")
        if (inputs.isEmpty()) return emptyList()
        val payload = buildJsonObject {
            put("model", model)
            put("input", buildJsonArray { inputs.forEach { add(JsonPrimitive(it)) } })
        }.toString()
        val request = Request.Builder()
            .url(OpenAiUrls.embeddings(api.baseUrl))
            .header("Authorization", "Bearer ${api.apiKey}")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val body = executeRequest(request)
        val obj = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: throw AiException(AiErrorKind.PARSE, "embeddings 响应不是 JSON")
        val data = obj["data"] as? JsonArray ?: return emptyList()
        return data.sortedBy { ((it as? JsonObject)?.get("index") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0 }
            .map { item ->
                val array = (item as? JsonObject)?.get("embedding") as? JsonArray ?: JsonArray(emptyList())
                FloatArray(array.size) { index ->
                    ((array[index] as? JsonPrimitive)?.contentOrNull)?.toFloatOrNull() ?: 0f
                }
            }
    }

    /** Tests connectivity/auth: prefers /models, falls back to a tiny chat completion. */
    suspend fun testConnection(api: ApiSettings): ChatCompletionResult {
        ensureConfigured(api)
        return try {
            val models = listModels(api)
            if (models.isNotEmpty()) {
                ChatCompletionResult(content = "连接成功，可用模型 ${models.size} 个", model = api.model)
            } else {
                tinyPing(api)
            }
        } catch (e: AiException) {
            if (e.kind == AiErrorKind.BAD_REQUEST || e.kind == AiErrorKind.VISION_UNSUPPORTED) {
                tinyPing(api)
            } else {
                throw e
            }
        }
    }

    private suspend fun tinyPing(api: ApiSettings): ChatCompletionResult = chat(
        api = api,
        request = ChatCompletionRequest(
            model = api.model,
            messages = listOf(AiMessage.user("ping")),
            stream = false,
            maxTokens = 8,
        ),
    )

    private fun ensureConfigured(api: ApiSettings, requireModel: Boolean = true) {
        val missing = api.baseUrl.isBlank() || api.apiKey.isBlank() || (requireModel && api.model.isBlank())
        if (missing) throw AiException(AiErrorKind.NOT_CONFIGURED, "missing baseUrl/apiKey/model")
    }

    private fun buildChatPayload(request: ChatCompletionRequest): JsonObject = buildJsonObject {
        put("model", request.model)
        put("stream", request.stream)
        request.temperature?.let { put("temperature", it) }
        request.maxTokens?.let { put("max_tokens", it) }
        if (request.jsonMode) {
            putJsonObject("response_format") { put("type", "json_object") }
        }
        put("messages", buildJsonArray {
            for (message in request.messages) {
                add(buildJsonObject {
                    put("role", message.role)
                    val textParts = message.content.filterIsInstance<AiContentPart.Text>()
                    val hasNonText = message.content.any { it !is AiContentPart.Text }
                    if (!hasNonText) {
                        put("content", textParts.joinToString("\n") { it.text })
                    } else {
                        put("content", buildJsonArray {
                            for (part in message.content) {
                                when (part) {
                                    is AiContentPart.Text -> add(buildJsonObject {
                                        put("type", "text")
                                        put("text", part.text)
                                    })
                                    is AiContentPart.ImageUrl -> add(buildJsonObject {
                                        put("type", "image_url")
                                        putJsonObject("image_url") {
                                            put("url", part.url)
                                            part.detail?.let { detail -> put("detail", detail) }
                                        }
                                    })
                                }
                            }
                        })
                    }
                })
            }
        })
    }

    private suspend fun executeStream(
        url: String,
        apiKey: String,
        payload: String,
        hasImages: Boolean,
        onDelta: suspend (String) -> Unit,
    ): ChatCompletionResult {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val response = executeCallWithRetry(request, hasImages)
        return response.use { resp ->
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val body = resp.body ?: throw AiException(AiErrorKind.PARSE, "响应为空")
            if (contentType.contains("application/json")) {
                val text = withContext(Dispatchers.IO) { body.string() }
                val result = OpenAiResponseParser.parseCompletion(text)
                if (result.content.isNotEmpty()) onDelta(result.content)
                return@use result
            }
            withContext(Dispatchers.IO) {
                val source = body.source()
                val full = StringBuilder()
                var firstLine = true
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    if (firstLine) {
                        firstLine = false
                        val trimmed = line.trim()
                        if (trimmed.startsWith("{") && !trimmed.startsWith("data:")) {
                            // Server ignored stream=true and returned plain JSON.
                            val rest = source.readUtf8()
                            val result = OpenAiResponseParser.parseCompletion(line + "\n" + rest)
                            if (result.content.isNotEmpty()) {
                                onDelta(result.content)
                            }
                            return@withContext result
                        }
                    }
                    when (val event = SseParser.parseLine(line)) {
                        is SseParser.Event.Delta -> if (event.text.isNotEmpty()) {
                            full.append(event.text)
                            onDelta(event.text)
                        }
                        is SseParser.Event.Done -> break
                        is SseParser.Event.Error -> throw classifyStreamError(event.message)
                        null -> Unit
                    }
                }
                ChatCompletionResult(content = full.toString())
            }
        }
    }

    private suspend fun executeForText(url: String, apiKey: String, payload: String, hasImages: Boolean): String {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(request, hasImages)
    }

    private suspend fun executeRequest(request: Request, hasImages: Boolean = false): String {
        val response = executeCallWithRetry(request, hasImages)
        return response.use { resp -> withContext(Dispatchers.IO) { resp.body?.string().orEmpty() } }
    }

    private suspend fun executeCallWithRetry(request: Request, hasImages: Boolean): Response {
        var attempt = 0
        while (true) {
            if (attempt > 0) delay(retryDelayMs * (1L shl (attempt - 1)))
            try {
                val call = httpClient.newCall(request)
                val response = call.await()
                if (response.isSuccessful) return response
                val status = response.code
                val bodyText: String = withContext(Dispatchers.IO) { runCatching { response.body?.string() ?: "" }.getOrDefault("") }
                response.close()
                val error = classifyHttpError(status, bodyText, hasImages)
                if (error.isRetryable() && attempt < maxRetries) {
                    attempt++
                    continue
                }
                throw error
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                if (e.isRetryable() && attempt < maxRetries) {
                    attempt++
                    continue
                }
                throw e
            } catch (e: SocketTimeoutException) {
                if (attempt < maxRetries) {
                    attempt++
                    continue
                }
                throw AiException(AiErrorKind.TIMEOUT, e.message ?: "timeout", cause = e)
            } catch (e: InterruptedIOException) {
                throw AiException(AiErrorKind.TIMEOUT, e.message ?: "timeout", cause = e)
            } catch (e: IOException) {
                if (attempt < maxRetries) {
                    attempt++
                    continue
                }
                throw AiException(AiErrorKind.NETWORK, e.message ?: "network error", cause = e)
            }
        }
    }

    private fun classifyHttpError(status: Int, body: String, hasImages: Boolean): AiException {
        val message = OpenAiResponseParser.extractErrorMessage(body) ?: body.take(300)
        if (hasImages && AiCapabilities.looksLikeVisionUnsupported(status, body)) {
            return AiException(AiErrorKind.VISION_UNSUPPORTED, message, status)
        }
        return when (status) {
            401, 403 -> AiException(AiErrorKind.AUTH, message, status)
            429 -> AiException(AiErrorKind.RATE_LIMIT, message, status)
            in 500..599 -> AiException(AiErrorKind.SERVER, message, status)
            400, 404, 405, 413, 415, 422 -> AiException(AiErrorKind.BAD_REQUEST, message, status)
            else -> AiException(AiErrorKind.UNKNOWN, "HTTP $status: $message", status)
        }
    }

    private fun classifyStreamError(message: String): AiException {
        val lower = message.lowercase()
        return when {
            lower.contains("rate limit") || lower.contains("too many") -> AiException(AiErrorKind.RATE_LIMIT, message)
            lower.contains("context length") || lower.contains("too long") -> AiException(AiErrorKind.BAD_REQUEST, message)
            else -> AiException(AiErrorKind.UNKNOWN, message)
        }
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isCancelled) return
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (continuation.isCancelled) {
                    response.close()
                    return
                }
                continuation.resume(response)
            }
        })
        continuation.invokeOnCancellation { runCatching { cancel() } }
    }
}
