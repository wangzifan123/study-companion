package com.yanwenzi.peixue.ui.backup

import com.yanwenzi.peixue.data.fake.FakeAppContainer
import com.yanwenzi.peixue.domain.model.AppSettings
import com.yanwenzi.peixue.domain.model.AppearanceSettings
import com.yanwenzi.peixue.domain.model.AppearanceThemeIds
import com.yanwenzi.peixue.domain.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BackupManagerTest {

    private val json = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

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

    @Test
    fun `settings dto round trip keeps appearance fields`() {
        val appearance = AppearanceSettings(
            themeMode = ThemeMode.DARK,
            themeId = AppearanceThemeIds.PURPLE,
            dynamicColor = false,
        )

        val restored = AppSettings(appearance = appearance).toDto().toDomain()

        assertEquals(appearance, restored.appearance)
        assertEquals(ThemeMode.DARK, restored.appearance.themeMode)
        assertEquals("purple", restored.appearance.themeId)
        assertFalse(restored.appearance.dynamicColor)
    }

    @Test
    fun `legacy backup settings without appearance falls back to default appearance`() {
        val legacy = """{"api":{}}"""
        val settings = json.decodeFromString(SettingsDto.serializer(), legacy)

        assertEquals(AppearanceSettingsDto(), settings.appearance)
        assertEquals(AppearanceSettings(), settings.toDomain().appearance)
        assertNull(settings.lastSyncError)
        assertNull(settings.toDomain().lastSyncError)
    }

    @Test
    fun `backup settings dto round trip keeps last sync error`() {
        val restored = AppSettings(lastSyncError = "root 未授权").toDto().toDomain()

        assertEquals("root 未授权", restored.lastSyncError)
    }

    @Test
    fun `export then import restores custom appearance and legacy backup defaults it`() = runTest {
        val container = container()
        val repositories = container.repositories
        val manager = BackupManager(repositories)
        val appearance = AppearanceSettings(
            themeMode = ThemeMode.LIGHT,
            themeId = AppearanceThemeIds.ORANGE,
            dynamicColor = false,
        )
        repositories.settings.updateSettings(repositories.settings.getSettings().copy(appearance = appearance))

        val json = manager.exportJson(container.store.now)
        repositories.settings.updateSettings(AppSettings())
        assertEquals(AppearanceSettings(), repositories.settings.getSettings().appearance)

        manager.importJson(json)
        assertEquals(appearance, repositories.settings.getSettings().appearance)

        // 旧备份（settings 里没有 appearance 字段）导入后回退默认外观
        repositories.settings.updateSettings(AppSettings())
        val legacyBackup = """{"schema":"peixue-backup","version":1,"exportedAt":"2027-01-01T00:00:00Z","settings":{"api":{}}}"""
        manager.importJson(legacyBackup)
        assertEquals(AppearanceSettings(), repositories.settings.getSettings().appearance)
    }
}
