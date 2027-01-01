package com.yanwenzi.peixue.data.backup

import com.yanwenzi.peixue.data.db.PersonaEntity
import com.yanwenzi.peixue.data.tomatodo.TomatoNotificationParser
import com.yanwenzi.peixue.data.tomatodo.TomatoRowMapper
import com.yanwenzi.peixue.data.tomatodo.TomatoSignalKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class BackupAndTomatoTest {
    private fun personaEntity(id: String = "persona-friend") = PersonaEntity(
        id = id,
        name = "小满",
        tagline = "同龄朋友",
        isPreset = true,
        systemPrompt = "固定人格提示词",
        styleJson = "{}",
        avatarUri = null,
        relationshipEnabled = false,
        createdAt = 1L,
    )

    @Test
    fun backupZipAndJsonRoundTrip() {
        val snapshot = BackupSnapshot(
            exportedAt = 123L,
            settingsJson = """{"activePersonaId":"persona-friend"}""",
            personas = listOf(personaEntity()),
        )
        val json = BackupCodec.encode(snapshot)
        val decoded = BackupCodec.decode(json)
        assertEquals(1, decoded.personas.size)
        assertEquals("小满", decoded.personas[0].name)
        assertEquals("persona-friend", decoded.personas[0].id)

        val out = ByteArrayOutputStream()
        BackupCodec.writeZip(snapshot, out)
        val zipBytes = out.toByteArray()
        val fromZip = BackupCodec.readAuto(zipBytes)
        assertEquals(1, fromZip.personas.size)
        assertEquals(123L, fromZip.exportedAt)
        val direct = BackupCodec.readZip(ByteArrayInputStream(zipBytes))
        assertEquals(snapshot.summary(), direct.summary())
    }

    @Test
    fun backupValidationRejectsBrokenReferencesAndSchema() {
        val missingPersona = BackupSnapshot()
        val err1 = runCatching { BackupCodec.validate(missingPersona) }.exceptionOrNull()
        assertTrue(err1 is BackupFormatException)

        val badSchema = BackupSnapshot(schema = "other", personas = listOf(personaEntity()))
        val err2 = runCatching { BackupCodec.decode(BackupCodec.encode(badSchema)) }.exceptionOrNull()
        assertTrue(err2 is BackupFormatException)

        val badJson = runCatching { BackupCodec.decode("not json") }.exceptionOrNull()
        assertTrue(badJson is BackupFormatException)

        val badTask = BackupSnapshot(
            personas = listOf(personaEntity()),
            tasks = listOf(
                com.yanwenzi.peixue.data.db.TaskItemEntity(
                    id = "t1", planId = "missing-plan", title = "x", status = "TODO", order = 0,
                    estimatedMinutes = 10, note = "", source = "AI", selectedForRound = false,
                    createdAt = 0L, completedAt = null,
                ),
            ),
        )
        val err3 = runCatching { BackupCodec.validate(badTask) }.exceptionOrNull()
        assertTrue(err3 is BackupFormatException)
    }

    @Test
    fun tomatoRowMapperMapsRecordsAndFiltersInvalidRows() {
        val rows = listOf(
            mapOf(
                "_id" to 7,
                "name" to "背单词",
                "time" to 25.0,
                "i2" to 100,
                "startDate" to 1_700_000_000_000L,
                "createDate" to 1_699_999_000_000L,
            ),
            mapOf("name" to "没有时长", "time" to 0, "startDate" to 1_700_000_000_000L),
            mapOf("name" to "没有日期", "time" to 30),
            // Duplicate _id is deduplicated by externalId.
            mapOf("_id" to "7", "name" to "背单词", "time" to 25, "startDate" to 1_700_000_000_000L),
            mapOf("name" to "无 id 的任务", "time" to 45, "startDate" to "1700000000"),
        )
        val records = TomatoRowMapper.mapRecordRows(rows)
        assertEquals(2, records.size)
        val first = records[0]
        assertEquals("record2:7", first.externalId)
        assertEquals("背单词", first.name)
        assertEquals(25, first.minutes)
        assertEquals(100, first.completionPct)
        assertTrue(first.startDate.toEpochMilli() == 1_700_000_000_000L)
        assertTrue(records[1].externalId.startsWith("record2:"))
        // 1700000000 seconds -> normalized to millis
        assertEquals(1_700_000_000_000L, records[1].startDate.toEpochMilli())
    }

    @Test
    fun tomatoRowMapperMapsTodayAndStatisticRows() {
        val today = TomatoRowMapper.mapTodayRows(
            listOf(mapOf("year" to 2026, "month" to 2, "day" to 15, "countToDo" to 4, "countTime" to 120)),
        )
        assertEquals(1, today.size)
        assertEquals(LocalDate.of(2026, 3, 15), today[0].date)
        assertEquals(4, today[0].countToDo)
        assertEquals(120, today[0].countTime)

        val stat = TomatoRowMapper.mapStatisticRows(listOf(mapOf("TotalCompleteToDo" to 3110, "TotalTime" to 50000)))
        assertNotNull(stat)
        assertEquals(3110, stat!!.totalCompleteToDo)
        assertEquals(50000, stat.totalTime)

        val kvStat = TomatoRowMapper.mapStatisticRows(
            listOf(mapOf("k" to "TotalCompleteToDo", "v" to 12), mapOf("k" to "TotalTime", "v" to 300)),
        )
        assertEquals(12, kvStat?.totalCompleteToDo)
        assertEquals(300, kvStat?.totalTime)
        assertNull(TomatoRowMapper.mapStatisticRows(emptyList()))
    }

    @Test
    fun tomatoNotificationParserClassifiesSignals() {
        val running = TomatoNotificationParser.parse("番茄ToDo", "专注中 剩余 24:30")
        assertEquals(TomatoSignalKind.RUNNING, running?.kind)
        assertEquals(24 * 60 + 30, running?.remainingSeconds)

        val paused = TomatoNotificationParser.parse("番茄ToDo", "已暂停", "剩余 10:00")
        assertEquals(TomatoSignalKind.PAUSED, paused?.kind)
        assertEquals(600, paused?.remainingSeconds)

        val finished = TomatoNotificationParser.parse("番茄ToDo", "专注完成！已专注 25 分钟")
        assertEquals(TomatoSignalKind.FINISHED, finished?.kind)
        assertEquals(25, finished?.completedMinutes)

        val progressOnly = TomatoNotificationParser.parse("番茄ToDo", "", progressMax = 100, progress = 40)
        assertEquals(TomatoSignalKind.RUNNING, progressOnly?.kind)
        assertEquals(60, progressOnly?.remainingSeconds)

        assertNull(TomatoNotificationParser.parse("微信", "新消息"))
        assertNull(TomatoNotificationParser.parse("", ""))
        assertEquals(90, TomatoNotificationParser.extractMinutes("已专注90分钟"))
    }
}
