package com.yanwenzi.peixue.ai

import java.io.IOException

sealed interface AiContentPart {
    data class Text(val text: String) : AiContentPart
    data class ImageUrl(val url: String, val detail: String? = null) : AiContentPart
}

data class AiMessage(
    val role: String,
    val content: List<AiContentPart>,
) {
    fun textOnly(): String = content.filterIsInstance<AiContentPart.Text>().joinToString("\n") { it.text }

    companion object {
        fun system(text: String) = AiMessage("system", listOf(AiContentPart.Text(text)))
        fun user(text: String) = AiMessage("user", listOf(AiContentPart.Text(text)))
        fun assistant(text: String) = AiMessage("assistant", listOf(AiContentPart.Text(text)))
    }
}

data class ChatCompletionRequest(
    val model: String,
    val messages: List<AiMessage>,
    val stream: Boolean = true,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
    val jsonMode: Boolean = false,
)

data class ChatCompletionResult(
    val content: String,
    val finishReason: String? = null,
    val model: String? = null,
)

enum class AiErrorKind {
    NOT_CONFIGURED,
    AUTH,
    RATE_LIMIT,
    TIMEOUT,
    NETWORK,
    SERVER,
    BAD_REQUEST,
    VISION_UNSUPPORTED,
    PARSE,
    CANCELLED,
    UNKNOWN,
}

class AiException(
    val kind: AiErrorKind,
    message: String,
    val httpStatus: Int? = null,
    cause: Throwable? = null,
) : IOException(message, cause) {
    /** User-facing Chinese message suitable for UiState.errorMessage / Snackbar. */
    val userMessage: String
        get() = when (kind) {
            AiErrorKind.NOT_CONFIGURED -> "还没有配置 AI 接口，请先在设置里填写 Base URL、API Key 和模型名。"
            AiErrorKind.AUTH -> "API Key 无效或没有权限，请到设置里检查。"
            AiErrorKind.RATE_LIMIT -> "请求太频繁或额度不足，请稍后再试。"
            AiErrorKind.TIMEOUT -> "请求超时，请检查网络或稍后重试。"
            AiErrorKind.NETWORK -> "网络连接失败，请检查网络和 Base URL。"
            AiErrorKind.SERVER -> "模型服务暂时不可用，请稍后重试。"
            AiErrorKind.BAD_REQUEST -> "请求被模型服务拒绝：${message ?: "请检查模型名与参数"}"
            AiErrorKind.VISION_UNSUPPORTED -> "当前模型不支持图片输入，请在设置中更换支持视觉的模型。"
            AiErrorKind.PARSE -> "模型返回的内容无法解析，请重试或换一个模型。"
            AiErrorKind.CANCELLED -> "请求已取消。"
            AiErrorKind.UNKNOWN -> message?.takeIf { it.isNotBlank() } ?: "请求失败，请稍后重试。"
        }

    fun isRetryable(): Boolean = when (kind) {
        AiErrorKind.RATE_LIMIT, AiErrorKind.TIMEOUT, AiErrorKind.NETWORK, AiErrorKind.SERVER -> true
        else -> false
    }
}

object AiCapabilities {
    const val VISION_FALLBACK_HINT = "当前模型不支持图片输入，请在设置中更换支持视觉的模型。"

    /**
     * Detects whether an error response means the chosen model cannot accept image content.
     * Different OpenAI-compatible providers word this differently, so we match a few patterns.
     */
    fun looksLikeVisionUnsupported(status: Int, body: String): Boolean {
        if (status != 400 && status != 415 && status != 422) return false
        val lower = body.lowercase()
        val mentionsImage = lower.contains("image") || lower.contains("vision") || lower.contains("multimodal") ||
            lower.contains("image_url") || body.contains("图片") || body.contains("图像") || body.contains("视觉")
        val mentionsUnsupported = lower.contains("support") || lower.contains("not allowed") || lower.contains("unsupported") ||
            lower.contains("invalid") || lower.contains("cannot") || lower.contains("unknown") || lower.contains("unsupportedcontent") ||
            body.contains("不支持") || body.contains("无法")
        return mentionsImage && mentionsUnsupported
    }
}
