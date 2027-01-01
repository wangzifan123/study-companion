package com.yanwenzi.peixue.ui.preview

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.yanwenzi.peixue.data.fake.FakeAppContainer
import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.ui.navigation.PeixueApp
import com.yanwenzi.peixue.ui.navigation.PersonaTab
import com.yanwenzi.peixue.ui.screens.*
import com.yanwenzi.peixue.ui.state.*
import com.yanwenzi.peixue.ui.theme.PeixueTheme
import java.time.Instant
import java.time.LocalDate

private object PreviewData {
    val container = FakeAppContainer(
        today = LocalDate.of(2027, 1, 1),
        now = Instant.parse("2027-01-01T03:00:00Z"),
    )
    private val store = container.store
    private val activePersona = store.personas.value.first()
    private val stats = StudyStats(
        date = store.today,
        todayMinutes = 70,
        weekMinutes = 300,
        completedTaskCount = 1,
        totalTaskCount = 4,
        streakDays = 6,
        pomodoroCount = 2,
        emotionTrend = store.emotionLogs.value.sortedBy(EmotionLog::at),
    )

    val onboarding = OnboardingUiState(
        api = store.settings.value.api.copy(apiKey = "demo-key"),
        personas = store.personas.value,
        selectedPersonaId = activePersona.id,
        rootGranted = true,
        notificationAccessGranted = true,
        profile = store.settings.value.studyProfile,
    )
    val chat = ChatUiState(activePersona, store.messages.value)
    val messages = MessageUiState(
        plan = store.plans.value.first(),
        tasks = store.tasks.value.sortedBy(TaskItem::order),
        aiMessages = store.messages.value.filter { it.role == MessageRole.ASSISTANT },
        stats = stats,
        activeSession = store.sessions.value.first(),
    )
    val contacts = ContactsUiState(store.personas.value, activePersona.id)
    val persona = PersonaDetailUiState(
        persona = activePersona,
        personaState = store.personaStates.value[activePersona.id],
        memories = store.memories.value,
        diaryEntries = store.diaryEntries.value,
        dreams = store.dreams.value,
        stats = stats,
        reviews = store.reviews.value,
        pendingExpressionRules = store.expressionRules.value.filter { it.state == ExpressionRuleState.PENDING },
    )
    val settings = SettingsUiState(
        settings = store.settings.value.copy(api = store.settings.value.api.copy(apiKey = "demo-key")),
        permissions = PermissionUiState(true, true, true),
    )
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun OnboardingApiPreview() = PreviewFrame { OnboardingScreen(PreviewData.onboarding) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun OnboardingPersonaPreview() = PreviewFrame { OnboardingScreen(PreviewData.onboarding.copy(step = 1)) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun OnboardingPermissionsPreview() = PreviewFrame { OnboardingScreen(PreviewData.onboarding.copy(step = 2)) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun OnboardingProfilePreview() = PreviewFrame { OnboardingScreen(PreviewData.onboarding.copy(step = 3)) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatPreview() = PreviewFrame { ChatScreen(PreviewData.chat, draft = "今天先完成一轮数学复习", onDraftChange = {}, onSend = {}) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MessagesPreview() = PreviewFrame { MessageScreen(PreviewData.messages) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ContactsPreview() = PreviewFrame { ContactsScreen(PreviewData.contacts) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaProfilePreview() = PreviewFrame { PersonaDetailScreen(PreviewData.persona, PersonaTab.PROFILE) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaMemoryPreview() = PreviewFrame { PersonaDetailScreen(PreviewData.persona, PersonaTab.MEMORY) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaDiaryPreview() = PreviewFrame { PersonaDetailScreen(PreviewData.persona, PersonaTab.DIARY) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaStatsPreview() = PreviewFrame { PersonaDetailScreen(PreviewData.persona, PersonaTab.STATS) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun SettingsPreview() = PreviewFrame { SettingsScreen(PreviewData.settings) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AppNavigationPreview() = PreviewFrame { PeixueApp(PreviewData.container.repositories) }

@Composable
private fun PreviewFrame(content: @Composable () -> Unit) {
    PeixueTheme { Surface { content() } }
}
