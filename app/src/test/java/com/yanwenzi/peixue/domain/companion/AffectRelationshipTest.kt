package com.yanwenzi.peixue.domain.companion

import com.yanwenzi.peixue.domain.model.EmotionState
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.model.RelationshipMilestone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AffectRelationshipTest {
    private val t0: Instant = Instant.parse("2026-03-01T10:00:00Z")

    @Test
    fun valenceDecaysWithHalfLife() {
        val positive = EmotionState(valence = 4, updatedAt = t0)
        val after90 = AffectDynamics.decayedValence(positive, t0.plusSeconds(90 * 60))
        assertEquals(2.0, after90, 1e-6)

        val negative = EmotionState(valence = -2, updatedAt = t0)
        val after120 = AffectDynamics.decayedValence(negative, t0.plusSeconds(120 * 60))
        assertEquals(-1.0, after120, 1e-6)
        // Negative decays slower than positive: after 90min negative is still > half magnitude.
        val neg90 = AffectDynamics.decayedValence(negative, t0.plusSeconds(90 * 60))
        assertTrue(neg90 < -1.0)
    }

    @Test
    fun turnStepIsClampedToPlusMinusOneAndRepairWorks() {
        val signal = AffectSignal(valenceDelta = 5.0)
        val one = AffectDynamics.applyTurn(EmotionState(), signal, t0)
        assertEquals(1, one.valence)

        val sorry = AffectSignal(valenceDelta = -1.0, apology = true, negativeMode = com.yanwenzi.peixue.domain.model.NegativeEmotionMode.HURT)
        val repaired = AffectDynamics.applyTurn(EmotionState(valence = -1, updatedAt = t0), sorry, t0)
        // -1 - 1 + 0.35 = -1.65 -> round to -2
        assertEquals(-2, repaired.valence)

        val apologyOnly = AffectDynamics.applyTurn(EmotionState(valence = 0, updatedAt = t0), AffectSignal(apology = true), t0)
        assertEquals(0, apologyOnly.valence) // 0.35 rounds to 0

        val comfort = AffectDynamics.applyTurn(EmotionState(valence = 0, updatedAt = t0), AffectSignal(comfort = true), t0)
        assertEquals(0, comfort.valence) // +0.25 rounds to 0 from neutral
        val warmSignal = AffectAnalyzer.analyze("抱抱，别难过，我在")
        assertTrue(warmSignal.comfort)
        assertTrue(warmSignal.warmth > 0f)
        // -0.45 from negative words + 0.25 comfort repair = -0.2 -> rounds to 0 from neutral
        assertEquals(0, AffectDynamics.applyTurn(EmotionState(valence = 0, updatedAt = t0), warmSignal, t0).valence)
    }

    @Test
    fun analyzerDetectsApologyAndNegativeCues() {
        val apology = AffectAnalyzer.analyze("对不起，是我不好")
        assertTrue(apology.apology)

        val sad = AffectAnalyzer.analyze("今天好累，学不动了，好难过")
        assertTrue(sad.valenceDelta < 0)
        assertTrue(sad.sadness > 0f)

        val happy = AffectAnalyzer.analyze("太好了，今天任务全部完成，很开心")
        assertTrue(happy.valenceDelta > 0)
        assertTrue(happy.joy > 0f)
    }

    @Test
    fun relationshipDisabledNeverGrows() {
        val state = PersonaState(personaId = "p")
        val result = RelationshipEngine.applyTurn(
            state = state,
            signal = AffectSignal(valenceDelta = 1.0, selfDisclosure = true, sharedFeeling = true),
            relationshipEnabled = false,
            now = t0,
            todayEpochDay = 10,
            dailyResetEpochDay = 10,
        )
        assertEquals(0.0, result.state.relationship.familiarity, 1e-9)
        assertEquals(0.0, result.state.relationship.trust, 1e-9)
        assertEquals(1, result.state.emotion.valence)
    }

    @Test
    fun relationshipDailyCapsAndMilestones() {
        val day = 10L
        var state = PersonaState(personaId = "p")
        val signal = AffectSignal(valenceDelta = 0.5, selfDisclosure = true, sharedFeeling = true)
        repeat(30) { index ->
            val result = RelationshipEngine.applyTurn(
                state = state,
                signal = signal,
                relationshipEnabled = true,
                now = t0.plusSeconds(index * 60L),
                todayEpochDay = day,
                dailyResetEpochDay = day,
            )
            state = result.state
        }
        assertEquals(RelationshipEngine.DAILY_FAMILIARITY_CAP, state.relationship.familiarity, 1e-6)
        assertEquals(RelationshipEngine.DAILY_TRUST_CAP, state.relationship.trust, 1e-6)
        assertEquals(RelationshipEngine.DAILY_RESONANCE_CAP, state.relationship.resonance, 1e-6)

        // Next day resets the daily accumulators, so growth can continue.
        val nextDay = RelationshipEngine.applyTurn(
            state = state,
            signal = signal,
            relationshipEnabled = true,
            now = t0.plusSeconds(86400),
            todayEpochDay = day + 1,
            dailyResetEpochDay = day,
        )
        assertTrue(nextDay.state.relationship.familiarity > RelationshipEngine.DAILY_FAMILIARITY_CAP)

        assertEquals(RelationshipMilestone.NEW_ACQUAINTANCE, RelationshipEngine.milestoneFor(0.0))
        assertEquals(RelationshipMilestone.WARMING_UP, RelationshipEngine.milestoneFor(10.0))
        assertEquals(RelationshipMilestone.FAMILIAR, RelationshipEngine.milestoneFor(30.0))
        assertEquals(RelationshipMilestone.FAMILIAR, RelationshipEngine.milestoneFor(119.9))
        assertEquals(RelationshipMilestone.TRUSTED, RelationshipEngine.milestoneFor(120.0))
        assertEquals(RelationshipMilestone.IRREPLACEABLE, RelationshipEngine.milestoneFor(5000.0))
        assertTrue(RelationshipEngine.milestoneHint(RelationshipMilestone.TRUSTED).isNotBlank())
        assertTrue(RelationshipEngine.describe(state.relationship, enabled = false).contains("未开启"))
        assertNull(state.relationship.takeIf { it.milestone == null })
    }
}
