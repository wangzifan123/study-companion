package com.yanwenzi.peixue.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.data.fake.FakeAppContainer
import com.yanwenzi.peixue.domain.model.Attachment
import com.yanwenzi.peixue.domain.model.EmotionLog
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.domain.model.StudyStats
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.ui.components.CapsuleTopBar
import com.yanwenzi.peixue.ui.components.ChatInputBar
import com.yanwenzi.peixue.ui.components.EmotionCurve
import com.yanwenzi.peixue.ui.components.EmptyState
import com.yanwenzi.peixue.ui.components.MessageBubble
import com.yanwenzi.peixue.ui.components.StatTile
import com.yanwenzi.peixue.ui.components.TaskRow
import com.yanwenzi.peixue.ui.components.WeeklyMinutesChart
import com.yanwenzi.peixue.ui.dialogs.ExpressionReviewDialog
import com.yanwenzi.peixue.ui.navigation.PeixueApp
import com.yanwenzi.peixue.ui.navigation.PersonaTab
import com.yanwenzi.peixue.ui.screens.ChatScreen
import com.yanwenzi.peixue.ui.screens.ContactsScreen
import com.yanwenzi.peixue.ui.screens.ConversationListScreen
import com.yanwenzi.peixue.ui.screens.CustomPersonaScreen
import com.yanwenzi.peixue.ui.screens.MessageScreen
import com.yanwenzi.peixue.ui.screens.ModelProvidersScreen
import com.yanwenzi.peixue.ui.screens.OnboardingScreen
import com.yanwenzi.peixue.ui.screens.PersonaDetailScreen
import com.yanwenzi.peixue.ui.screens.SettingsScreen
import com.yanwenzi.peixue.ui.state.ChatUiState
import com.yanwenzi.peixue.ui.state.ContactsUiState
import com.yanwenzi.peixue.ui.state.ConversationItem
import com.yanwenzi.peixue.ui.state.ConversationUiState
import com.yanwenzi.peixue.ui.state.CustomPersonaUiState
import com.yanwenzi.peixue.ui.state.MessageUiState
import com.yanwenzi.peixue.ui.state.ModelSettingsUiState
import com.yanwenzi.peixue.ui.state.OnboardingUiState
import com.yanwenzi.peixue.ui.state.PermissionUiState
import com.yanwenzi.peixue.ui.state.PersonaDetailUiState
import com.yanwenzi.peixue.ui.state.SettingsUiState
import com.yanwenzi.peixue.ui.system.ApiProvider
import com.yanwenzi.peixue.ui.theme.PeixueTheme
import java.time.Instant
import java.time.LocalDate

/** 预览数据全部来自契约自带的 Fake 仓库，不在界面里写死假数据（F8）。 */
private object PreviewData {
    val container = FakeAppContainer(
        today = LocalDate.of(2027, 1, 1),
        now = Instant.parse("2027-01-01T03:00:00Z"),
    )
    private val store = container.store
    private val activePersona = store.personas.value.first()

    val stats = StudyStats(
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
        postNotificationsGranted = true,
        profile = store.settings.value.studyProfile,
    )

    val chat = ChatUiState(
        activePersona = activePersona,
        messages = store.messages.value,
        visionModelConfigured = true,
    )

    val chatWithAttachment = chat.copy(
        pendingAttachments = listOf(
            Attachment.TextFile(
                id = "att-1",
                displayName = "错题整理.md",
                mimeType = "text/markdown",
                contentUri = "content://demo/1",
                text = "# 错题\n1. 符号漏看",
            ),
        ),
        unsupportedVision = true,
    )

    val messages = MessageUiState(
        plan = store.plans.value.firstOrNull(),
        tasks = store.tasks.value.sortedBy(TaskItem::order),
        aiMessages = store.messages.value.filter { it.role == MessageRole.ASSISTANT },
        stats = stats,
        activeSession = store.sessions.value.firstOrNull(),
        todayRecords = store.pomodoroRecords.value,
    )

    val contacts = ContactsUiState(
        personas = store.personas.value,
        activePersonaId = activePersona.id,
        personaStates = store.personaStates.value,
    )

    val persona = PersonaDetailUiState(
        persona = activePersona,
        personaState = store.personaStates.value[activePersona.id],
        memories = store.memories.value,
        diaryEntries = store.diaryEntries.value,
        dreams = store.dreams.value,
        emotionLogs = store.emotionLogs.value,
        stats = stats,
        reviews = store.reviews.value,
        pendingExpressionRules = store.expressionRules.value.filter { it.state == ExpressionRuleState.PENDING },
        expressionRules = store.expressionRules.value,
        expressionRuns = store.expressionRuns.value,
        pomodoroRecords = store.pomodoroRecords.value,
    )

    val settings = SettingsUiState(
        settings = store.settings.value.copy(api = store.settings.value.api.copy(apiKey = "demo-key")),
        permissions = PermissionUiState(
            rootGranted = true,
            notificationAccessGranted = false,
            postNotificationsGranted = true,
        ),
        lastSyncAt = store.now.toEpochMilli(),
    )

