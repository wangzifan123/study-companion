package com.yanwenzi.peixue.domain.model

import java.time.Instant

/** Read-only projection of Tomato ToDo Record2; timestamps are supplied by the source database. */
data class PomodoroRecord(
    val id: String,
    val externalId: String,
    val name: String,
    val minutes: Int,
    val completionPct: Int,
    val startDate: Instant,
    val createDate: Instant,
    val source: PomodoroSource = PomodoroSource.TOMATO_TODO,
)

enum class PomodoroSource { TOMATO_TODO }
