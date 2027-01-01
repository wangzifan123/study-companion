package com.yanwenzi.peixue.data.backup

import androidx.room.withTransaction
import com.yanwenzi.peixue.data.datastore.SettingsCodec
import com.yanwenzi.peixue.data.datastore.SettingsStore
import com.yanwenzi.peixue.data.db.PeixueDatabase
import com.yanwenzi.peixue.data.repo.RoomMemoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

/**
 * B11 backup/restore: collects all user data into a [BackupSnapshot], writes/reads zip files and
 * restores atomically after validation. API key is never exported; the current key is kept on import.
 */
class BackupManager(
    private val db: PeixueDatabase,
    private val settingsStore: SettingsStore,
    private val memoryRepository: RoomMemoryRepository,
    private val clock: () -> Instant = { Instant.now() },
    private val onAfterRestore: suspend () -> Unit = {},
) {
    suspend fun createSnapshot(): BackupSnapshot = withContext(Dispatchers.IO) {
        val settings = settingsStore.read()
        BackupSnapshot(
            exportedAt = clock().toEpochMilli(),
            settingsJson = SettingsCodec.encode(settings),
            personas = db.personaDao().getAll(),
            personaStates = db.personaDao().getStates(),
            messages = db.messageDao().getAll(),
            studyPlans = db.planDao().getAll(),
            tasks = db.taskDao().getAll(),
            pomodoroRecords = db.pomodoroDao().getAll(),
            sessions = db.sessionDao().getAll(),
            reviews = db.reviewDao().getAll(),
            memories = db.memoryDao().getAll(),
            diaryEntries = db.diaryDao().getAllEntries(),
            dreams = db.diaryDao().getAllDreams(),
            emotionLogs = db.diaryDao().getAllEmotions(),
            expressionRuns = db.expressionDao().getAllRuns(),
            expressionRules = db.expressionDao().getAllRules(),
            proactiveEvents = db.proactiveDao().getAll(),
        )
    }

    suspend fun exportTo(file: File): File = withContext(Dispatchers.IO) {
        val snapshot = createSnapshot()
        file.parentFile?.mkdirs()
        file.outputStream().buffered().use { out -> BackupCodec.writeZip(snapshot, out) }
        file
    }

    suspend fun importFrom(file: File): BackupSnapshot = withContext(Dispatchers.IO) {
        val bytes = file.readBytes()
        if (bytes.size > BackupCodec.MAX_BYTES) throw BackupFormatException("备份文件过大")
        val snapshot = BackupCodec.readAuto(bytes)
        restoreInternal(snapshot)
        snapshot
    }

    suspend fun importBytes(bytes: ByteArray): BackupSnapshot = withContext(Dispatchers.IO) {
        if (bytes.size > BackupCodec.MAX_BYTES) throw BackupFormatException("备份文件过大")
        val snapshot = BackupCodec.readAuto(bytes)
        restoreInternal(snapshot)
        snapshot
    }

    private suspend fun restoreInternal(snapshot: BackupSnapshot) {
        BackupCodec.validate(snapshot)
        val currentApiKey = settingsStore.read().api.apiKey
        val restoredSettings = SettingsCodec.decode(snapshot.settingsJson, currentApiKey)

        db.clearAllTables()
        db.withTransaction {
            db.personaDao().upsertAll(snapshot.personas)
            db.personaDao().upsertStates(snapshot.personaStates)
            db.messageDao().upsertAll(snapshot.messages)
            db.planDao().upsertAll(snapshot.studyPlans)
            db.taskDao().upsertAll(snapshot.tasks)
            db.pomodoroDao().upsertAll(snapshot.pomodoroRecords)
            db.sessionDao().upsertAll(snapshot.sessions)
            db.reviewDao().upsertAll(snapshot.reviews)
            db.memoryDao().upsertAll(snapshot.memories)
            db.diaryDao().upsertEntries(snapshot.diaryEntries)
            db.diaryDao().insertDreams(snapshot.dreams)
            db.diaryDao().insertEmotions(snapshot.emotionLogs)
            db.expressionDao().upsertRuns(snapshot.expressionRuns)
            db.expressionDao().upsertRules(snapshot.expressionRules)
            db.proactiveDao().insertAll(snapshot.proactiveEvents)
        }
        memoryRepository.rebuildIndex()
        settingsStore.write(restoredSettings)
        onAfterRestore()
    }
}
