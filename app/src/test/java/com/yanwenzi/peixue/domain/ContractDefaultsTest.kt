package com.yanwenzi.peixue.domain

import com.yanwenzi.peixue.domain.model.AppSettings
import com.yanwenzi.peixue.domain.model.ExpressionDimension
import com.yanwenzi.peixue.domain.model.RelationshipState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ContractDefaultsTest {
    @Test
    fun `relationship development is opt-in`() {
        assertEquals(0.0, RelationshipState().trust, 0.0)
    }

    @Test
    fun `expression learning uses conservative defaults`() {
        val settings = AppSettings().expression

        assertFalse(settings.autoAdoptEnabled)
        assertFalse(settings.styleReviewEnabled)
        assertEquals(2, settings.rulesPerTurn)
        assertEquals(4000, settings.payloadChars)
        assertEquals(0.65f, settings.minimumConfidence)
        assertEquals(7, ExpressionDimension.entries.size)
    }
}
