package com.yanwenzi.peixue.domain.model

import java.time.LocalDate

data class StudyStats(
    val date: LocalDate,
    val todayMinutes: Int = 0,
    val weekMinutes: Int = 0,
    val completedTaskCount: Int = 0,
    val totalTaskCount: Int = 0,
    val streakDays: Int = 0,
    val pomodoroCount: Int = 0,
    val emotionTrend: List<EmotionLog> = emptyList(),
) {
    val planCompletionRate: Float
        get() = if (totalTaskCount == 0) 0f else completedTaskCount.toFloat() / totalTaskCount
}
