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

    /**
     * 不依赖 [Shell.isAppGrantedRoot]：libsu 在进程内尚未创建过 shell 时它返回 null（未定），
     * 直接用 `== true` 会把「还没试过」误判成「没授权」。这里真正执行一次 `id -u` 来判断。
     */
    override fun isAvailable(): Boolean {
        if (isRootIdOutcome(exec("id -u"))) return true
        return isRootIdOutcome(exec("id"))
    }

    private fun isRootIdOutcome(outcome: ShellOutcome): Boolean {
        if (!outcome.success) return false
        val lines = outcome.out.map { it.trim() }.filter { it.isNotEmpty() }
        return lines.any { it == "0" } || lines.any { it.contains("uid=0") }
    }

    override fun exec(command: String): ShellOutcome = runCatching {
        val out = ArrayList<String>()
        val err = ArrayList<String>()
        val shell = newShell()
        try {
            val result = shell.newJob().add(command).to(out, err).exec()
            ShellOutcome(result.code, out.toList(), err.toList())
        } finally {
            runCatching { shell.close() }
        }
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
        if (!rootShell.isAvailable()) {
            val probe = rootShell.exec("id -u")
            val stderr = probe.err.joinToString(" ").trim()
            val stdout = probe.out.joinToString(" ").trim()
            val detail = buildString {
                append("root 未授权或 su 执行失败（code=${probe.code}")
                if (stderr.isNotEmpty()) append("，stderr=$stderr")
                if (stderr.isEmpty() && stdout.isNotEmpty()) append("，输出=$stdout")
                append("）")
            }
            throw IllegalStateException(detail)
        }
        val workDir = File(context.cacheDir, "tomato-sync-${UUID.randomUUID()}")
        val targetDb = File(workDir, DB_NAME)
        try {
            if (!workDir.exists() && !workDir.mkdirs()) throw IllegalStateException("无法创建临时目录：${workDir.absolutePath}")
            val sourcePath = "$SOURCE_DATABASES_DIR/$DB_NAME"
            val targetPath = targetDb.absolutePath
            // cp -a 会保留源文件的 root 属主与 600/660 权限，app 进程随后打不开；拷完统一 chmod 644。
            val command = buildString {
                append("if [ ! -f '$sourcePath' ]; then echo 'SOURCE_MISSING' >&2; exit $EXIT_SOURCE_MISSING; fi; ")
                append("mkdir -p '${workDir.absolutePath}' || { echo 'MKDIR_FAILED' >&2; exit $EXIT_COPY_FAILED; }; ")
                append("cp -a '$sourcePath' '$targetPath' && chmod 644 '$targetPath'")
                append(" && (if [ -f '$sourcePath-wal' ]; then cp -a '$sourcePath-wal' '$targetPath-wal' && chmod 644 '$targetPath-wal'; fi)")
                append(" && (if [ -f '$sourcePath-shm' ]; then cp -a '$sourcePath-shm' '$targetPath-shm' && chmod 644 '$targetPath-shm'; fi)")
                append(" && echo OK")
            }
            val outcome = rootShell.exec(command)
            val stderr = outcome.err.joinToString(" ").trim()
            val stdout = outcome.out.joinToString(" ").trim()
            if (!outcome.success) {
                if (outcome.code == EXIT_SOURCE_MISSING || stderr.contains(SOURCE_MISSING_MARKER)) {
                    throw IllegalStateException(sourceMissingMessage())
                }
                val detail = stderr.ifEmpty { stdout.ifEmpty { "无错误输出" } }
                throw IllegalStateException("复制番茄ToDo 数据库失败（code=${outcome.code}）：$detail")
            }
            if (!targetDb.exists() || targetDb.length() == 0L) {
                val detail = stderr.ifEmpty { stdout.ifEmpty { "目标文件不存在或为空" } }
                throw IllegalStateException("复制番茄ToDo 数据库失败（code=${outcome.code}）：$detail")
            }
            if (!targetDb.canRead()) {
                throw IllegalStateException(
                    "复制后的番茄ToDo 数据库 app 无法读取（权限不足，path=$targetPath，size=${targetDb.length()}）",
                )
            }
            try {
                parseDatabase(targetDb)
            } catch (e: IllegalStateException) {
                throw e
            } catch (t: Throwable) {
                throw IllegalStateException("无法打开或读取番茄ToDo 数据库：${t.message ?: t.javaClass.simpleName}", t)
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    private fun sourceMissingMessage(): String {
        val installed = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(PACKAGE, 0)
            true
        }.getOrDefault(false)
        return if (installed) {
            "找不到番茄ToDo 数据库文件：$SOURCE_DATABASES_DIR/$DB_NAME（可能尚未在番茄ToDo 中完成过专注）"
        } else {
            "番茄ToDo 未安装（$PACKAGE），找不到数据库文件：$SOURCE_DATABASES_DIR/$DB_NAME"
        }
    }

    /** Reads the copied sqlite file; exposed internal for tests using a fixture database. */
    internal fun parseDatabase(dbFile: File): TomatoSnapshot {
        val db = try {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (t: Throwable) {
            throw IllegalStateException("无法打开番茄ToDo 数据库（${dbFile.name}）：${t.message ?: t.javaClass.simpleName}", t)
        }
        try {
            val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            val recordTable = tables.firstOrNull { it.endsWith("_model_data_Record2") } ?: tables.firstOrNull { it.contains("Record2") }
            if (recordTable == null) {
                throw IllegalStateException(
                    "番茄ToDo 数据库中找不到 Record2 表（现有表：${tables.joinToString(", ").ifEmpty { "无" }}）",
                )
            }
            val todayTable = tables.firstOrNull { it.contains("TodayDataModel") }
            val statisticTable = tables.firstOrNull { it.contains("StatisticData") }

            val rawRecordRows = readRows(db, recordTable)
            val records = TomatoRowMapper.mapRecordRows(rawRecordRows)
            if (records.isEmpty()) {
                throw IllegalStateException(
                    "番茄ToDo 的 $recordTable 表有 ${rawRecordRows.size} 行，但解析出 0 条有效记录",
                )
            }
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
        private const val EXIT_SOURCE_MISSING = 20
        private const val EXIT_COPY_FAILED = 21
        private const val SOURCE_MISSING_MARKER = "SOURCE_MISSING"
    }
}
