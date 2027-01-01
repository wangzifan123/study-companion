package com.yanwenzi.peixue.data.repo

import androidx.room.withTransaction
import com.yanwenzi.peixue.data.db.DiaryDao
import com.yanwenzi.peixue.data.db.PeixueDatabase
import com.yanwenzi.peixue.data.db.PomodoroDao
import com.yanwenzi.peixue.data.db.ReviewDao
import com.yanwenzi.peixue.data.db.SessionDao
import com.yanwenzi.peixue.data.db.TaskDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.Dream
import com.yanwenzi.peixue.domain.model.EmotionLog
import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.domain.model.Review
import com.yanwenzi.peixue.domain.model.ReviewKind
import com.yanwenzi.peixue.domain.model.StudySession
import com.yanwenzi.peixue.domain.model.StudyStats
import com.yanwenzi.peixue.domain.model.SyncResult
import com.yanwenzi.peixue.domain.repository.DiaryRepository
import com.yanwenzi.peixue.domain.repository.PomodoroRepository
import com.yanwenzi.peixue.domain.repository.ReviewRepository
import com.yanwenzi.peixue.domain.repository.StatsRepository
import com.yanwenzi.peixue.domain.stats.StudyStatsCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class RoomPomodoroRepository(
    private val db: PeixueDatabase,
    private val sessionDao: SessionDao,
    private val pomodoroDao: PomodoroDao,
    private val clock: () -> Instant = { Instant.now() },
    /** Returns mapped TomatoToDo records, or null when root/database access is unavailable. */
    private val tomatoSyncSource: (suspend () -> List<PomodoroRecord>?)? = null,
) : PomodoroRepository {
    override fun observeRecords(from: Instant, to: Instant): Flow<List<PomodoroRecord>> =
        pomodoroDao.observeBetween(from.toEpochMilli(), to.toEpochMilli())
            .map { list -> list.map { it.toDomain() } }

    override fun observeSessions(from: Instant, to: Instant): Flow<List<StudySession>> =
        sessionDao.observeBetween(from.toEpochMilli(), to.toEpochMilli())
            .map { list -> list.map { it.toDomain() } }

    override suspend fun syncFromTomatoToDo(): SyncResult {
        val syncedAt = clock().toEpochMilli()
        val existing = pomodoroDao.count()
        val records = runCatching { tomatoSyncSource?.invoke() }.getOrNull()
            ?: return SyncResult(importedCount = 0, skippedCount = existing, syncedAt = syncedAt)
        var imported = 0
        var skipped = 0
        db.withTransaction {
            for (record in records) {
                val rowId = pomodoroDao.insertIgnore(record.toEntity())
                if (rowId == -1L) skipped++ else imported++
            }
        }
        return SyncResult(importedCount = imported, skippedCount = skipped, syncedAt = syncedAt)
    }

    override suspend fun upsertSession(session: StudySession) {
        sessionDao.upsert(session.toEntity())
    }
}

class RoomReviewRepository(
    private val reviewDao: ReviewDao,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ReviewRepository {
    override fun observeReviews(sessionId: String?): Flow<List<Review>> =
        reviewDao.observeAll(sessionId).map { list -> list.map { it.toDomain() } }

    override fun observeDailyReview(date: LocalDate): Flow<Review?> {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return reviewDao.observeDailyKind(ReviewKind.DAILY_SUMMARY.name, start, end).map { it?.toDomain() }
    }

    suspend fun getDailyReview(date: LocalDate): Review? {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return reviewDao.getDailyKind(ReviewKind.DAILY_SUMMARY.name, start, end)?.toDomain()
    }

    override suspend fun upsertReview(review: Review) {
        reviewDao.upsert(review.toEntity())
    }

    override suspend fun deleteReview(reviewId: String) {
        reviewDao.deleteById(reviewId)
    }
}

class RoomDiaryRepository(private val diaryDao: DiaryDao) : DiaryRepository {
    override fun observeDiaryEntries(personaId: String): Flow<List<DiaryEntry>> =
        diaryDao.observeEntries(personaId).map { list -> list.map { it.toDomain() } }

    override fun observeDreams(personaId: String): Flow<List<Dream>> =
        diaryDao.observeDreams(personaId).map { list -> list.map { it.toDomain() } }

    override fun observeEmotionLogs(from: Instant, to: Instant): Flow<List<EmotionLog>> =
        diaryDao.observeEmotions(from.toEpochMilli(), to.toEpochMilli()).map { list -> list.map { it.toDomain() } }

    override suspend fun upsertDiaryEntry(entry: DiaryEntry) {
        diaryDao.upsertEntry(entry.toEntity())
    }

    override suspend fun deleteDiaryEntry(entryId: String) {
        diaryDao.deleteEntryById(entryId)
    }

    override suspend fun addDream(dream: Dream) {
        diaryDao.insertDream(dream.toEntity())
    }

    override suspend fun addEmotionLog(log: EmotionLog) {
        diaryDao.insertEmotion(log.toEntity())
    }
}

class RoomStatsRepository(
    private val pomodoroDao: PomodoroDao,
    private val taskDao: TaskDao,
    private val diaryDao: DiaryDao,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : StatsRepository {
    override fun observeStats(date: LocalDate): Flow<StudyStats> {
        val dayStart = date.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return combine(
            taskDao.observeByDate(date.toEpochDay()),
            pomodoroDao.observeBetween(dayStart, dayEnd),
            diaryDao.observeEmotions(dayStart, dayEnd),
            pomodoroDao.observeAllStartTimes(),
        ) { tasks, records, emotions, allStartTimes ->
            val studyDays = allStartTimes.mapTo(HashSet()) { millis ->
                Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
            }
            StudyStatsCalculator.buildStats(
                date = date,
                records = records.map { it.toDomain() },
                tasks = tasks.map { it.toDomain() },
                emotions = emotions.map { it.toDomain() },
                allStudyDays = studyDays,
                zone = zone,
            )
        }
    }
}
