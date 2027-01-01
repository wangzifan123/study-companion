package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class ExpressionRun(
    val id: String,
    val ownerKey: String,
    val scopeKey: String,
    val sampleMessageIds: List<String>,
    val state: ExpressionRunState = ExpressionRunState.PENDING,
    val createdAt: Instant,
    val decidedAt: Instant? = null,
    val errorMessage: String? = null,
)

enum class ExpressionRunState { PENDING, LEARNING, AWAITING_REVIEW, DECIDED, EXPIRED, FAILED }
