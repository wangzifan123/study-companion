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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * 头像数据流：不管从联系人列表还是角色页换头像 / 恢复默认，
 * 都写回同一个 persona 仓库，联系人、聊天顶栏、消息页、角色页应同步更新。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AvatarSyncTest {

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
    fun `avatar changed in contacts syncs to chat conversation list and persona detail`() = vmTest {
        val container = container()
        val contacts = ContactsViewModel(container.repositories)
        val chat = ChatViewModel(container.repositories)
        val conversations = ConversationListViewModel(container.repositories)

        val target = container.repositories.persona.observePersonas().first().first()
        val detail = PersonaDetailViewModel(container.repositories, target.id)
        val avatarUri = "content://media/avatar-1"

        contacts.updateAvatar(target, avatarUri)
        advanceUntilIdle()

        assertEquals(avatarUri, contacts.state.first { s -> s.personas.any { it.avatarUri == avatarUri } }.personas.first { it.id == target.id }.avatarUri)
        assertEquals(avatarUri, chat.state.first { it.activePersona?.avatarUri == avatarUri }.activePersona?.avatarUri)
        assertEquals(avatarUri, conversations.state.first { s -> s.conversations.any { it.persona.avatarUri == avatarUri } }.conversations.first { it.persona.id == target.id }.persona.avatarUri)
        assertEquals(avatarUri, detail.state.first { it.persona?.avatarUri == avatarUri }.persona?.avatarUri)
    }

    @Test
    fun `avatar changed in persona detail syncs everywhere and reset restores default`() = vmTest {
        val container = container()
        val contacts = ContactsViewModel(container.repositories)
        val chat = ChatViewModel(container.repositories)
        val conversations = ConversationListViewModel(container.repositories)

        val target = container.repositories.persona.observeActivePersona().first()!!
        val detail = PersonaDetailViewModel(container.repositories, target.id)
        val avatarUri = "content://media/avatar-2"

        detail.updateAvatar(avatarUri)
        advanceUntilIdle()

        assertEquals(avatarUri, contacts.state.first { s -> s.personas.any { it.avatarUri == avatarUri } }.personas.first { it.id == target.id }.avatarUri)
        assertEquals(avatarUri, chat.state.first { it.activePersona?.avatarUri == avatarUri }.activePersona?.avatarUri)
        assertEquals(avatarUri, conversations.state.first { s -> s.conversations.any { it.persona.id == target.id && it.persona.avatarUri == avatarUri } }.conversations.first { it.persona.id == target.id }.persona.avatarUri)

        // 恢复默认头像走同一条路径：avatarUri 置空，所有页面一起回到首字头像。
        detail.updateAvatar(null)
        advanceUntilIdle()

        val afterReset = container.repositories.persona.observePersonas().first().first { it.id == target.id }
        assertNull(afterReset.avatarUri)
        assertNull(contacts.state.first { s -> s.personas.firstOrNull { it.id == target.id }?.avatarUri == null }.personas.first { it.id == target.id }.avatarUri)
        assertNull(chat.state.first { it.activePersona?.id == target.id && it.activePersona?.avatarUri == null }.activePersona?.avatarUri)
        assertNull(detail.state.first { it.persona?.id == target.id && it.persona?.avatarUri == null }.persona?.avatarUri)
    }
}
