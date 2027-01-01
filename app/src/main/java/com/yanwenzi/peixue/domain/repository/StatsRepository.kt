package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.StudyStats
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface StatsRepository {
    fun observeStats(date: LocalDate): Flow<StudyStats>
}
