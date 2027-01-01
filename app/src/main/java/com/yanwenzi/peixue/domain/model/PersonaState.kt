package com.yanwenzi.peixue.domain.model

import java.time.Instant

data class PersonaState(
    val personaId: String,
    val relationship: RelationshipState = RelationshipState(),
    val emotion: EmotionState = EmotionState(),
    val activeExpectation: ActiveExpectation? = null,
    val lastActiveAt: Instant? = null,
)

data class RelationshipState(
    val familiarity: Double = 0.0,
    val trust: Double = 0.0,
    val resonance: Double = 0.0,
    val milestone: RelationshipMilestone = RelationshipMilestone.NEW_ACQUAINTANCE,
    val dailyFamiliarityGain: Double = 0.0,
    val dailyTrustGain: Double = 0.0,
    val dailyResonanceGain: Double = 0.0,
)

enum class RelationshipMilestone {
    NEW_ACQUAINTANCE,
    WARMING_UP,
    FAMILIAR,
    TRUSTED,
    CLOSE,
    RESONANT,
    COMPANION,
    LONG_TERM,
    IRREPLACEABLE,
}

data class EmotionState(
    val valence: Int = 0,
    val negativeMode: NegativeEmotionMode? = null,
    val joy: Float = 0f,
    val warmth: Float = 0f,
    val sadness: Float = 0f,
    val anxiety: Float = 0f,
    val irritation: Float = 0f,
    val updatedAt: Instant? = null,
)

enum class NegativeEmotionMode { AVOIDANT, HURT }

data class ActiveExpectation(
    val text: String,
    val createdAt: Instant,
    val expiresAt: Instant,
)
