package com.yanwenzi.peixue.domain.model

import java.time.Instant
import java.time.LocalDate

data class DiaryEntry(
    val id: String,
    val personaId: String,
    val date: LocalDate,
    val text: String,
    val edited: Boolean = false,
    val source: DiarySource = DiarySource.AI,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt,
)

enum class DiarySource { AI, USER }
