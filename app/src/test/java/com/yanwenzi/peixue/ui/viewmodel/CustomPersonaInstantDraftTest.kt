package com.yanwenzi.peixue.ui.viewmodel

import com.yanwenzi.peixue.data.fake.FakeAppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
 * 自定义人格首帧：编辑页从导航拿到已加载人格后应同步起稿，
 * 不再先出现一帧 loading 再跳出表单；没有快照时退回异步读库。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CustomPersonaInstantDraftTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun container() = FakeAppContainer(today = LocalDate.now(), now = Instant.now())

    @Test
    fun `edit screen draft is available on first frame without waiting for repository`() = runTest(dispatcher) {
        val container = container()
        val mentor = container.repositories.persona.getPersona("persona-mentor")!!
        val viewModel = CustomPersonaViewModel(
            container.repositories,
            draftPersonaId = "persona-mentor",
            initialPersona = mentor,
        )

        // 协程队列尚未推进时，首帧状态就已经带出草稿
        val initial = viewModel.state.value
        assertFalse(initial.isLoading)
        assertNotNull(initial.draft)
        assertEquals("persona-mentor", initial.draft!!.id)
        assertEquals(mentor.name, initial.draft!!.name)
        assertTrue(initial.draft!!.isPreset)
        assertEquals(mentor.sortOrder, initial.draft!!.sortOrder)

        // 预置人格异步补齐，不覆盖草稿
        advanceUntilIdle()
        assertEquals(3, viewModel.state.value.presets.size)
        assertEquals("persona-mentor", viewModel.state.value.draft!!.id)
    }

    @Test
    fun `new custom persona also starts with a synchronous blank draft`() = runTest(dispatcher) {
        val container = container()
        val viewModel = CustomPersonaViewModel(container.repositories)

        val initial = viewModel.state.value
        assertFalse(initial.isLoading)
        assertNotNull(initial.draft)
        assertEquals("", initial.draft!!.name)
        assertEquals("", initial.draft!!.systemPrompt)

        advanceUntilIdle()
        assertEquals(3, viewModel.state.value.presets.size)
        assertEquals(initial.draft!!.id, viewModel.state.value.draft!!.id)
    }

    @Test
    fun `without snapshot the edit screen still falls back to async load`() = runTest(dispatcher) {
        val container = container()
        val viewModel = CustomPersonaViewModel(
            container.repositories,
            draftPersonaId = "persona-mentor",
        )
        assertTrue(viewModel.state.value.isLoading)
        assertNull(viewModel.state.value.draft)

        advanceUntilIdle()
        assertFalse(viewModel.state.value.isLoading)
        assertEquals("persona-mentor", viewModel.state.value.draft!!.id)
    }
}
