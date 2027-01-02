package com.yanwenzi.peixue.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonaDao {
    @Query("SELECT * FROM persona ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<PersonaEntity>>

    @Query("SELECT * FROM persona ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAll(): List<PersonaEntity>

    @Query("SELECT * FROM persona WHERE id = :personaId")
    fun observeById(personaId: String): Flow<PersonaEntity?>

    @Query("SELECT * FROM persona WHERE id = :personaId")
    suspend fun getById(personaId: String): PersonaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(persona: PersonaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(personas: List<PersonaEntity>)

    @Query("DELETE FROM persona WHERE id = :personaId")
    suspend fun deleteById(personaId: String)

    @Query("UPDATE persona SET sortOrder = :sortOrder WHERE id = :personaId")
    suspend fun updateSortOrder(personaId: String, sortOrder: Int)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM persona")
    suspend fun maxSortOrder(): Int

    @Query("SELECT * FROM persona_state")
    fun observeStates(): Flow<List<PersonaStateEntity>>

    @Query("SELECT * FROM persona_state")
    suspend fun getStates(): List<PersonaStateEntity>

    @Query("SELECT * FROM persona_state WHERE personaId = :personaId")
    fun observeState(personaId: String): Flow<PersonaStateEntity?>

    @Query("SELECT * FROM persona_state WHERE personaId = :personaId")
    suspend fun getState(personaId: String): PersonaStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: PersonaStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStates(states: List<PersonaStateEntity>)

    @Query("DELETE FROM persona_state WHERE personaId = :personaId")
    suspend fun deleteState(personaId: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM message ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM message WHERE id = :messageId")
    fun observeById(messageId: String): Flow<MessageEntity?>

    @Query("SELECT * FROM message WHERE id = :messageId")
    suspend fun getById(messageId: String): MessageEntity?

    @Query("SELECT * FROM message WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MessageEntity>

    @Query("SELECT * FROM message ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<MessageEntity>

    @Query("SELECT * FROM message ORDER BY createdAt ASC, id ASC")
    suspend fun getAll(): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM message")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<MessageEntity>)

    @Query("DELETE FROM message WHERE id = :messageId")
    suspend fun deleteById(messageId: String)

    @Query("DELETE FROM message")
    suspend fun clear()
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM study_plan WHERE (:date IS NULL OR date = :date) ORDER BY date DESC, createdAt DESC")
    fun observeAll(date: Long?): Flow<List<StudyPlanEntity>>

    @Query("SELECT * FROM study_plan WHERE id = :planId")
    fun observeById(planId: String): Flow<StudyPlanEntity?>

    @Query("SELECT * FROM study_plan WHERE date = :date ORDER BY createdAt DESC LIMIT 1")
    suspend fun getForDate(date: Long): StudyPlanEntity?

    @Query("SELECT * FROM study_plan WHERE id = :planId")
    suspend fun getById(planId: String): StudyPlanEntity?

    @Query("SELECT * FROM study_plan ORDER BY date DESC, createdAt DESC")
    suspend fun getAll(): List<StudyPlanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(plan: StudyPlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(plans: List<StudyPlanEntity>)

    @Query("DELETE FROM study_plan WHERE id = :planId")
    suspend fun deleteById(planId: String)

    @Query("DELETE FROM task_item WHERE planId = :planId")
    suspend fun deleteTasksOfPlan(planId: String)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM task_item WHERE planId = :planId ORDER BY itemOrder ASC, createdAt ASC")
    fun observeByPlan(planId: String): Flow<List<TaskItemEntity>>

    @Query(
        """
        SELECT task_item.* FROM task_item
        INNER JOIN study_plan ON task_item.planId = study_plan.id
        WHERE study_plan.date = :date
        ORDER BY task_item.itemOrder ASC, task_item.createdAt ASC
        """,
    )
    fun observeByDate(date: Long): Flow<List<TaskItemEntity>>

    @Query("SELECT * FROM task_item WHERE planId = :planId ORDER BY itemOrder ASC, createdAt ASC")
    suspend fun getByPlan(planId: String): List<TaskItemEntity>

    @Query("SELECT * FROM task_item WHERE id = :taskId")
    suspend fun getById(taskId: String): TaskItemEntity?

    @Query("SELECT * FROM task_item ORDER BY createdAt ASC")
    suspend fun getAll(): List<TaskItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<TaskItemEntity>)

    @Query("DELETE FROM task_item WHERE id = :taskId")
    suspend fun deleteById(taskId: String)

    @Query("DELETE FROM task_item WHERE planId = :planId")
    suspend fun deleteByPlan(planId: String)

    @Query("UPDATE task_item SET status = :status, completedAt = :completedAt WHERE id = :taskId")
    suspend fun updateStatus(taskId: String, status: String, completedAt: Long?)

    @Query("UPDATE task_item SET selectedForRound = (id = :taskId) WHERE planId = :planId")
    suspend fun selectForRound(planId: String, taskId: String)
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM study_session WHERE startAt >= :from AND startAt < :to ORDER BY startAt DESC")
    fun observeBetween(from: Long, to: Long): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_session WHERE endAt IS NULL ORDER BY startAt DESC LIMIT 1")
    suspend fun getOpenSession(): StudySessionEntity?

    @Query("SELECT * FROM study_session WHERE id = :id")
    suspend fun getById(id: String): StudySessionEntity?

    @Query("SELECT * FROM study_session ORDER BY startAt DESC")
    suspend fun getAll(): List<StudySessionEntity>

    @Query("SELECT * FROM study_session WHERE startAt >= :from AND startAt < :to ORDER BY startAt DESC LIMIT 1")
    suspend fun getLatestBetween(from: Long, to: Long): StudySessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: StudySessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<StudySessionEntity>)

    @Query("DELETE FROM study_session")
    suspend fun clear()
}

@Dao
interface PomodoroDao {
    @Query("SELECT * FROM pomodoro_record WHERE startDate >= :from AND startDate < :to ORDER BY startDate DESC")
    fun observeBetween(from: Long, to: Long): Flow<List<PomodoroRecordEntity>>

    @Query("SELECT * FROM pomodoro_record ORDER BY startDate DESC")
    fun observeAll(): Flow<List<PomodoroRecordEntity>>

    @Query("SELECT * FROM pomodoro_record ORDER BY startDate ASC")
    suspend fun getAll(): List<PomodoroRecordEntity>

    @Query("SELECT startDate FROM pomodoro_record")
    suspend fun getAllStartTimes(): List<Long>

    @Query("SELECT startDate FROM pomodoro_record")
    fun observeAllStartTimes(): Flow<List<Long>>

    @Query("SELECT * FROM pomodoro_record WHERE externalId = :externalId")
    suspend fun getByExternalId(externalId: String): PomodoroRecordEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(record: PomodoroRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(records: List<PomodoroRecordEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<PomodoroRecordEntity>)

    @Query("SELECT COUNT(*) FROM pomodoro_record")
    suspend fun count(): Int
}

@Dao
interface ReviewDao {
    @Query("SELECT * FROM review WHERE (:sessionId IS NULL OR sessionId = :sessionId) ORDER BY createdAt DESC")
    fun observeAll(sessionId: String?): Flow<List<ReviewEntity>>

    @Query(
        """
        SELECT * FROM review
        WHERE kind = :kind AND createdAt >= :dayStart AND createdAt < :dayEnd
        ORDER BY createdAt DESC LIMIT 1
        """,
    )
    fun observeDailyKind(kind: String, dayStart: Long, dayEnd: Long): Flow<ReviewEntity?>

    @Query(
        """
        SELECT * FROM review
        WHERE kind = :kind AND createdAt >= :dayStart AND createdAt < :dayEnd
        ORDER BY createdAt DESC LIMIT 1
        """,
    )
    suspend fun getDailyKind(kind: String, dayStart: Long, dayEnd: Long): ReviewEntity?

    @Query("SELECT * FROM review ORDER BY createdAt DESC")
    suspend fun getAll(): List<ReviewEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(review: ReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(reviews: List<ReviewEntity>)

    @Query("DELETE FROM review WHERE id = :reviewId")
    suspend fun deleteById(reviewId: String)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_item ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memory_item ORDER BY updatedAt DESC")
    suspend fun getAll(): List<MemoryItemEntity>

    @Query("SELECT * FROM memory_item WHERE status = :status ORDER BY importance DESC, updatedAt DESC")
    suspend fun getByStatus(status: String): List<MemoryItemEntity>

    @Query("SELECT * FROM memory_item WHERE id = :memoryId")
    suspend fun getById(memoryId: String): MemoryItemEntity?

    @Query("SELECT * FROM memory_item WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MemoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memory: MemoryItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(memories: List<MemoryItemEntity>)

    @Query("DELETE FROM memory_item WHERE id = :memoryId")
    suspend fun deleteById(memoryId: String)

    @Query("UPDATE memory_item SET lastAccessedAt = :now WHERE id IN (:ids)")
    suspend fun markAccessed(ids: List<String>, now: Long)
}

@Dao
interface MemoryFtsDao {
    @Insert
    suspend fun insert(entry: MemoryFtsEntity)

    @Insert
    suspend fun insertAll(entries: List<MemoryFtsEntity>)

    @Query("DELETE FROM memory_fts WHERE memoryId = :memoryId")
    suspend fun deleteByMemoryId(memoryId: String)

    @Query("SELECT rowid, memoryId, tokens FROM memory_fts WHERE memory_fts MATCH :matchQuery LIMIT :limit")
    suspend fun search(matchQuery: String, limit: Int): List<MemoryFtsEntity>

    @Query("SELECT COUNT(*) FROM memory_fts")
    suspend fun count(): Int

    @Query("DELETE FROM memory_fts")
    suspend fun clear()
}

@Dao
interface MemoryEmbeddingDao {
    @Query("SELECT * FROM memory_embedding WHERE memoryId = :memoryId")
    suspend fun getById(memoryId: String): MemoryEmbeddingEntity?

    @Query("SELECT * FROM memory_embedding")
    suspend fun getAll(): List<MemoryEmbeddingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(embeddings: List<MemoryEmbeddingEntity>)

    @Query("DELETE FROM memory_embedding WHERE memoryId = :memoryId")
    suspend fun deleteByMemoryId(memoryId: String)
}

@Dao
interface DiaryDao {
    @Query("SELECT * FROM diary_entry WHERE personaId = :personaId ORDER BY date DESC, createdAt DESC")
    fun observeEntries(personaId: String): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM diary_entry WHERE personaId = :personaId AND date = :date LIMIT 1")
    suspend fun getEntryForDay(personaId: String, date: Long): DiaryEntryEntity?

    @Query("SELECT * FROM diary_entry ORDER BY date DESC, createdAt DESC")
    suspend fun getAllEntries(): List<DiaryEntryEntity>

    @Query("SELECT * FROM dream WHERE personaId = :personaId ORDER BY date DESC, createdAt DESC")
    fun observeDreams(personaId: String): Flow<List<DreamEntity>>

    @Query("SELECT * FROM dream WHERE personaId = :personaId AND date = :date LIMIT 1")
    suspend fun getDreamForDay(personaId: String, date: Long): DreamEntity?

    @Query("SELECT * FROM dream ORDER BY date DESC, createdAt DESC")
    suspend fun getAllDreams(): List<DreamEntity>

    @Query("SELECT * FROM emotion_log WHERE at >= :from AND at < :to ORDER BY at ASC")
    fun observeEmotions(from: Long, to: Long): Flow<List<EmotionLogEntity>>

    @Query("SELECT * FROM emotion_log ORDER BY at ASC")
    suspend fun getAllEmotions(): List<EmotionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: DiaryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntries(entries: List<DiaryEntryEntity>)

    @Query("DELETE FROM diary_entry WHERE id = :entryId")
    suspend fun deleteEntryById(entryId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDream(dream: DreamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDreams(dreams: List<DreamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmotion(log: EmotionLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmotions(logs: List<EmotionLogEntity>)
}

@Dao
interface ExpressionDao {
    @Query("SELECT * FROM expression_run WHERE ownerKey = :personaId ORDER BY createdAt DESC")
    fun observeRuns(personaId: String): Flow<List<ExpressionRunEntity>>

    @Query("SELECT * FROM expression_run WHERE id = :runId")
    suspend fun getRun(runId: String): ExpressionRunEntity?

    @Query("SELECT * FROM expression_run ORDER BY createdAt DESC")
    suspend fun getAllRuns(): List<ExpressionRunEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRun(run: ExpressionRunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRuns(runs: List<ExpressionRunEntity>)

    @Query("SELECT * FROM expression_rule WHERE personaId = :personaId ORDER BY ordinal ASC, createdAt ASC")
    fun observeRules(personaId: String): Flow<List<ExpressionRuleEntity>>

    @Query("SELECT * FROM expression_rule WHERE personaId = :personaId ORDER BY ordinal ASC, createdAt ASC")
    suspend fun getRules(personaId: String): List<ExpressionRuleEntity>

    @Query("SELECT * FROM expression_rule WHERE id = :ruleId")
    suspend fun getRule(ruleId: String): ExpressionRuleEntity?

    @Query("SELECT * FROM expression_rule ORDER BY createdAt ASC")
    suspend fun getAllRules(): List<ExpressionRuleEntity>

    @Query("SELECT * FROM expression_rule WHERE personaId = :personaId AND state = :state ORDER BY updatedAt ASC")
    suspend fun getRulesByState(personaId: String, state: String): List<ExpressionRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: ExpressionRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRules(rules: List<ExpressionRuleEntity>)

    @Query("UPDATE expression_rule SET lastInjectedAt = :now, injectionCount = injectionCount + 1 WHERE id IN (:ruleIds)")
    suspend fun markInjected(ruleIds: List<String>, now: Long)
}

@Dao
interface ProactiveDao {
    @Query("SELECT * FROM proactive_event WHERE personaId = :personaId AND at >= :since ORDER BY at ASC")
    suspend fun getEventsSince(personaId: String, since: Long): List<ProactiveEventEntity>

    @Query("SELECT * FROM proactive_event WHERE personaId = :personaId ORDER BY at DESC LIMIT 1")
    suspend fun getLatest(personaId: String): ProactiveEventEntity?

    @Query("SELECT * FROM proactive_event WHERE personaId = :personaId AND delivered = 1 ORDER BY at DESC LIMIT 1")
    suspend fun getLatestDelivered(personaId: String): ProactiveEventEntity?

    @Query("SELECT * FROM proactive_event WHERE personaId = :personaId AND delivered = 1 AND replied = 0 ORDER BY at DESC")
    suspend fun getUnreplied(personaId: String): List<ProactiveEventEntity>

    @Query("SELECT * FROM proactive_event ORDER BY at ASC")
    suspend fun getAll(): List<ProactiveEventEntity>

    @Query("UPDATE proactive_event SET replied = 1 WHERE personaId = :personaId AND delivered = 1 AND replied = 0")
    suspend fun markAllReplied(personaId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: ProactiveEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<ProactiveEventEntity>)
}