    val customPersona = CustomPersonaUiState(
        step = 0,
        draft = activePersona.copy(id = "persona-custom", name = "阿栀", isPreset = false),
        presets = store.personas.value.filter { it.isPreset },
    )

    val conversations = ConversationUiState(
        conversations = store.personas.value.map { persona ->
            ConversationItem(
                persona = persona,
                lastMessage = store.messages.value.lastOrNull { it.personaId == persona.id },
                isActive = persona.id == activePersona.id,
            )
        },
        aiMessages = store.messages.value
            .filter { it.role == MessageRole.ASSISTANT }
            .sortedByDescending { it.createdAt },
    )

    val modelSettings = ModelSettingsUiState(
        providers = listOf(
            ApiProvider(
                id = "deepseek",
                name = "DeepSeek",
                baseUrl = "https://api.deepseek.com/v1",
                apiKey = "demo-key",
                models = listOf("deepseek-chat", "deepseek-reasoner"),
                model = "deepseek-chat",
            ),
            ApiProvider(
                id = "ollama",
                name = "本机 Ollama",
                baseUrl = "http://127.0.0.1:11434/v1",
                models = listOf("qwen2.5:7b"),
                model = "qwen2.5:7b",
            ),
        ),
        activeId = "deepseek",
    )

    val pendingRule = store.expressionRules.value.first { it.state == ExpressionRuleState.PENDING }
    val pendingTask = store.tasks.value.first { it.status == TaskStatus.TODO }
    val firstMessage = store.messages.value.first()
}

@Composable
private fun PreviewFrame(content: @Composable () -> Unit) {
    PeixueTheme(dynamicColor = false) { Surface { content() } }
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
fun ChatPreview() = PreviewFrame { ChatScreen(state = PreviewData.chat, draft = "今天先完成一轮数学复习") }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatWithAttachmentPreview() = PreviewFrame {
    ChatScreen(state = PreviewData.chatWithAttachment, draft = "")
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MessagesPreview() = PreviewFrame { MessageScreen(PreviewData.messages) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ContactsPreview() = PreviewFrame { ContactsScreen(PreviewData.contacts) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaProfilePreview() = PreviewFrame {
    PersonaDetailScreen(state = PreviewData.persona, tab = PersonaTab.PROFILE)
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaMemoryPreview() = PreviewFrame {
    PersonaDetailScreen(state = PreviewData.persona, tab = PersonaTab.MEMORY)
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaDiaryPreview() = PreviewFrame {
    PersonaDetailScreen(state = PreviewData.persona, tab = PersonaTab.DIARY)
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun PersonaStatsPreview() = PreviewFrame {
    PersonaDetailScreen(state = PreviewData.persona, tab = PersonaTab.STATS)
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun SettingsPreview() = PreviewFrame { SettingsScreen(PreviewData.settings) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ConversationListPreview() = PreviewFrame { ConversationListScreen(PreviewData.conversations) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelProvidersPreview() = PreviewFrame { ModelProvidersScreen(PreviewData.modelSettings) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CustomPersonaQuestionnairePreview() = PreviewFrame { CustomPersonaScreen(PreviewData.customPersona) }

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CustomPersonaRehearsalPreview() = PreviewFrame {
    CustomPersonaScreen(PreviewData.customPersona.copy(step = 1))
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CustomPersonaComparisonPreview() = PreviewFrame {
    CustomPersonaScreen(PreviewData.customPersona.copy(step = 2))
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ExpressionReviewDialogPreview() = PreviewFrame {
    ExpressionReviewDialog(PreviewData.pendingRule, onDismiss = {}, onAction = { _, _ -> })
}

@Preview(showBackground = true, widthDp = 411, heightDp = 420)
@Composable
fun ChatComponentsPreview() = PreviewFrame {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(16.dp),
    ) {
        CapsuleTopBar(PreviewData.chat.activePersona, "全局聊天记录", onBack = {}, onAvatarClick = {})
        MessageBubble(PreviewData.firstMessage)
        ChatInputBar(
            draft = "今天先做数学",
            onDraftChange = {},
            attachments = emptyList(),
            onRemoveAttachment = {},
            onSend = {},
            onOpenAttachmentMenu = {},
            onVoiceClick = {},
            isSending = false,
            placeholder = "说点什么",
        )
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 420)
@Composable
fun TaskAndStateComponentsPreview() = PreviewFrame {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(16.dp),
    ) {
        TaskRow(PreviewData.pendingTask, onToggle = {})
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("今日", "70 分钟", Modifier.weight(1f), highlighted = true)
            StatTile("连续", "6 天", Modifier.weight(1f))
        }
        EmptyState(Icons.Filled.Forum, "还没有对话", "说点什么吧")
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 420)
@Composable
fun ChartsPreview() = PreviewFrame {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(16.dp),
    ) {
        WeeklyMinutesChart(PreviewData.persona.pomodoroRecords, PreviewData.stats.date)
        EmotionCurve(PreviewData.persona.emotionLogs)
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AppNavigationPreview() = PreviewFrame { PeixueApp(PreviewData.container.repositories) }
