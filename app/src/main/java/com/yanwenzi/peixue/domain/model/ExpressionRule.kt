package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class ExpressionRule(
    val id: String,
    val runId: String,
    val personaId: String,
    val dimension: ExpressionDimension,
    val observation: String,
    val proposal: String,
    val kind: ExpressionKind,
    val situation: String,
    val pattern: String,
    val avoid: String = "",
    val applicability: ExpressionApplicability = ExpressionApplicability(),
    val confidence: Float,
    val evidenceHandles: List<String> = emptyList(),
    val state: ExpressionRuleState = ExpressionRuleState.PENDING,
    val ordinal: Int = 0,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt,
    val lastInjectedAt: Instant? = null,
    val injectionCount: Int = 0,
)

enum class ExpressionDimension {
    SENTENCE_RHYTHM,
    EMOJI,
    PUNCTUATION,
    DIRECTNESS,
    DICTION,
    FORMATTING,
    OTHER,
}

enum class ExpressionKind { STYLE, GRAMMAR }
enum class ExpressionRuleState { PENDING, ADOPTED, REJECTED, RECONSIDER, RETIRED }

data class ExpressionApplicability(
    val channels: List<String> = emptyList(),
    val relationshipStages: List<RelationshipMilestone> = emptyList(),
    val emotionGates: List<String> = emptyList(),
    val intents: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
)

enum class ExpressionReviewAction { ADOPT, REJECT, EDIT, RECONSIDER, RETIRE }
