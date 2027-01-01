package com.yanwenzi.peixue.data.backup

import com.yanwenzi.peixue.data.db.AppJson
import com.yanwenzi.peixue.data.db.DiaryEntryEntity
import com.yanwenzi.peixue.data.db.DreamEntity
import com.yanwenzi.peixue.data.db.EmotionLogEntity
import com.yanwenzi.peixue.data.db.ExpressionRuleEntity
import com.yanwenzi.peixue.data.db.ExpressionRunEntity
import com.yanwenzi.peixue.data.db.MemoryItemEntity
import com.yanwenzi.peixue.data.db.MessageEntity
import com.yanwenzi.peixue.data.db.PersonaEntity
import com.yanwenzi.peixue.data.db.PersonaStateEntity
import com.yanwenzi.peixue.data.db.PomodoroRecordEntity
import com.yanwenzi.peixue.data.db.ProactiveEventEntity
import com.yanwenzi.peixue.data.db.ReviewEntity
import com.yanwenzi.peixue.data.db.StudyPlanEntity
import com.yanwenzi.peixue.data.db.StudySessionEntity
import com.yanwenzi.peixue.data.db.TaskItemEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupFormatException(message: String) : IllegalArgumentException(message)

@Serializable
data class BackupSnapshot(
    val schema: String = BackupCodec.SCHEMA,
    val version: Int = BackupCodec.VERSION,
    val exportedAt: Long = 0L,
    /** AppSettings JSON without the API key (the key is never exported). */
    val settingsJson: String = "{}",
    val personas: List<PersonaEntity> = emptyList(),
    val personaStates: List<PersonaStateEntity> = emptyList(),
    val messages: List<MessageEntity> = emptyList(),
    val studyPlans: List<StudyPlanEntity> = emptyList(),
    val tasks: List<TaskItemEntity> = emptyList(),
    val pomodoroRecords: List<PomodoroRecordEntity> = emptyList(),
    val sessions: List<StudySessionEntity> = emptyList(),
    val reviews: List<ReviewEntity> = emptyList(),
    val memories: List<MemoryItemEntity> = emptyList(),
    val diaryEntries: List<DiaryEntryEntity> = emptyList(),
    val dreams: List<DreamEntity> = emptyList(),
    val emotionLogs: List<EmotionLogEntity> = emptyList(),
    val expressionRuns: List<ExpressionRunEntity> = emptyList(),
    val expressionRules: List<ExpressionRuleEntity> = emptyList(),
    val proactiveEvents: List<ProactiveEventEntity> = emptyList(),
) {
    data class Summary(
        val personas: Int,
        val messages: Int,
        val memories: Int,
        val diaryEntries: Int,
        val pomodoroRecords: Int,
    )

    fun summary(): Summary = Summary(
        personas = personas.size,
        messages = messages.size,
        memories = memories.size,
        diaryEntries = diaryEntries.size,
        pomodoroRecords = pomodoroRecords.size,
    )
}

/**
 * B11 backup codec: JSON inside a zip (or plain JSON). Pure JVM, unit tested.
 * Export includes settings (without API key), personas, memories, diary, stats source data,
 * chat/reviews/expression rules; import validates schema & referential integrity first.
 */
object BackupCodec {
    const val SCHEMA = "peixue-backup"
    const val VERSION = 1
    const val DATA_ENTRY = "data.json"
    const val MANIFEST_ENTRY = "manifest.json"
    const val MAX_BYTES = 64 * 1024 * 1024

    @Serializable
    private data class Manifest(val schema: String, val version: Int, val exportedAt: Long = 0L)

    fun encode(snapshot: BackupSnapshot): String = AppJson.encodeToString(snapshot)

    fun decode(raw: String): BackupSnapshot {
        val snapshot = runCatching { AppJson.decodeFromString<BackupSnapshot>(raw) }
            .getOrElse { throw BackupFormatException("备份文件不是有效的 JSON：${it.message}") }
        validate(snapshot)
        return snapshot
    }

    fun validate(snapshot: BackupSnapshot) {
        if (snapshot.schema != SCHEMA) throw BackupFormatException("不是本应用的备份文件（schema=${snapshot.schema}）")
        if (snapshot.version !in 1..VERSION) throw BackupFormatException("不支持的备份版本：${snapshot.version}")
        if (snapshot.personas.isEmpty()) throw BackupFormatException("备份缺少人格数据")
        if (snapshot.personas.any { it.id.isBlank() || it.name.isBlank() || it.systemPrompt.isBlank() }) {
            throw BackupFormatException("人格数据不完整")
        }
        if (snapshot.personas.map { it.id }.distinct().size != snapshot.personas.size) {
            throw BackupFormatException("备份中存在重复人格")
        }
        if (snapshot.memories.any { it.id.isBlank() || it.content.isBlank() }) {
            throw BackupFormatException("记忆数据损坏")
        }
        val planIds = snapshot.studyPlans.map { it.id }.toSet()
        if (snapshot.tasks.any { it.id.isBlank() || it.planId !in planIds }) {
            throw BackupFormatException("待办与计划引用不一致")
        }
        val runIds = snapshot.expressionRuns.map { it.id }.toSet()
        if (snapshot.expressionRules.any { it.id.isBlank() || it.runId !in runIds }) {
            throw BackupFormatException("表达规则与学习批次引用不一致")
        }
        if (snapshot.pomodoroRecords.any { it.externalId.isBlank() || it.minutes < 0 }) {
            throw BackupFormatException("番茄记录损坏")
        }
    }

    fun writeZip(snapshot: BackupSnapshot, out: OutputStream) {
        validate(snapshot)
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(AppJson.encodeToString(Manifest(snapshot.schema, snapshot.version, snapshot.exportedAt)).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(DATA_ENTRY))
            zip.write(encode(snapshot).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    fun readZip(input: InputStream): BackupSnapshot {
        var data: String? = null
        var manifest: Manifest? = null
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val read = zip.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BYTES) throw BackupFormatException("备份文件过大")
                    buffer.write(chunk, 0, read)
                }
                val text = String(buffer.toByteArray(), Charsets.UTF_8)
                when (entry.name) {
                    DATA_ENTRY -> data = text
                    MANIFEST_ENTRY -> manifest = runCatching { AppJson.decodeFromString<Manifest>(text) }.getOrNull()
                }
            }
        }
        if (manifest != null) {
            if (manifest.schema != SCHEMA) throw BackupFormatException("不是本应用的备份文件")
            if (manifest.version !in 1..VERSION) throw BackupFormatException("不支持的备份版本：${manifest.version}")
        }
        val raw = data ?: throw BackupFormatException("备份压缩包里没有数据文件")
        return decode(raw)
    }

    /** Accepts both zip backups and plain JSON backups, sniffing by the leading bytes. */
    fun readAuto(bytes: ByteArray): BackupSnapshot {
        val zipped = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        return if (zipped) {
            readZip(ByteArrayInputStream(bytes))
        } else {
            decode(String(bytes, Charsets.UTF_8))
        }
    }

    fun exportBytes(snapshot: BackupSnapshot): ByteArray {
        val out = ByteArrayOutputStream()
        writeZip(snapshot, out)
        return out.toByteArray()
    }
}
