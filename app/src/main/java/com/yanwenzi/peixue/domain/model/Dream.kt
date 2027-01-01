package com.yanwenzi.peixue.domain.model

import java.time.Instant
import java.time.LocalDate

data class Dream(
    val id: String,
    val personaId: String,
    val date: LocalDate,
    val text: String,
    val createdAt: Instant,
)
