package com.yanwenzi.peixue.ui.viewmodel

import com.yanwenzi.peixue.data.fake.FakeAppContainer
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.AppearanceSettings
import com.yanwenzi.peixue.domain.model.AppearanceThemeIds
import com.yanwenzi.peixue.domain.model.ThemeMode
import com.yanwenzi.peixue.domain.model.Attachment
import com.yanwenzi.peixue.domain.model.ExpressionReviewAction
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.SyncResult
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.domain.repository.PomodoroRepository
import com.yanwenzi.peixue.ui.system.InMemoryProviderStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * ViewModel 与契约自带的 Fake 仓库联动：验证界面动作确实落到仓库上，
 * 且不写死任何假数据（F5 / F8）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {

    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    /** Main 必须在 ViewModel 创建之前就位：viewModelScope 会缓存 Dispatchers.Main.immediate。 */
    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun vmTest(block: suspend TestScope.() -> Unit) = runTest(mainDispatcher) { block() }

    private fun container() = FakeAppContainer(today = LocalDate.now(), now = Instant.now())

    @Test
    fun `chat sends a message and clears the draft`() = vmTest {
        val container = container()
        val viewModel = ChatViewModel(container.repositories)
        val before = container.repositories.chat.observeMessages().first().size

        viewModel.onDraftChange("我有点学不动了")
        viewModel.send()
        advanceUntilIdle()

        val messages = container.repositories.chat.observeMessages().first()
        assertEquals(before + 2, messages.size)
        assertEquals("", viewModel.draft.value)
        val state = viewModel.state.first { it.messages.size == before + 2 && !it.isSending }
        assertNull(state.errorMessage)
    }

    @Test
    fun `chat keeps pending attachments until they are removed or sent`() = vmTest {
        val viewModel = ChatViewModel(container().repositories)
        viewModel.addAttachment(
            Attachment.TextFile("att-1", "笔记.md", "text/markdown", "content://demo", "# 笔记"),
        )

        assertEquals(1, viewModel.state.first { it.pendingAttachments.isNotEmpty() }.pendingAttachments.size)

        viewModel.removeAttachment("att-1")
        assertTrue(viewModel.state.first { it.pendingAttachments.isEmpty() }.pendingAttachments.isEmpty())
    }

    @Test
    fun `message screen toggles a task and adds a manual one`() = vmTest {
        val container = container()
        val viewModel = MessageViewModel(container.repositories)
        val today = LocalDate.now()

        val task = container.repositories.task.observeTasksForDate(today).first().first { it.id == "task-3" }
        viewModel.toggleTask(task)
        advanceUntilIdle()
        val toggled = container.repositories.task.observeTasksForDate(today).first().first { it.id == "task-3" }
        assertEquals(TaskStatus.DONE, toggled.status)

        val before = container.repositories.task.observeTasksForDate(today).first().size
        viewModel.addTask("整理错题本", 20)
        advanceUntilIdle()
        val tasks = container.repositories.task.observeTasksForDate(today).first()
        assertEquals(before + 1, tasks.size)
        assertTrue(tasks.any { it.title == "整理错题本" && it.estimatedMinutes == 20 })
    }

    @Test
    fun `contacts activate switches persona without touching chat history`() = vmTest {
        val container = container()
        val viewModel = ContactsViewModel(container.repositories)
        val history = container.repositories.chat.observeMessages().first()

        viewModel.activate("persona-mentor")
        advanceUntilIdle()

        val state = viewModel.state.first { it.activePersonaId == "persona-mentor" }
        assertEquals("persona-mentor", state.activePersonaId)
        assertEquals(history, container.repositories.chat.observeMessages().first())
    }

    @Test
    fun `persona detail reviews an expression rule and adds a memory`() = vmTest {
        val container = container()
        val viewModel = PersonaDetailViewModel(container.repositories, "persona-friend")

        viewModel.reviewRule("rule-1", ExpressionReviewAction.ADOPT)
        advanceUntilIdle()
        assertEquals(ExpressionRuleState.ADOPTED, container.repositories.expression.getRule("rule-1")?.state)

        val before = container.repositories.memory.observeMemories().first().size
        viewModel.addMemory("英语更适合 25 分钟短轮次", listOf("英语"), MemoryLevel.STABLE, 0.7f)
        advanceUntilIdle()
        val memories = container.repositories.memory.observeMemories().first()
        assertEquals(before + 1, memories.size)
        assertTrue(memories.any { it.content == "英语更适合 25 分钟短轮次" })
    }

    @Test
    fun `custom persona saves a new draft`() = vmTest {
        val container = container()
        val viewModel = CustomPersonaViewModel(container.repositories)
        viewModel.state.first { it.draft != null }

        viewModel.updateDraft { it.copy(name = "阿栀", systemPrompt = "你是阿栀，一位耐心的同桌。") }
        viewModel.setStep(2)
        var savedId: String? = null
        viewModel.save { id -> savedId = id }
        advanceUntilIdle()

        assertNotNull(savedId)
        val personas = container.repositories.persona.observePersonas().first()
        assertTrue(personas.any { it.id == savedId && it.name == "阿栀" && !it.isPreset })
    }

    @Test
    fun `onboarding starts from step one on a fresh install and finishes the flow`() = vmTest {
        val container = FakeAppContainer(today = LocalDate.now(), now = Instant.now(), onboardingCompleted = false)
        val viewModel = OnboardingViewModel(container.repositories)

        val start = viewModel.state.first { !it.isLoading }
        assertEquals(0, start.step)
        assertFalse(start.isReplay)
        assertTrue(start.canContinue)

        viewModel.next()
        advanceUntilIdle()
        assertEquals(1, viewModel.state.first { it.step == 1 }.step)
        assertFalse(container.repositories.settings.getSettings().onboarding.completed)

        viewModel.selectPersona("persona-mentor")
        viewModel.next()
        advanceUntilIdle()
        viewModel.next()
        advanceUntilIdle()
        assertEquals(3, viewModel.state.first { it.step == 3 && !it.isLoading }.step)

        var done = false
        viewModel.finish { done = true }
        advanceUntilIdle()
        assertTrue(done)
        val settings = container.repositories.settings.getSettings()
        assertEquals(3, settings.onboarding.currentStep)
        assertTrue(settings.onboarding.completed)
        assertEquals("persona-mentor", settings.activePersonaId)
    }

    @Test
    fun `replaying onboarding from settings starts at step one and can be left any time`() = vmTest {
        val container = container() // 默认已完成引导
        val viewModel = OnboardingViewModel(container.repositories)

        val start = viewModel.state.first { !it.isLoading }
        assertEquals(0, start.step)
        assertTrue(start.isReplay)

        viewModel.next()
        advanceUntilIdle()
        assertEquals(1, viewModel.state.first { it.step == 1 }.step)
        // 重走期间 completed 保持为 true，中途退出不会被强制弹回引导页。
        assertTrue(container.repositories.settings.getSettings().onboarding.completed)
    }

    @Test
    fun `contacts can change and reset a persona avatar`() = vmTest {
        val container = container()
        val viewModel = ContactsViewModel(container.repositories)
        val persona = container.repositories.persona.observePersonas().first().first()

        viewModel.updateAvatar(persona, "content://avatar/1")
        advanceUntilIdle()
        val changed = container.repositories.persona.observePersonas().first().first { it.id == persona.id }
        assertEquals("content://avatar/1", changed.avatarUri)

        viewModel.updateAvatar(changed, null)
        advanceUntilIdle()
        assertNull(container.repositories.persona.observePersonas().first().first { it.id == persona.id }.avatarUri)
    }

    @Test
    fun `conversation list exposes assistant messages and keeps the active conversation`() = vmTest {
        val container = container()
        val viewModel = ConversationListViewModel(container.repositories)
        val personas = container.repositories.persona.observePersonas().first()
        val allMessages = container.repositories.chat.observeMessages().first()
        val expectedAi = allMessages
            .filter { it.role == MessageRole.ASSISTANT }
            .sortedByDescending { it.createdAt }

        val state = viewModel.state.first {
            it.conversations.size == personas.size && it.aiMessages.size == expectedAi.size
        }
        assertEquals(expectedAi.map { it.id }, state.aiMessages.map { it.id })
        assertTrue(state.aiMessages.all { it.role == MessageRole.ASSISTANT })
        assertTrue(state.aiMessages.zipWithNext().all { (a, b) -> !a.createdAt.isBefore(b.createdAt) })
        assertEquals(1, state.conversations.count { it.isActive })

        var opened = false
        viewModel.open("persona-mentor") { opened = true }
        advanceUntilIdle()
        assertTrue(opened)
        val after = viewModel.state.first { it.conversations.firstOrNull { row -> row.isActive }?.persona?.id == "persona-mentor" }
        assertEquals("persona-mentor", after.conversations.first { it.isActive }.persona.id)
        assertEquals(1, after.conversations.count { it.isActive })
    }

    @Test
    fun `model settings adopts the existing api and saves a new provider`() = vmTest {
        val container = container()
        val store = InMemoryProviderStore()
        container.repositories.settings.updateApiSettings(
            ApiSettings(baseUrl = "https://api.deepseek.com/v1", apiKey = "k", model = "deepseek-chat"),
        )
        val viewModel = ModelSettingsViewModel(container.repositories, store)

        val adopted = viewModel.state.first { it.providers.size == 1 }
        assertEquals("DeepSeek", adopted.providers.first().name)
        assertEquals(adopted.providers.first().id, adopted.activeId)

        viewModel.startCreate("moonshot")
        viewModel.updateDraft { it.copy(apiKey = "k2", model = "moonshot-v1-8k") }
        viewModel.saveDraft()
        advanceUntilIdle()

        val saved = viewModel.state.first { it.providers.size == 2 && it.draft == null }
        val moonshot = saved.providers.first { it.name == "Moonshot Kimi" }
        viewModel.setActive(moonshot.id)
        advanceUntilIdle()

        val api = container.repositories.settings.getSettings().api
        assertEquals("https://api.moonshot.cn/v1", api.baseUrl)
        assertEquals("moonshot-v1-8k", api.model)
        assertEquals("k2", api.apiKey)
    }

    @Test
    fun `settings sync records what was synced and survives viewmodel recreation`() = vmTest {
        val container = container()
        val syncedAt = 1_767_348_000_000L
        val syncingRepo = object : PomodoroRepository by container.repositories.pomodoro {
            override suspend fun syncFromTomatoToDo(): SyncResult =
                SyncResult(importedCount = 3, skippedCount = 2, syncedAt = syncedAt)
        }
        val repositories = container.repositories.copy(pomodoro = syncingRepo)
        val viewModel = SettingsViewModel(repositories, null)

        viewModel.sync()
        advanceUntilIdle()
        val state = viewModel.state.first { it.lastSyncAt == syncedAt && !it.isSyncing }
        assertEquals(3, state.lastSyncImportedCount)
        assertEquals(2, state.lastSyncSkippedCount)
        assertNull(state.errorMessage)

        // 重新创建 ViewModel（模拟重启）后仍能从设置里恢复上次同步结果。
        val recreated = SettingsViewModel(repositories, null)
        val restored = recreated.state.first { it.lastSyncAt == syncedAt }
        assertEquals(3, restored.lastSyncImportedCount)
        assertEquals(2, restored.lastSyncSkippedCount)
    }

    @Test
    fun `settings sync failure shows error and keeps last successful sync record`() = vmTest {
        val container = container()
        val previousAt = 1_767_348_000_000L
        container.repositories.settings.updateSettings(
            container.repositories.settings.getSettings().copy(
                lastSyncAt = previousAt,
                lastSyncImportedCount = 5,
                lastSyncSkippedCount = 7,
            ),
        )
        val failingRepo = object : PomodoroRepository by container.repositories.pomodoro {
            override suspend fun syncFromTomatoToDo(): SyncResult = SyncResult(
                importedCount = 0,
                skippedCount = 0,
                syncedAt = 9_999_999L,
                error = "找不到 Record2 表（现有表：t1）",
            )
        }
        val viewModel = SettingsViewModel(container.repositories.copy(pomodoro = failingRepo), null)

        viewModel.sync()
        advanceUntilIdle()

        val state = viewModel.state.first { !it.isSyncing && it.errorMessage != null }
        assertEquals("番茄ToDo 同步失败：找不到 Record2 表（现有表：t1）", state.errorMessage)
        assertEquals(previousAt, state.lastSyncAt)
        assertEquals(5, state.lastSyncImportedCount)
        assertEquals(7, state.lastSyncSkippedCount)
        val persisted = container.repositories.settings.getSettings()
        assertEquals(previousAt, persisted.lastSyncAt)
        assertEquals(5, persisted.lastSyncImportedCount)
        assertEquals(7, persisted.lastSyncSkippedCount)
        assertEquals("找不到 Record2 表（现有表：t1）", persisted.lastSyncError)
    }

    @Test
    fun `settings sync success clears persisted sync error`() = vmTest {
        val container = container()
        container.repositories.settings.updateSettings(
            container.repositories.settings.getSettings().copy(lastSyncError = "旧错误"),
        )
        val syncedAt = 1_767_348_000_000L
        val syncingRepo = object : PomodoroRepository by container.repositories.pomodoro {
            override suspend fun syncFromTomatoToDo(): SyncResult =
                SyncResult(importedCount = 1, skippedCount = 4, syncedAt = syncedAt)
        }
        val viewModel = SettingsViewModel(container.repositories.copy(pomodoro = syncingRepo), null)

        viewModel.sync()
        advanceUntilIdle()

        val state = viewModel.state.first { it.lastSyncAt == syncedAt && !it.isSyncing }
        assertNull(state.errorMessage)
        val persisted = container.repositories.settings.getSettings()
        assertEquals(syncedAt, persisted.lastSyncAt)
        assertEquals(1, persisted.lastSyncImportedCount)
        assertEquals(4, persisted.lastSyncSkippedCount)
        assertNull(persisted.lastSyncError)
    }

    @Test
    fun `message viewmodel auto syncs once and throttles repeated calls`() = vmTest {
        val container = container()
        var syncCalls = 0
        val countingRepo = object : PomodoroRepository by container.repositories.pomodoro {
            override suspend fun syncFromTomatoToDo(): SyncResult {
                syncCalls++
                return SyncResult(importedCount = 2, skippedCount = 1, syncedAt = 42L)
            }
        }
        val repositories = container.repositories.copy(pomodoro = countingRepo)
        val viewModel = MessageViewModel(repositories, now = { Instant.ofEpochMilli(1_000_000L) })
        advanceUntilIdle()

        val state = viewModel.state.first { it.stats != null && !it.isSyncingTomato }
        assertEquals(1, syncCalls)
        assertNull(state.syncError)
        assertEquals(42L, container.repositories.settings.getSettings().lastSyncAt)

        // 同一 ViewModel 内再次触发不会重复同步。
        viewModel.maybeAutoSyncTomato()
        advanceUntilIdle()
        assertEquals(1, syncCalls)
    }

    @Test
    fun `message viewmodel skips auto sync when today has records and last sync is fresh`() = vmTest {
        val container = container()
        val nowMillis = 1_000_000L
        container.repositories.settings.updateSettings(
            container.repositories.settings.getSettings().copy(lastSyncAt = nowMillis - 60_000L),
        )
        var syncCalls = 0
        val countingRepo = object : PomodoroRepository by container.repositories.pomodoro {
            override suspend fun syncFromTomatoToDo(): SyncResult {
                syncCalls++
                return SyncResult(0, 0, 1L)
            }
        }

        val viewModel = MessageViewModel(
            container.repositories.copy(pomodoro = countingRepo),
            now = { Instant.ofEpochMilli(nowMillis) },
        )
        advanceUntilIdle()
        viewModel.state.first { it.stats != null }

        assertEquals(0, syncCalls)
    }

    @Test
    fun `message viewmodel auto sync failure exposes error and persists lastSyncError`() = vmTest {
        val container = container()
        container.store.pomodoroRecords.value = emptyList()
        container.repositories.settings.updateSettings(
            container.repositories.settings.getSettings().copy(lastSyncAt = 123L, lastSyncError = null),
        )
        val failingRepo = object : PomodoroRepository by container.repositories.pomodoro {
            override suspend fun syncFromTomatoToDo(): SyncResult = SyncResult(
                importedCount = 0,
                skippedCount = 0,
                syncedAt = 456L,
                error = "番茄ToDo 未安装（com.plan.kot32.tomatotime）",
            )
        }

        val viewModel = MessageViewModel(
            container.repositories.copy(pomodoro = failingRepo),
            now = { Instant.ofEpochMilli(1_000_000L) },
        )
        advanceUntilIdle()

        val state = viewModel.state.first { it.syncError != null }
        assertEquals("番茄ToDo 未安装（com.plan.kot32.tomatotime）", state.syncError)
        assertFalse(state.isSyncingTomato)
        val persisted = container.repositories.settings.getSettings()
        assertEquals(123L, persisted.lastSyncAt)
        assertEquals("番茄ToDo 未安装（com.plan.kot32.tomatotime）", persisted.lastSyncError)
    }

    @Test
    fun `settings backup restores data after clearing`() = vmTest {
        val container = container()
        val viewModel = SettingsViewModel(container.repositories, null)

        var json = ""
        viewModel.exportBackup { text -> json = text }
        advanceUntilIdle()
        assertTrue(json.contains("peixue-backup"))

        val memoriesBefore = container.repositories.memory.observeMemories().first().size
        viewModel.clearAllData()
        advanceUntilIdle()
        assertTrue(container.repositories.memory.observeMemories().first().isEmpty())

        viewModel.importBackup(json)
        advanceUntilIdle()
        assertEquals(memoriesBefore, container.repositories.memory.observeMemories().first().size)
        val state = viewModel.state.first { it.backupMessage?.contains("已导入") == true }
        assertFalse(state.isBackupBusy)
    }

    @Test
    fun `settings update appearance persists and reaches ui state`() = vmTest {
        val container = container()
        val viewModel = SettingsViewModel(container.repositories, null)
        val appearance = AppearanceSettings(
            themeMode = ThemeMode.DARK,
            themeId = AppearanceThemeIds.ORANGE,
            dynamicColor = false,
        )

        viewModel.updateAppearance(appearance)
        advanceUntilIdle()

        assertEquals(appearance, container.repositories.settings.getSettings().appearance)
        val state = viewModel.state.first { it.settings.appearance == appearance }
        assertEquals(ThemeMode.DARK, state.settings.appearance.themeMode)
        assertEquals("orange", state.settings.appearance.themeId)
        assertFalse(state.settings.appearance.dynamicColor)
    }
}
