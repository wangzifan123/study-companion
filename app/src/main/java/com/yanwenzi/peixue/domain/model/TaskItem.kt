package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class TaskItem(
    val id: String,
    val planId: String,
    val title: String,
    val status: TaskStatus = TaskStatus.TODO,
    val order: Int = 0,
    val estimatedMinutes: Int? = null,
    val note: String = "",
    val source: PlanSource = PlanSource.MANUAL,
    val selectedForRound: Boolean = false,
    val createdAt: Instant,
    val completedAt: Instant? = null,
)

enum class TaskStatus { TODO, IN_PROGRESS, DONE, SKIPPED }
