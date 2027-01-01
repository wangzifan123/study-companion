package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.StudyPlan
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface PlanRepository {
    fun observePlans(date: LocalDate? = null): Flow<List<StudyPlan>>
    fun observePlan(planId: String): Flow<StudyPlan?>
    suspend fun getPlanForDate(date: LocalDate): StudyPlan?
    suspend fun upsertPlan(plan: StudyPlan)
    suspend fun deletePlan(planId: String)
}
