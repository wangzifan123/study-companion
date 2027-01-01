package com.yanwenzi.peixue.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Tolerant JSON extraction for LLM outputs: handles markdown code fences, prose before/after the
 * JSON payload, trailing commas and single-line comments.
 */
object JsonOutput {
    private val lenient = Json {
        isLenient = true
        ignoreUnknownKeys = true
        allowTrailingComma = true
    }

    fun parseObject(raw: String): JsonObject? {
        val element = extractJsonValue(raw) ?: return null
        return element as? JsonObject
    }

    fun parseArray(raw: String): JsonArray? {
        val element = extractJsonValue(raw) ?: return null
        return element as? JsonArray
    }

    fun extractJsonValue(raw: String): JsonElement? {
        val cleaned = stripFences(raw)
        parseOrNull(cleaned)?.let { return it }
        // Scan for the first '{' or '[' and try balanced substrings.
        val starts = cleaned.indices.filter { cleaned[it] == '{' || cleaned[it] == '[' }
        for (start in starts) {
            val end = findBalancedEnd(cleaned, start) ?: continue
            parseOrNull(cleaned.substring(start, end + 1))?.let { return it }
        }
        return null
    }

    private fun parseOrNull(text: String): JsonElement? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return runCatching { lenient.parseToJsonElement(trimmed) }.getOrNull()
    }

    private fun stripFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline < 0) return trimmed
        val withoutHeader = trimmed.substring(firstNewline + 1)
        val closing = withoutHeader.lastIndexOf("```")
        return if (closing >= 0) withoutHeader.substring(0, closing).trim() else withoutHeader.trim()
    }

    private fun findBalancedEnd(text: String, start: Int): Int? {
        val open = text[start]
        val close = if (open == '{') '}' else ']'
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return null
    }
}

fun JsonObject.stringOrNull(key: String): String? {
    val value = this[key] ?: return null
    if (value is JsonNull) return null
    return (value as? JsonPrimitive)?.content
}

fun JsonObject.string(key: String, default: String = ""): String = stringOrNull(key) ?: default

fun JsonObject.floatOrNull(key: String): Float? {
    val value = this[key] as? JsonPrimitive ?: return null
    return value.floatOrNull ?: value.doubleOrNull?.toFloat() ?: value.content.toFloatOrNull()
}

fun JsonObject.doubleOrNull(key: String): Double? {
    val value = this[key] as? JsonPrimitive ?: return null
    return value.doubleOrNull ?: value.content.toDoubleOrNull()
}

fun JsonObject.intOrNull(key: String): Int? {
    val value = this[key] as? JsonPrimitive ?: return null
    return value.intOrNull ?: value.doubleOrNull?.toInt() ?: value.content.toIntOrNull()
}

fun JsonObject.boolOrNull(key: String): Boolean? {
    val value = this[key] as? JsonPrimitive ?: return null
    return value.booleanOrNull ?: when (value.content.lowercase()) {
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        else -> null
    }
}

fun JsonObject.stringList(key: String): List<String> {
    val array = this[key] as? JsonArray ?: return emptyList()
    return array.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }
}
