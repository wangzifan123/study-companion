package com.yanwenzi.peixue.domain.stats

import com.yanwenzi.peixue.domain.model.EmotionLog
import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.domain.model.StudyStats
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pure aggregation helpers for B6 statistics (today/week minutes, completion rate, streak). */
object StudyStatsCalculator {
    fun streakDays(studyDays: Set<LocalDate>, today: LocalDate): Int {
        var streak = 0
        var cursor = today
        while (cursor in studyDays) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun dateOf(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        instant.atZone(zone).toLocalDate()

    fun buildStats(
        date: LocalDate,
        records: List<PomodoroRecord>,
        tasks: List<TaskItem>,
        emotions: List<EmotionLog>,
        allStudyDays: Set<LocalDate>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): StudyStats {
        val weekStart = date.minusDays(6)
        val todayRecords = records.filter { dateOf(it.startDate, zone) == date }
        val weekRecords = records.filter {
            val d = dateOf(it.startDate, zone)
            d >= weekStart && d <= date
        }
        return StudyStats(
            date = date,
            todayMinutes = todayRecords.sumOf { it.minutes },
            weekMinutes = weekRecords.sumOf { it.minutes },
            completedTaskCount = tasks.count { it.status == TaskStatus.DONE },
            totalTaskCount = tasks.size,
            streakDays = streakDays(allStudyDays, date),
            pomodoroCount = todayRecords.size,
            emotionTrend = emotions.sortedBy { it.at },
        )
    }
}
