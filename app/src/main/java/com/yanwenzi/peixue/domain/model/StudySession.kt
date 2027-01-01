package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class StudySession(
    val id: String,
    val startAt: Instant,
    val endAt: Instant? = null,
    val source: StudySessionSource = StudySessionSource.TOMATO_NOTIFICATION,
    val note: String = "",
    val taskId: String? = null,
    val remainingSeconds: Int? = null,
)

enum class StudySessionSource { TOMATO_NOTIFICATION, MANUAL_IMPORT }
