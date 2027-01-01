package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class EmotionLog(
    val id: String,
    val at: Instant,
    val valence: Float,
    val labels: List<String> = emptyList(),
    val note: String = "",
    val source: EmotionSource = EmotionSource.USER,
)

enum class EmotionSource { USER, AI_INFERRED }
