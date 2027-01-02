package com.yanwenzi.peixue.data.tomatodo

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.topjohnwu.superuser.Shell
import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.domain.model.PomodoroSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt

data class ShellOutcome(val code: Int, val out: List<String> = emptyList(), val err: List<String> = emptyList()) {
    val success: Boolean get() = code == 0
}

/** Thin shell abstraction so the TomatoToDo reader can be tested without root. */
interface RootShell {
    fun isAvailable(): Boolean
    fun exec(command: String): ShellOutcome
}

/**
 * libsu shell with FLAG_MOUNT_MASTER (required on Android 11+ to see /data/data of other apps
 * from the mount namespace). Read-only usage only.
 *
 * 共享单例：root 探测（[com.yanwenzi.peixue.ui.system.PermissionInspector]）与番茄 ToDo 读取
 * 走同一套带 FLAG_MOUNT_MASTER 的 Shell；每次执行都新建实例，避免 libsu 缓存首次拒绝/结果导致重试无效。
 */
object LibsuMountMasterShell : RootShell {
    private fun newShell(): Shell = Shell.Builder.create().setFlags(Shell.FLAG_MOUNT_MASTER).build()

    override fun isAvailable(): Boolean = runCatching { Shell.isAppGrantedRoot() == true }.getOrDefault(false)

    override fun exec(command: String): ShellOutcome = runCatching {
        val result = newShell().newJob().add(command).exec()
        ShellOutcome(result.code, result.out, result.err)
    }.getOrElse { t ->
        ShellOutcome(-1, emptyList(), listOf(t.message ?: "shell error"))
    }
}

data class TomatoTodaySummary(val date: LocalDate, val countToDo: Int, val countTime: Int)
data class TomatoStatistic(val totalCompleteToDo: Int, val totalTime: Int)
data class TomatoSnapshot(
    val records: List<PomodoroRecord>,
    val todaySummaries: List<TomatoTodaySummary> = emptyList(),
    val statistic: TomatoStatistic? = null,
    val readAt: Instant = Instant.now(),
)

/** Pure row mappers for the TomatoToDo sqlite tables (unit tested on the JVM). */
object TomatoRowMapper {
    fun mapRecordRows(rows: List<Map<String, Any?>>): List<PomodoroRecord> = rows.mapIndexedNotNull { index, row ->
        fun get(vararg keys: String): Any? {
            for (key in keys) {
                row.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let { return it.value }
            }
            return null
        }
        val name = get("name")?.toString()?.trim().orEmpty().ifBlank { "番茄专注" }
        val minutes = toDouble(get("time"))?.roundToInt() ?: 0
        if (minutes <= 0) return@mapIndexedNotNull null
        val completion = (toDouble(get("i2"))?.roundToInt() ?: 100).coerceIn(0, 100)
        val start = parseTimestamp(get("startDate", "start_date"))
            ?: parseTimestamp(get("createDate", "create_date"))
            ?: return@mapIndexedNotNull null
        val create = parseTimestamp(get("createDate", "create_date")) ?: start
        val rawId = get("_id", "id")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val key = rawId ?: sha256("$name|$minutes|$completion|${start.toEpochMilli()}|${create.toEpochMilli()}").take(20)
        val externalId = "record2:$key"
        PomodoroRecord(
            id = UUID.nameUUIDFromBytes(externalId.toByteArray()).toString(),
            externalId = externalId,
            name = name.take(80),
            minutes = minutes,
            completionPct = completion,
            startDate = start,
            createDate = create,
            source = PomodoroSource.TOMATO_TODO,
        )
    }.distinctBy { it.externalId }

    fun mapTodayRows(rows: List<Map<String, Any?>>): List<TomatoTodaySummary> = rows.mapNotNull { row ->
        fun get(vararg keys: String): Any? {
            for (key in keys) {
                row.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let { return it.value }
            }
            return null
        }
        val year = toDouble(get("year"))?.toInt() ?: return@mapNotNull null
        val monthZeroBased = toDouble(get("month"))?.toInt() ?: return@mapNotNull null
        val day = toDouble(get("day"))?.toInt() ?: return@mapNotNull null
        val date = runCatching { LocalDate.of(year, monthZeroBased + 1, day) }.getOrNull() ?: return@mapNotNull null
        TomatoTodaySummary(
            date = date,
            countToDo = (toDouble(get("countToDo", "count_todo"))?.toInt() ?: 0),
            countTime = (toDouble(get("countTime", "count_time"))?.toInt() ?: 0),
        )
    }

    fun mapStatisticRows(rows: List<Map<String, Any?>>): TomatoStatistic? {
        if (rows.isEmpty()) return null
        val row = rows.first()
        fun get(vararg keys: String): Any? {
            for (key in keys) {
                row.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let { return it.value }
            }
            return null
        }
        val directComplete = toDouble(get("TotalCompleteToDo"))
        val directTime = toDouble(get("TotalTime"))
        if (directComplete != null || directTime != null) {
            return TomatoStatistic(directComplete?.toInt() ?: 0, directTime?.toInt() ?: 0)
        }
        // Some afinal builds store StatisticData as key/value rows.
        var complete: Int? = null
        var total: Int? = null
        for (r in rows) {
            val values = r.values.toList()
            if (values.size < 2) continue
            val key = values[0]?.toString().orEmpty()
            val number = toDouble(values[1])?.toInt() ?: continue
            if (key.equals("TotalCompleteToDo", ignoreCase = true)) complete = number
            if (key.equals("TotalTime", ignoreCase = true)) total = number
        }
        return if (complete != null || total != null) TomatoStatistic(complete ?: 0, total ?: 0) else null
    }

