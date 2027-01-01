package com.yanwenzi.peixue.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.components.MainBottomBar
import com.yanwenzi.peixue.ui.screens.*
import com.yanwenzi.peixue.ui.state.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun PeixueApp(repositories: AppRepositories) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }

    val settings by repositories.settings.observeSettings().collectAsStateWithLifecycle(
        initialValue = AppSettings(onboarding = OnboardingProgress(completed = true)),
    )
    val personas by repositories.persona.observePersonas().collectAsStateWithLifecycle(initialValue = emptyList())
    val activePersona by repositories.persona.observeActivePersona().collectAsStateWithLifecycle(initialValue = null)
    val messages by repositories.chat.observeMessages().collectAsStateWithLifecycle(initialValue = emptyList())
    val plans by remember { repositories.plan.observePlans(today) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val tasks by remember { repositories.task.observeTasksForDate(today) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val stats by remember { repositories.stats.observeStats(today) }.collectAsStateWithLifecycle(initialValue = null)
    val sessions by remember {
        repositories.pomodoro.observeSessions(Instant.EPOCH, Instant.now().plus(1, ChronoUnit.DAYS))
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var draft by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf<String?>(null) }
    var lastSyncAt by remember { mutableStateOf<Long?>(null) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = MainTab.entries.firstOrNull { it.route == backStackEntry?.destination?.route }

    LaunchedEffect(settings.onboarding.completed) {
        if (!settings.onboarding.completed && backStackEntry?.destination?.route != AppRoute.Onboarding.route) {
            navController.navigate(AppRoute.Onboarding.route) { launchSingleTop = true }
        }
    }

    Scaffold(
        bottomBar = {
            currentTab?.let { tab ->
                MainBottomBar(tab) { selected -> navController.navigateMainTab(selected) }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = AppRoute.Chat.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(AppRoute.Chat.route) {
                ChatScreen(
                    state = ChatUiState(activePersona, messages, sending, errorMessage = chatError),
                    draft = draft,
                    onDraftChange = { draft = it },
                    onSend = {
                        val text = draft.trim()
                        if (text.isNotEmpty() && !sending) {
                            scope.launch {
                                sending = true
                                chatError = null
                                try {
                                    repositories.chat.sendMessage(SendMessageRequest(text)).collect { }
                                    draft = ""
                                } catch (error: Exception) {
                                    chatError = error.message ?: "发送失败"
                                } finally {
                                    sending = false
                                }
                            }
                        }
                    },
                    onAttachmentSelected = { chatError = "$it：Fake 演示入口，真实附件处理将在多模态任务接入。" },
                )
            }
            composable(AppRoute.Messages.route) {
                MessageScreen(
                    state = MessageUiState(
                        plan = plans.firstOrNull(),
                        tasks = tasks,
                        aiMessages = messages.filter { it.role == MessageRole.ASSISTANT }.sortedByDescending(Message::createdAt),
                        stats = stats,
                        activeSession = sessions.firstOrNull { it.endAt == null },
                    ),
                    onTaskToggle = { task ->
                        scope.launch {
                            repositories.task.updateStatus(task.id, if (task.status == TaskStatus.DONE) TaskStatus.TODO else TaskStatus.DONE)
                        }
                    },
                    onTaskSelect = { task -> scope.launch { repositories.task.selectForRound(task.planId, task.id) } },
                    onMessageClick = { navController.navigateMainTab(MainTab.CHAT) },
                    onOverwhelmed = {
                        scope.launch { repositories.chat.sendMessage(SendMessageRequest("我有点学不动了")).collect { } }
                        navController.navigateMainTab(MainTab.CHAT)
                    },
                    onStopToday = {
                        scope.launch {
                            repositories.chat.sendMessage(SendMessageRequest("今天到此为止，请陪我做长复盘", kind = MessageKind.LONG_REVIEW)).collect { }
                        }
                        navController.navigateMainTab(MainTab.CHAT)
                    },
                )
            }
            composable(AppRoute.Contacts.route) {
                ContactsScreen(
                    state = ContactsUiState(personas, settings.activePersonaId),
                    onActivate = { id -> scope.launch { repositories.persona.activatePersona(id) } },
                    onOpenPersona = { id -> navController.navigate(AppRoute.persona(id)) },
                )
            }
            composable(AppRoute.Settings.route) {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = settings,
                        permissions = PermissionUiState(rootGranted = true, notificationAccessGranted = true, postNotificationsGranted = true),
                        lastSyncAt = lastSyncAt,
                    ),
                    onOpenOnboarding = { navController.navigate(AppRoute.Onboarding.route) },
                    onSync = { scope.launch { lastSyncAt = repositories.pomodoro.syncFromTomatoToDo().syncedAt } },
                    onExpressionEnabled = { enabled ->
                        scope.launch {
                            repositories.settings.updateSettings(settings.copy(expression = settings.expression.copy(learningEnabled = enabled)))
                        }
                    },
                )
            }
            composable(AppRoute.Onboarding.route) {
                var onboardingState by remember {
                    mutableStateOf(
                        OnboardingUiState(
                            step = settings.onboarding.currentStep.coerceIn(0, 3),
                            api = settings.api,
                            personas = personas,
                            selectedPersonaId = settings.activePersonaId ?: personas.firstOrNull()?.id,
                            profile = settings.studyProfile,
                        ),
                    )
                }
                OnboardingScreen(
                    state = onboardingState.copy(personas = personas),
                    onStateChange = { newState ->
                        onboardingState = newState
                        scope.launch {
                            repositories.settings.updateOnboarding(OnboardingProgress(newState.step, completed = false))
                        }
                    },
                    onFinish = {
                        scope.launch {
                            repositories.settings.updateSettings(
                                settings.copy(
                                    api = onboardingState.api,
                                    activePersonaId = onboardingState.selectedPersonaId,
                                    studyProfile = onboardingState.profile,
                                    onboarding = OnboardingProgress(3, completed = true),
                                ),
                            )
                            navController.navigate(AppRoute.Chat.route) { popUpTo(0) { inclusive = true } }
                        }
                    },
                )
            }
            composable(PERSONA_DETAIL_ROUTE) { entry ->
                val personaId = entry.arguments?.getString("personaId").orEmpty()
                val tab = PersonaTab.fromRoute(entry.arguments?.getString("tab"))
                PersonaDetailDestination(
                    repositories = repositories,
                    personaId = personaId,
                    personas = personas,
                    tab = tab,
                    stats = stats,
                    onTabChange = { navController.navigate(AppRoute.persona(personaId, it)) { launchSingleTop = true } },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun PersonaDetailDestination(
    repositories: AppRepositories,
    personaId: String,
    personas: List<Persona>,
    tab: PersonaTab,
    stats: StudyStats?,
    onTabChange: (PersonaTab) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val personaState by remember(personaId) { repositories.persona.observePersonaState(personaId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val memories by remember { repositories.memory.observeMemories(MemoryQuery(limit = 100)) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val diaries by remember(personaId) { repositories.diary.observeDiaryEntries(personaId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val dreams by remember(personaId) { repositories.diary.observeDreams(personaId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val reviews by remember { repositories.review.observeReviews() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val pendingRules by remember(personaId) {
        repositories.expression.observeRules(personaId, ExpressionRuleState.PENDING)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val persona = personas.firstOrNull { it.id == personaId }

    PersonaDetailScreen(
        state = PersonaDetailUiState(persona, personaState, memories, diaries, dreams, stats, reviews, pendingRules),
        tab = tab,
        onTabChange = onTabChange,
        onBack = onBack,
        onToggleRelationship = { enabled -> scope.launch { repositories.persona.setRelationshipEnabled(personaId, enabled) } },
        onReviewRule = { id, action -> scope.launch { repositories.expression.reviewRule(id, action) } },
    )
}

private fun NavHostController.navigateMainTab(tab: MainTab) {
    navigate(tab.route) {
        popUpTo(AppRoute.Chat.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
