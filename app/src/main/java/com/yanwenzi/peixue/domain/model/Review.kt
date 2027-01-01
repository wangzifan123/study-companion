package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class Review(
    val id: String,
    val sessionId: String?,
    val kind: ReviewKind,
    val text: String,
    val answers: Map<String, String> = emptyMap(),
    val createdAt: Instant,
)

enum class ReviewKind { SHORT, LONG, DAILY_SUMMARY }
