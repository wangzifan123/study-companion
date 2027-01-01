package com.yanwenzi.peixue.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Parser for OpenAI-compatible SSE chat completion streams. Pure JVM, unit tested. */
object SseParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    sealed interface Event {
        data class Delta(val text: String) : Event
        data object Done : Event
        data class Error(val message: String) : Event
    }

    /** Handles one SSE line. Returns null for comments, blank lines, [event:] and non-data lines. */
    fun parseLine(line: String): Event? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val data = trimmed.removePrefix("data:").trim()
        if (data.isEmpty()) return null
        if (data == "[DONE]") return Event.Done
        return parseData(data)
    }

    fun parseData(data: String): Event? {
        val element = runCatching { json.parseToJsonElement(data) }.getOrNull() ?: return null
        val obj = element as? JsonObject ?: return null
        // provider-level error payload inside a stream
        val error = obj["error"]
        if (error != null) {
            val message = when (error) {
                is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull ?: error.toString()
                is JsonPrimitive -> error.contentOrNull ?: error.toString()
                else -> error.toString()
            }
            return Event.Error(message)
        }
        val choices = obj["choices"] as? JsonArray ?: return null
        val first = choices.firstOrNull() as? JsonObject ?: return null
        val delta = first["delta"] as? JsonObject
        val deltaContent = (delta?.get("content") as? JsonPrimitive)?.contentOrNull
        if (deltaContent != null) return Event.Delta(deltaContent)
        val message = first["message"] as? JsonObject
        val messageContent = extractContent(message?.get("content"))
        if (!messageContent.isNullOrEmpty()) return Event.Delta(messageContent)
        val text = (first["text"] as? JsonPrimitive)?.contentOrNull
        if (!text.isNullOrEmpty()) return Event.Delta(text)
        val finishReason = (first["finish_reason"] as? JsonPrimitive)?.contentOrNull
        if (finishReason != null) return Event.Done
        return null
    }

    /** Content can be a plain string or an array of typed parts. */
    fun extractContent(content: Any?): String? = when (content) {
        is JsonPrimitive -> content.contentOrNull
        is JsonArray -> content.mapNotNull { part ->
            when (val p = part) {
                is JsonPrimitive -> p.contentOrNull
                is JsonObject -> (p["text"] as? JsonPrimitive)?.contentOrNull
                else -> null
            }
        }.joinToString("").takeIf { it.isNotEmpty() }
        else -> null
    }
}

/** Parsing for non-streaming chat-completion responses (also used as SSE fallback). */
object OpenAiResponseParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseCompletion(body: String): ChatCompletionResult {
        val obj = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: throw AiException(AiErrorKind.PARSE, "响应不是 JSON")
        extractError(obj)?.let { throw it }
        val choices = obj["choices"] as? JsonArray
        val first = choices?.firstOrNull() as? JsonObject
            ?: throw AiException(AiErrorKind.PARSE, "响应缺少 choices")
        val message = first["message"] as? JsonObject
        val content = extractMessageContent(message?.get("content"))
            ?: SseParser.extractContent(first["text"])
            ?: throw AiException(AiErrorKind.PARSE, "响应缺少回复内容")
        return ChatCompletionResult(
            content = content,
            finishReason = (first["finish_reason"] as? JsonPrimitive)?.contentOrNull,
            model = (obj["model"] as? JsonPrimitive)?.contentOrNull,
        )
    }

    fun extractErrorMessage(body: String): String? {
        val obj = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
        val error = obj["error"]
        return when (error) {
            is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> error.contentOrNull
            else -> obj["message"]?.let { (it as? JsonPrimitive)?.contentOrNull }
        }
    }

    private fun extractError(obj: JsonObject): AiException? {
        val error = obj["error"] ?: return null
        val message = when (error) {
            is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull ?: error.toString()
            is JsonPrimitive -> error.contentOrNull
            else -> error.toString()
        }
        return AiException(AiErrorKind.BAD_REQUEST, message ?: "unknown error")
    }

    private fun extractMessageContent(content: Any?): String? = when (content) {
        is JsonPrimitive -> content.contentOrNull
        is JsonArray -> SseParser.extractContent(content)
        else -> null
    }
}
