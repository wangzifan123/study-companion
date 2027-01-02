package com.yanwenzi.peixue.ui.viewmodel

import com.yanwenzi.peixue.data.fake.FakeAppContainer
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
 * 联系人排序与人格管理：拖拽排序持久化、新建排末尾、预置可编辑可删除、
 * 删除当前启用人格自动切换、只剩一个禁止删除、恢复缺失预置不覆盖已有。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PersonaManagementTest {

    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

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
    fun `preset personas are ordered 0 1 2 and reorder persists`() = vmTest {
        val container = container()
        val repo = container.repositories.persona

        val initial = repo.observePersonas().first()
        assertEquals(listOf("persona-friend", "persona-mentor", "persona-coach"), initial.map { it.id })
        assertEquals(listOf(0, 1, 2), initial.map { it.sortOrder })

        repo.reorderPersonas(listOf("persona-coach", "persona-friend", "persona-mentor"))
        val reordered = repo.observePersonas().first()
        assertEquals(listOf("persona-coach", "persona-friend", "persona-mentor"), reordered.map { it.id })
        assertEquals(listOf(0, 1, 2), reordered.map { it.sortOrder })
    }

    @Test
    fun `new custom persona appends to the end of the list`() = vmTest {
        val container = container()
        val repo = container.repositories.persona
        val viewModel = CustomPersonaViewModel(container.repositories)
        viewModel.state.first { it.draft != null }
        viewModel.updateDraft { it.copy(name = "阿栀", systemPrompt = "你是阿栀，一位耐心的同桌。") }
        var savedId: String? = null
        viewModel.save { savedId = it }
        advanceUntilIdle()

        val personas = repo.observePersonas().first()
        assertNotNull(savedId)
        assertEquals(personas.last().id, savedId)
        assertEquals(3, personas.last().sortOrder)
    }

    @Test
    fun `editing a preset keeps isPreset and sortOrder`() = vmTest {
        val container = container()
        val repo = container.repositories.persona
        val viewModel = CustomPersonaViewModel(container.repositories, draftPersonaId = "persona-mentor")
        val draft = viewModel.state.first { it.draft != null }.draft!!
        assertTrue(draft.isPreset)
        assertEquals(1, draft.sortOrder)

        viewModel.updateDraft { it.copy(name = "知夏学姐") }
        viewModel.save { }
        advanceUntilIdle()

        val saved = repo.getPersona("persona-mentor")!!
        assertEquals("知夏学姐", saved.name)
        assertTrue(saved.isPreset)
        assertEquals(1, saved.sortOrder)
    }

    @Test
    fun `preset personas can be deleted and deleting active persona activates the first remaining`() = vmTest {
        val container = container()
        val repo = container.repositories.persona
        val settings = container.repositories.settings
        settings.updateSettings(settings.getSettings().copy(activePersonaId = "persona-friend"))

        repo.deletePersona("persona-friend")
        val remaining = repo.observePersonas().first()
        assertEquals(listOf("persona-mentor", "persona-coach"), remaining.map { it.id })
        assertEquals("persona-mentor", settings.getSettings().activePersonaId)
    }

    @Test
    fun `last remaining persona cannot be deleted and error is surfaced`() = vmTest {
        val container = container()
        val repo = container.repositories.persona
        val viewModel = ContactsViewModel(container.repositories)
        viewModel.state.first { !it.isLoading }

        val coach = repo.getPersona("persona-coach")!!
        viewModel.deletePersona(coach) { }
        advanceUntilIdle()
        repo.deletePersona("persona-friend")
        advanceUntilIdle()

        val last = repo.observePersonas().first().single()
        var deleted = false
        viewModel.deletePersona(last) { deleted = true }
        advanceUntilIdle()

        assertFalse(deleted)
        assertEquals(1, repo.observePersonas().first().size)
        assertEquals("至少保留一个人格，不能删除", viewModel.state.first { it.errorMessage != null }.errorMessage)
    }

    @Test
    fun `restore defaults re-adds only missing presets without overwriting existing ones`() = vmTest {
        val container = container()
        val repo = container.repositories.persona
        val viewModel = ContactsViewModel(container.repositories)
        viewModel.state.first { !it.isLoading }

        // 修改已有的知夏（保留自定义改动），删掉阿凛
        val mentor = repo.getPersona("persona-mentor")!!
        repo.upsertPersona(mentor.copy(name = "改过的知夏", avatarUri = "content://avatar/x"))
        repo.reorderPersonas(listOf("persona-friend", "persona-coach", "persona-mentor"))
        repo.deletePersona("persona-coach")
        assertEquals(2, repo.observePersonas().first().size)

        viewModel.restoreDefaultPersonas { }
        advanceUntilIdle()

        val after = repo.observePersonas().first()
        assertEquals(3, after.size)
        assertTrue(after.any { it.id == "persona-coach" })
        val restoredMentor = after.first { it.id == "persona-mentor" }
        assertEquals("改过的知夏", restoredMentor.name)
        assertEquals("content://avatar/x", restoredMentor.avatarUri)
        assertNull(after.firstOrNull { it.name == "小满" }?.avatarUri)
    }
}
