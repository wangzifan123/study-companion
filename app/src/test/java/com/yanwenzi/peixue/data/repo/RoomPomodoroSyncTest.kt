package com.yanwenzi.peixue.data.repo

import com.yanwenzi.peixue.domain.model.PomodoroRecord
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class RoomPomodoroSyncTest {

    private fun record(id: String) = PomodoroRecord(
        id = id,
        externalId = "record2:$id",
        name = "背单词",
        minutes = 25,
        completionPct = 100,
        startDate = Instant.ofEpochMilli(1_700_000_000_000L),
        createDate = Instant.ofEpochMilli(1_700_000_000_000L),
    )

    @Test
    fun `sync returns readable error when tomato source throws`() = runTest {
        val reason = "root 未授权或 su 执行失败（code=1，stderr=denied）"
        val repository = RoomPomodoroRepository.forTesting(
            clock = { Instant.ofEpochMilli(1_000L) },
            tomatoSyncSource = { throw IllegalStateException(reason) },
        )

        val result = repository.syncFromTomatoToDo()

        assertEquals(0, result.importedCount)
        assertEquals(0, result.skippedCount)
        assertEquals(1_000L, result.syncedAt)
        assertEquals(reason, result.error)
    }

    @Test
    fun `sync reports error when tomato source is missing or returns null`() = runTest {
        val noSource = RoomPomodoroRepository.forTesting(
            clock = { Instant.ofEpochMilli(2_000L) },
            tomatoSyncSource = null,
        )
        assertNotNull(noSource.syncFromTomatoToDo().error)

        val nullResult = RoomPomodoroRepository.forTesting(
            clock = { Instant.ofEpochMilli(3_000L) },
            tomatoSyncSource = { null },
        )
        val result = nullResult.syncFromTomatoToDo()
        assertEquals(0, result.importedCount)
        assertEquals(0, result.skippedCount)
        assertNotNull(result.error)
    }

    @Test
    fun `sync success clears error and counts imported and skipped records`() = runTest {
        val existingIds = mutableSetOf<String>()
        val repository = RoomPomodoroRepository.forTesting(
            clock = { Instant.ofEpochMilli(4_000L) },
            tomatoSyncSource = { listOf(record("1"), record("2")) },
            recordInserter = { entity ->
                if (existingIds.add(entity.externalId)) 1L else -1L
            },
        )
        // 第 2 条按 externalId 视为已存在（模拟 insertIgnore 返回 -1）。
        existingIds += "record2:2"

        val result = repository.syncFromTomatoToDo()

        assertEquals(1, result.importedCount)
        assertEquals(1, result.skippedCount)
        assertEquals(4_000L, result.syncedAt)
        assertNull(result.error)
    }
}
