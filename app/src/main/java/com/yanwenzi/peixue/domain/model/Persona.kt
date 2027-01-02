package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class Persona(
    val id: String,
    val name: String,
    val tagline: String = "",
    val isPreset: Boolean = false,
    val systemPrompt: String,
    val style: PersonaStyle = PersonaStyle(),
    val avatarUri: String? = null,
    val relationshipEnabled: Boolean = false,
    val createdAt: Instant,
    /** 联系人列表排序（越小越靠前）；旧数据默认 3，预置为 0/1/2。 */
    val sortOrder: Int = 3,
)

data class PersonaStyle(
    val tone: String = "",
    val addressForUser: String = "你",
    val responseLength: ResponseLength = ResponseLength.ADAPTIVE,
    val catchphrases: List<String> = emptyList(),
    val traits: Map<String, String> = emptyMap(),
)

enum class ResponseLength { SHORT, ADAPTIVE, DETAILED }
