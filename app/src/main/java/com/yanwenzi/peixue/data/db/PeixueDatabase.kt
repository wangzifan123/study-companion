package com.yanwenzi.peixue.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        PersonaEntity::class,
        PersonaStateEntity::class,
        MessageEntity::class,
        StudyPlanEntity::class,
        TaskItemEntity::class,
        StudySessionEntity::class,
        PomodoroRecordEntity::class,
        ReviewEntity::class,
        MemoryItemEntity::class,
        MemoryFtsEntity::class,
        MemoryEmbeddingEntity::class,
        DiaryEntryEntity::class,
        DreamEntity::class,
        EmotionLogEntity::class,
        ExpressionRunEntity::class,
        ExpressionRuleEntity::class,
        ProactiveEventEntity::class,
    ],
    version = PeixueDatabase.VERSION,
    exportSchema = true,
)
abstract class PeixueDatabase : RoomDatabase() {
    abstract fun personaDao(): PersonaDao
    abstract fun messageDao(): MessageDao
    abstract fun planDao(): PlanDao
    abstract fun taskDao(): TaskDao
    abstract fun sessionDao(): SessionDao
    abstract fun pomodoroDao(): PomodoroDao
    abstract fun reviewDao(): ReviewDao
    abstract fun memoryDao(): MemoryDao
    abstract fun memoryFtsDao(): MemoryFtsDao
    abstract fun memoryEmbeddingDao(): MemoryEmbeddingDao
    abstract fun diaryDao(): DiaryDao
    abstract fun expressionDao(): ExpressionDao
    abstract fun proactiveDao(): ProactiveDao

    companion object {
        const val VERSION = 1
        const val NAME = "peixue.db"

        /**
         * 迁移策略：schema 版本从 1 起；后续任何表结构变更都必须新增 Migration 并加入
         * [MIGRATIONS]，禁止使用 fallbackToDestructiveMigration 以免丢用户记忆。
         */
        val MIGRATIONS: Array<Migration> = emptyArray()

        fun build(context: Context, name: String = NAME): PeixueDatabase = Room.databaseBuilder(
            context.applicationContext,
            PeixueDatabase::class.java,
            name,
        ).addMigrations(*MIGRATIONS).build()

        /** In-memory instance for DAO tests / previews. */
        fun buildInMemory(context: Context): PeixueDatabase = Room.inMemoryDatabaseBuilder(
            context.applicationContext,
            PeixueDatabase::class.java,
        ).allowMainThreadQueries().build()
    }
}
