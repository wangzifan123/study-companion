package com.yanwenzi.peixue.domain

import com.yanwenzi.peixue.domain.model.StudyStats
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StudyStatsTest {
    @Test
    fun `completion rate handles empty and non-empty plans`() {
        val empty = StudyStats(date = LocalDate.of(2027, 1, 1))
        val completed = empty.copy(completedTaskCount = 3, totalTaskCount = 4)

        assertEquals(0f, empty.planCompletionRate)
        assertEquals(0.75f, completed.planCompletionRate)
    }
}
