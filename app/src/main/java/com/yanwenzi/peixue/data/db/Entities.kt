package com.yanwenzi.peixue.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "persona")
@Serializable
data class PersonaEntity(
    @PrimaryKey val id: String,
    val name: String,
    val tagline: String,
    val isPreset: Boolean,
    val systemPrompt: String,
    val styleJson: String,
    val avatarUri: String?,
    val relationshipEnabled: Boolean,
    val createdAt: Long,
    /** 联系人列表排序（升序）；旧库由迁移写入 0/1/2/3。 */
    val sortOrder: Int = 3,
)

@Entity(tableName = "persona_state")
@Serializable
data class PersonaStateEntity(
    @PrimaryKey val personaId: String,
    val familiarity: Double,
    val trust: Double,
    val resonance: Double,
    val milestone: String,
    val dailyFamiliarityGain: Double,
    val dailyTrustGain: Double,
    val dailyResonanceGain: Double,
    /** Local epoch day used to reset the per-day relationship caps. */
    val dailyResetEpochDay: Long,
    val valence: Int,
    val negativeMode: String?,
    val joy: Float,
    val warmth: Float,
    val sadness: Float,
    val anxiety: Float,
    val irritation: Float,
    val emotionUpdatedAt: Long?,
    val expectationText: String?,
    val expectationCreatedAt: Long?,
    val expectationExpiresAt: Long?,
    val lastActiveAt: Long?,
)

@Entity(tableName = "message", indices = [Index("createdAt"), Index("kind")])
@Serializable
data class MessageEntity(
    @PrimaryKey val id: String,
    val personaId: String,
    val role: String,
    val content: String,
    val createdAt: Long,
    val kind: String,
    val attachmentsJson: String,
    val injectedMemoryIdsJson: String,
    val injectedExpressionRuleIdsJson: String,
    val deliveryStatus: String,
    val errorMessage: String?,
)

@Entity(tableName = "study_plan", indices = [Index("date")])
@Serializable
data class StudyPlanEntity(
    @PrimaryKey val id: String,
    val date: Long,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long,
    val source: String,
    val historicalCompletionRate: Float?,
    val status: String,
)

@Entity(tableName = "task_item", indices = [Index("planId")])
@Serializable
data class TaskItemEntity(
    @PrimaryKey val id: String,
    val planId: String,
    val title: String,
    val status: String,
    @ColumnInfo(name = "itemOrder") val order: Int,
    val estimatedMinutes: Int?,
    val note: String,
    val source: String,
    val selectedForRound: Boolean,
    val createdAt: Long,
    val completedAt: Long?,
)

@Entity(tableName = "study_session", indices = [Index("startAt")])
@Serializable
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val startAt: Long,
    val endAt: Long?,
    val source: String,
    val note: String,
    val taskId: String?,
    val remainingSeconds: Int?,
)

@Entity(
    tableName = "pomodoro_record",
    indices = [Index(value = ["externalId"], unique = true), Index("startDate")],
)
@Serializable
data class PomodoroRecordEntity(
    @PrimaryKey val id: String,
    val externalId: String,
    val name: String,
    val minutes: Int,
    val completionPct: Int,
    val startDate: Long,
    val createDate: Long,
    val source: String,
)

@Entity(tableName = "review", indices = [Index("sessionId"), Index("createdAt")])
@Serializable
data class ReviewEntity(
    @PrimaryKey val id: String,
    val sessionId: String?,
    val kind: String,
    val text: String,
    val answersJson: String,
    val createdAt: Long,
)

@Entity(tableName = "memory_item", indices = [Index("status"), Index("level")])
@Serializable
data class MemoryItemEntity(
    @PrimaryKey val id: String,
    val content: String,
    val keywordsJson: String,
    val level: String,
    val importance: Float,
    val confidence: Float,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long?,
    val sourceMessageIdsJson: String,
    val evidenceHandlesJson: String,
)

/**
 * Standalone FTS4 index over tokenized memory text. Tokens are produced by
 * [com.yanwenzi.peixue.domain.memory.TextTokenizer] (CJK bigrams + lower-case words) and stored
 * space-separated so unicode61 can index Chinese content as well.
 */
@Fts4
@Entity(tableName = "memory_fts")
@Serializable
data class MemoryFtsEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "rowid") val rowId: Long = 0,
    val memoryId: String,
    val tokens: String,
)

@Entity(tableName = "memory_embedding")
@Serializable
data class MemoryEmbeddingEntity(
    @PrimaryKey val memoryId: String,
    val model: String,
    val vectorJson: String,
    val updatedAt: Long,
)

@Entity(tableName = "diary_entry", indices = [Index("personaId"), Index("date")])
@Serializable
data class DiaryEntryEntity(
    @PrimaryKey val id: String,
    val personaId: String,
    val date: Long,
    val text: String,
    val edited: Boolean,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "dream", indices = [Index("personaId"), Index("date")])
@Serializable
data class DreamEntity(
    @PrimaryKey val id: String,
    val personaId: String,
    val date: Long,
    val text: String,
    val createdAt: Long,
)

@Entity(tableName = "emotion_log", indices = [Index("at")])
@Serializable
data class EmotionLogEntity(
    @PrimaryKey val id: String,
    val at: Long,
    val valence: Float,
    val labelsJson: String,
    val note: String,
    val source: String,
)

@Entity(tableName = "expression_run", indices = [Index("ownerKey")])
@Serializable
data class ExpressionRunEntity(
    @PrimaryKey val id: String,
    val ownerKey: String,
    val scopeKey: String,
    val sampleMessageIdsJson: String,
    val state: String,
    val createdAt: Long,
    val decidedAt: Long?,
    val errorMessage: String?,
)

@Entity(
    tableName = "expression_rule",
    indices = [Index("personaId"), Index("state"), Index("runId")],
)
@Serializable
data class ExpressionRuleEntity(
    @PrimaryKey val id: String,
    val runId: String,
    val personaId: String,
    val dimension: String,
    val observation: String,
    val proposal: String,
    val kind: String,
    val situation: String,
    val pattern: String,
    val avoid: String,
    val applicabilityJson: String,
    val confidence: Float,
    val evidenceHandlesJson: String,
    val state: String,
    val ordinal: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val lastInjectedAt: Long?,
    val injectionCount: Int,
)

/** Audit log for proactive messages and deterministic silence decisions. */
@Entity(tableName = "proactive_event", indices = [Index("personaId"), Index("at")])
@Serializable
data class ProactiveEventEntity(
    @PrimaryKey val id: String,
    val personaId: String,
    val trigger: String,
    val at: Long,
    val delivered: Boolean,
    val reason: String?,
    val messageId: String?,
    val replied: Boolean,
    /** Local epoch day of the event, used for per-day budget accounting. */
    val epochDay: Long,
)
