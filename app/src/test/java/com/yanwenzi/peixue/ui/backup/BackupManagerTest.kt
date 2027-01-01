package com.yanwenzi.peixue.ui.backup

import com.yanwenzi.peixue.data.fake.FakeAppContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BackupManagerTest {

    private fun container() = FakeAppContainer(
        today = LocalDate.of(2027, 1, 1),
        now = Instant.parse("2027-01-01T03:00:00Z"),
    )

    @Test
    fun `export then import restores data after clearing`() = runTest {
        val container = container()
        val repositories = container.repositories
        val manager = BackupManager(repositories)

        val json = manager.exportJson(container.store.now)
        val personasBefore = repositories.persona.observePersonas().first()
        val memoriesBefore = repositories.memory.observeMemories().first()
        val tasksBefore = repositories.task.observeTasks("plan-today").first()
        val diaryBefore = repositories.diary.observeDiaryEntries("persona-friend").first()

        repositories.settings.clearAllData()
        assertTrue(repositories.memory.observeMemories().first().isEmpty())
        assertTrue(repositories.task.observeTasks("plan-today").first().isEmpty())
        assertFalse(repositories.settings.getSettings().onboarding.completed)

        val result = manager.importJson(json)

        assertTrue(result.importedCount > 0)
        assertEquals(memoriesBefore.size, repositories.memory.observeMemories().first().size)
        assertEquals(tasksBefore.size, repositories.task.observeTasks("plan-today").first().size)
        assertEquals(diaryBefore.size, repositories.diary.observeDiaryEntries("persona-friend").first().size)
        assertEquals(personasBefore.size, repositories.persona.observePersonas().first().size)

        val settings = repositories.settings.getSettings()
        assertTrue("导入后不应把用户弹回引导页", settings.onboarding.completed)
        assertEquals("高中", settings.studyProfile.educationLevel)
        assertEquals("https://api.example.com/v1", settings.api.baseUrl)
    }

    @Test
    fun `importing twice merges by id instead of duplicating`() = runTest {
        val container = container()
        val repositories = container.repositories
        val manager = BackupManager(repositories)
        val json = manager.exportJson(container.store.now)

        manager.importJson(json)
        val afterFirst = snapshotCounts(container)
        val second = manager.importJson(json)
        val afterSecond = snapshotCounts(container)

        assertEquals(afterFirst, afterSecond)
        assertTrue("重复导入应提示跳过", second.warnings.isNotEmpty())
    }

    @Test
    fun `invalid or foreign files are rejected`() = runTest {
        val manager = BackupManager(container().repositories)

        val notJson = runCatching { manager.importJson("这不是备份") }.exceptionOrNull()
        assertTrue(notJson is IllegalArgumentException)

        val foreign = runCatching {
            manager.importJson("""{"schema":"other-app","version":1,"exportedAt":"2027-01-01T00:00:00Z","settings":{}}""")
        }.exceptionOrNull()
        assertTrue(foreign is IllegalArgumentException)

        val future = runCatching {
            manager.importJson(
                """{"schema":"peixue-backup","version":99,"exportedAt":"2027-01-01T00:00:00Z","settings":{}}""",
            )
        }.exceptionOrNull()
        assertTrue(future is IllegalArgumentException)
    }

    private suspend fun snapshotCounts(container: FakeAppContainer): List<Int> {
        val repositories = container.repositories
        val personas = repositories.persona.observePersonas().first()
        val plans = repositories.plan.observePlans(null).first()
        return listOf(
            personas.size,
            repositories.memory.observeMemories().first().size,
            plans.size,
            plans.sumOf { repositories.task.observeTasks(it.id).first().size },
            repositories.review.observeReviews(null).first().size,
            personas.sumOf { repositories.diary.observeDiaryEntries(it.id).first().size },
            personas.sumOf { repositories.diary.observeDreams(it.id).first().size },
            repositories.diary.observeEmotionLogs(Instant.EPOCH, Instant.parse("3000-01-01T00:00:00Z")).first().size,
            personas.sumOf { repositories.expression.observeRules(it.id, null).first().size },
        )
    }
}
