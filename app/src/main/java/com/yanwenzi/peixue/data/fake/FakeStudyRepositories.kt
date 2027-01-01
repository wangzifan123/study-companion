package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.PomodoroRepository
import com.yanwenzi.peixue.domain.repository.StatsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FakePomodoroRepository(private val store: FakeStore) : PomodoroRepository {
    override fun observeRecords(from: Instant, to: Instant): Flow<List<PomodoroRecord>> =
        store.pomodoroRecords.map { records ->
            records.filter { it.startDate >= from && it.startDate < to }.sortedByDescending(PomodoroRecord::startDate)
        }

    override fun observeSessions(from: Instant, to: Instant): Flow<List<StudySession>> =
        store.sessions.map { sessions ->
            sessions.filter { it.startAt >= from && it.startAt < to }.sortedByDescending(StudySession::startAt)
        }

    override suspend fun syncFromTomatoToDo(): SyncResult = SyncResult(0, store.pomodoroRecords.value.size, store.now.toEpochMilli())

    override suspend fun upsertSession(session: StudySession) {
        store.sessions.value = store.sessions.value.filterNot { it.id == session.id } + session
    }
}

class FakeStatsRepository(private val store: FakeStore) : StatsRepository {
    override fun observeStats(date: LocalDate): Flow<StudyStats> = combine(
        FakeTaskRepository(store).observeTasksForDate(date),
        store.pomodoroRecords,
        store.emotionLogs,
    ) { tasks, records, emotions ->
        val zone = ZoneId.systemDefault()
        val weekRecords = records.filter { record ->
            val recordDate = record.startDate.atZone(zone).toLocalDate()
            recordDate >= date.minusDays(6) && recordDate <= date
        }
        val todayRecords = weekRecords.filter { it.startDate.atZone(zone).toLocalDate() == date }
        var streak = 0
        var cursor = date
        val studyDays = records.mapTo(mutableSetOf()) { it.startDate.atZone(zone).toLocalDate() }
        while (cursor in studyDays) {
            streak++
            cursor = cursor.minusDays(1)
        }
        StudyStats(
            date = date,
            todayMinutes = todayRecords.sumOf(PomodoroRecord::minutes),
            weekMinutes = weekRecords.sumOf(PomodoroRecord::minutes),
            completedTaskCount = tasks.count { it.status == TaskStatus.DONE },
            totalTaskCount = tasks.size,
            streakDays = streak,
            pomodoroCount = todayRecords.size,
            emotionTrend = emotions.sortedBy(EmotionLog::at),
        )
    }
}