    fun parseTimestamp(value: Any?): Instant? = when (value) {
        null -> null
        is Number -> normalizeEpochMillis(value.toLong())
        is String -> {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) null else {
                trimmed.toLongOrNull()?.let { normalizeEpochMillis(it) }
                    ?: runCatching { Instant.parse(trimmed) }.getOrNull()
                    ?: parseDateTime(trimmed)
            }
        }
        else -> null
    }

    internal fun normalizeEpochMillis(raw: Long): Instant? {
        if (raw <= 0L) return null
        // Values below 1e10 are seconds (dates before 2286 in seconds); above are milliseconds.
        val millis = if (raw < 10_000_000_000L) raw * 1000L else raw
        return Instant.ofEpochMilli(millis)
    }

    private val dateTimeFormats = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
    )

    private fun parseDateTime(text: String): Instant? {
        val zone = ZoneId.systemDefault()
        for (format in dateTimeFormats) {
            val parsed = runCatching { LocalDateTime.parse(text.take(23), format) }.getOrNull()
            if (parsed != null) return parsed.atZone(zone).toInstant()
        }
        val date = runCatching { LocalDate.parse(text.take(10)) }.getOrNull() ?: return null
        return date.atStartOfDay(zone).toInstant()
    }

    private fun toDouble(value: Any?): Double? = when (value) {
        null -> null
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
        else -> null
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}

/**
 * B2: reads TomatoToDo's afinal.db through root (read-only): copies afinal.db (+ -wal/-shm) to a
 * private cache directory with FLAG_MOUNT_MASTER, opens it read-only, maps Record2 / TodayDataModel
 * / StatisticData. Never writes back to the source database.
 */
class TomatoToDoReader(
    private val context: Context,
    private val rootShell: RootShell = LibsuMountMasterShell,
    private val clock: () -> Instant = { Instant.now() },
) {
    suspend fun readSnapshot(): TomatoSnapshot = withContext(Dispatchers.IO) {
        if (!rootShell.isAvailable()) throw IllegalStateException("未授予 root 权限，无法读取番茄ToDo")
        val workDir = File(context.cacheDir, "tomato-sync-${UUID.randomUUID()}")
        val targetDb = File(workDir, DB_NAME)
        try {
            if (!workDir.exists() && !workDir.mkdirs()) throw IllegalStateException("无法创建临时目录")
            val sourceDir = "$SOURCE_DATABASES_DIR/$DB_NAME"
            val command = buildString {
                append("mkdir -p '${workDir.absolutePath}' && ")
                append("cp -a '$sourceDir' '${targetDb.absolutePath}'")
                append(" && (cp -a '$sourceDir-wal' '${targetDb.absolutePath}-wal' 2>/dev/null || true)")
                append(" && (cp -a '$sourceDir-shm' '${targetDb.absolutePath}-shm' 2>/dev/null || true)")
                append(" && echo OK")
            }
            val outcome = rootShell.exec(command)
            if (!targetDb.exists() || targetDb.length() == 0L) {
                throw IllegalStateException("读取番茄ToDo数据库失败（code=${outcome.code}）：${outcome.err.joinToString(" ")}")
            }
            parseDatabase(targetDb)
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Reads the copied sqlite file; exposed internal for tests using a fixture database. */
    internal fun parseDatabase(dbFile: File): TomatoSnapshot {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            val recordTable = tables.firstOrNull { it.endsWith("_model_data_Record2") } ?: tables.firstOrNull { it.contains("Record2") }
            val todayTable = tables.firstOrNull { it.contains("TodayDataModel") }
            val statisticTable = tables.firstOrNull { it.contains("StatisticData") }

            val records = recordTable?.let { table ->
                TomatoRowMapper.mapRecordRows(readRows(db, table))
            }.orEmpty()
            val today = todayTable?.let { table ->
                TomatoRowMapper.mapTodayRows(readRows(db, table, limit = 2000))
            }.orEmpty()
            val statistic = statisticTable?.let { table ->
                TomatoRowMapper.mapStatisticRows(readRows(db, table, limit = 200))
            }
            return TomatoSnapshot(records = records, todaySummaries = today, statistic = statistic, readAt = clock())
        } finally {
            db.close()
        }
    }

    private fun readRows(db: SQLiteDatabase, table: String, limit: Int = 20000): List<Map<String, Any?>> {
        val safeTable = table.replace("\"", "\"\"")
        val rows = ArrayList<Map<String, Any?>>()
        db.rawQuery("SELECT * FROM \"$safeTable\" LIMIT $limit", null).use { cursor ->
            val columnNames = cursor.columnNames
            while (cursor.moveToNext()) {
                val row = HashMap<String, Any?>(columnNames.size)
                for (i in columnNames.indices) {
                    row[columnNames[i]] = readCursorValue(cursor, i)
                }
                rows += row
            }
        }
        return rows
    }

    private fun readCursorValue(cursor: Cursor, index: Int): Any? = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(index)
        else -> cursor.getString(index)
    }

    companion object {
        const val PACKAGE = "com.plan.kot32.tomatotime"
        const val SOURCE_DATABASES_DIR = "/data/data/$PACKAGE/databases"
        const val DB_NAME = "afinal.db"
    }
}
