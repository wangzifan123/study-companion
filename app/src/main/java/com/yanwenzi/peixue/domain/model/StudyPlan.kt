package com.yanwenzi.peixue.domain.model

import java.time.Instant
import java.time.LocalDate

data class StudyPlan(
    val id: String,
    val date: LocalDate,
    val text: String,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt,
    val source: PlanSource = PlanSource.MANUAL,
    val historicalCompletionRate: Float? = null,
    val status: PlanStatus = PlanStatus.ACTIVE,
)

enum class PlanSource { AI, MANUAL }
enum class PlanStatus { DRAFT, ACTIVE, COMPLETED, ARCHIVED }
