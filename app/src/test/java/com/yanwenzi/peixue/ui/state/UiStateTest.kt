package com.yanwenzi.peixue.ui.state

import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.DeliveryStatus
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.ui.system.ApiProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class UiStateTest {

    @Test
    fun `onboarding can continue depends on the current step`() {
        val base = OnboardingUiState()
        assertEquals(4, base.stepCount)
        assertFalse(base.canContinue)

        val apiReady = base.copy(api = ApiSettings(baseUrl = "https://x/v1", apiKey = "k", model = "m"))
        assertTrue(apiReady.canContinue)

        assertFalse(base.copy(step = 1).canContinue)
        assertTrue(base.copy(step = 1, selectedPersonaId = "persona-friend").canContinue)

        assertTrue(base.copy(step = 2).canContinue)
        assertFalse(base.isReplay)

        assertFalse(base.copy(step = 3).canContinue)
        assertTrue(
            base.copy(step = 3, profile = StudyProfile(educationLevel = "高中", dailyAvailableMinutes = 120)).canContinue,
        )
    }

    @Test
    fun `onboarding step zero only needs an address and a model`() {
        val base = OnboardingUiState()
        assertFalse(base.copy(api = ApiSettings(baseUrl = "https://x/v1")).canContinue)
        assertFalse(base.copy(api = ApiSettings(model = "m")).canContinue)
        // 本机服务（如 Ollama）不需要 Key。
        assertTrue(base.copy(api = ApiSettings(baseUrl = "http://127.0.0.1:11434/v1", model = "qwen")).canContinue)
    }

    @Test
    fun `model settings draft needs a name an address and a model`() {
        val provider = ApiProvider(id = "p", name = "DeepSeek", baseUrl = "https://api.deepseek.com/v1", model = "deepseek-chat")
        assertFalse(ModelSettingsUiState().canSaveDraft)
        assertFalse(ModelSettingsUiState(draft = provider.copy(name = " ")).canSaveDraft)
        assertFalse(ModelSettingsUiState(draft = provider.copy(model = "")).canSaveDraft)
        assertTrue(ModelSettingsUiState(draft = provider).canSaveDraft)
        assertFalse(ModelSettingsUiState().isEditing)
        assertTrue(ModelSettingsUiState(draft = provider).isEditing)
    }

    @Test
    fun `chat state exposes the streaming message and the send gate`() {
        val now = Instant.parse("2027-01-01T03:00:00Z")
        val persona = Persona(id = "p", name = "小满", systemPrompt = "prompt", createdAt = now)
        val streaming = Message("m2", "p", MessageRole.ASSISTANT, "", now, deliveryStatus = DeliveryStatus.STREAMING)
        val state = ChatUiState(
            activePersona = persona,
            messages = listOf(Message("m1", "p", MessageRole.USER, "在吗", now), streaming),
        )

        assertEquals("m2", state.streamingMessageId)
        assertTrue(state.canSend)
        assertFalse(state.copy(isSending = true).canSend)
        assertNull(state.copy(messages = emptyList()).streamingMessageId)
    }

    @Test
    fun `message state picks the round task and counts remaining ones`() {
        val now = Instant.parse("2027-01-01T03:00:00Z")
        val tasks = listOf(
            TaskItem("t1", "plan", "已完成", TaskStatus.DONE, createdAt = now),
            TaskItem("t2", "plan", "本轮", TaskStatus.IN_PROGRESS, selectedForRound = true, createdAt = now),
            TaskItem("t3", "plan", "待办", TaskStatus.TODO, createdAt = now),
            TaskItem("t4", "plan", "跳过", TaskStatus.SKIPPED, createdAt = now),
        )
        val state = MessageUiState(tasks = tasks)

        assertEquals("t2", state.roundTask?.id)
        assertEquals(2, state.remainingTaskCount)
    }

    @Test
    fun `custom persona needs a name and a system prompt`() {
        val now = Instant.parse("2027-01-01T03:00:00Z")
        assertFalse(CustomPersonaUiState().canSave)
        assertFalse(CustomPersonaUiState(draft = Persona("p", "  ", systemPrompt = "x", createdAt = now)).canSave)
        assertFalse(CustomPersonaUiState(draft = Persona("p", "阿栀", systemPrompt = " ", createdAt = now)).canSave)
        assertTrue(CustomPersonaUiState(draft = Persona("p", "阿栀", systemPrompt = "x", createdAt = now)).canSave)
    }

    @Test
    fun `permission state is all granted only when every switch is on`() {
        assertFalse(PermissionUiState().allGranted)
        assertFalse(PermissionUiState(rootGranted = true, notificationAccessGranted = true).allGranted)
        assertTrue(
            PermissionUiState(rootGranted = true, notificationAccessGranted = true, postNotificationsGranted = true).allGranted,
        )
    }

    @Test
    fun `conversation state carries assistant messages for the message page timeline`() {
        val now = Instant.parse("2027-01-01T03:00:00Z")
        val assistant = Message("m1", "p", MessageRole.ASSISTANT, "该休息一下了", now)
        val state = ConversationUiState(aiMessages = listOf(assistant))

        assertEquals(listOf(assistant), state.aiMessages)
        assertTrue(state.conversations.isEmpty())
        assertTrue(ConversationUiState().aiMessages.isEmpty())
    }
}
