package com.yanwenzi.peixue.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.components.MainBottomBar
import com.yanwenzi.peixue.ui.screens.ChatRoute
import com.yanwenzi.peixue.ui.screens.ContactsRoute
import com.yanwenzi.peixue.ui.screens.ConversationListRoute
import com.yanwenzi.peixue.ui.screens.CustomPersonaRoute
import com.yanwenzi.peixue.ui.screens.MessageRoute
import com.yanwenzi.peixue.ui.screens.ModelProvidersRoute
import com.yanwenzi.peixue.ui.screens.OnboardingRoute
import com.yanwenzi.peixue.ui.screens.PersonaDetailRoute
import com.yanwenzi.peixue.ui.screens.SettingsRoute
import com.yanwenzi.peixue.ui.system.DataStoreProviderStore
import com.yanwenzi.peixue.ui.system.PermissionInspector
import com.yanwenzi.peixue.ui.viewmodel.ChatViewModel
import com.yanwenzi.peixue.ui.viewmodel.ContactsViewModel
import com.yanwenzi.peixue.ui.viewmodel.ConversationListViewModel
import com.yanwenzi.peixue.ui.viewmodel.CustomPersonaViewModel
import com.yanwenzi.peixue.ui.viewmodel.MessageViewModel
import com.yanwenzi.peixue.ui.viewmodel.ModelSettingsViewModel
import com.yanwenzi.peixue.ui.viewmodel.OnboardingViewModel
import com.yanwenzi.peixue.ui.viewmodel.PeixueViewModelFactory
import com.yanwenzi.peixue.ui.viewmodel.PersonaDetailViewModel
import com.yanwenzi.peixue.ui.viewmodel.SettingsViewModel

/**
 * 导航壳（F1）：底部 4 tab（消息 / 今日 / 联系人 / 设置）。
 * 底部栏只在主 tab 显示；聊天页（从「消息」点头像进入）、模型设置、角色页、引导页和自定义人格页都是全屏页。
 */
@Composable
fun PeixueApp(repositories: AppRepositories) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val permissionInspector = remember { PermissionInspector(context) }
    val providerStore = remember { DataStoreProviderStore(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    // 首次读到的值是 null：避免用默认值（未完成引导）误跳到引导页。
    val settings by repositories.settings.observeSettings()
        .collectAsStateWithLifecycle(initialValue = null)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentTab = MainTab.entries.firstOrNull { it.route == currentRoute }

    // 设置还没读出来时不渲染 NavHost，只铺一层背景色占位，避免冷启动先闪一帧主界面。
    if (settings == null) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )
        return
    }

    val startRoute = if (settings?.onboarding?.completed == false) {
        AppRoute.Onboarding.route
    } else {
        AppRoute.Messages.route
    }

    Scaffold(
        bottomBar = {
            currentTab?.let { tab -> MainBottomBar(tab) { selected -> navController.navigateMainTab(selected) } }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val tabModifier = Modifier.padding(padding)
        // 聊天页自己处理底部（键盘 / 导航栏），这里只让出状态栏，避免输入框被顶出屏幕。
        val chatModifier = Modifier.padding(top = padding.calculateTopPadding())

        key(startRoute) {
            NavHost(
                navController = navController,
                startDestination = startRoute,
                enterTransition = {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(160))
                },
                exitTransition = { fadeOut(tween(110)) },
                popEnterTransition = { fadeIn(tween(140)) },
                popExitTransition = {
                    slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { it / 5 } + fadeOut(tween(120))
                },
            ) {
                composable(
                    AppRoute.Messages.route,
                    enterTransition = { mainTabEnterTransition() },
                    exitTransition = { mainTabExitTransition() },
                ) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: ConversationListViewModel = viewModel(factory = factory)
                    ConversationListRoute(
                        viewModel = viewModel,
                        onOpenChat = { navController.openChat() },
                        snackbarHostState = snackbarHostState,
                        modifier = tabModifier,
                    )
                }
                composable(
                    AppRoute.Today.route,
                    enterTransition = { mainTabEnterTransition() },
                    exitTransition = { mainTabExitTransition() },
                ) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: MessageViewModel = viewModel(factory = factory)
                    MessageRoute(
                        viewModel = viewModel,
                        onOpenChat = { navController.openChat() },
                        snackbarHostState = snackbarHostState,
                        modifier = tabModifier,
                    )
                }
                composable(
                    AppRoute.Contacts.route,
                    enterTransition = { mainTabEnterTransition() },
                    exitTransition = { mainTabExitTransition() },
                ) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: ContactsViewModel = viewModel(factory = factory)
                    ContactsRoute(
                        viewModel = viewModel,
                        onOpenPersona = { personaId -> navController.navigate(AppRoute.persona(personaId)) },
                        onCreateCustom = { navController.navigate(CUSTOM_PERSONA_NEW_ROUTE) },
                        onEditCustom = { personaId -> navController.navigate(AppRoute.customPersonaEdit(personaId)) },
                        snackbarHostState = snackbarHostState,
                        modifier = tabModifier,
                    )
                }
                composable(
                    AppRoute.Settings.route,
                    enterTransition = { mainTabEnterTransition() },
                    exitTransition = { mainTabExitTransition() },
                ) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: SettingsViewModel = viewModel(factory = factory)
                    SettingsRoute(
                        viewModel = viewModel,
                        onOpenModelSettings = { navController.navigate(MODEL_SETTINGS_ROUTE) },
                        onOpenOnboarding = { navController.navigate(AppRoute.Onboarding.route) },
                        snackbarHostState = snackbarHostState,
                        modifier = tabModifier,
                    )
                }
                composable(AppRoute.Chat.route) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: ChatViewModel = viewModel(factory = factory)
                    ChatRoute(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenPersona = { personaId -> navController.navigate(AppRoute.persona(personaId)) },
                        snackbarHostState = snackbarHostState,
                        modifier = chatModifier,
                    )
                }
                composable(MODEL_SETTINGS_ROUTE) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: ModelSettingsViewModel = viewModel(factory = factory)
                    ModelProvidersRoute(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        snackbarHostState = snackbarHostState,
                        modifier = tabModifier,
                    )
                }
                composable(AppRoute.Onboarding.route) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: OnboardingViewModel = viewModel(factory = factory)
                    OnboardingRoute(
                        viewModel = viewModel,
                        onDone = {
                            navController.navigate(AppRoute.Messages.route) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onCreateCustomPersona = { navController.navigate(CUSTOM_PERSONA_NEW_ROUTE) },
                        snackbarHostState = snackbarHostState,
                        modifier = tabModifier,
                        onExit = { navController.popBackStack() },
                    )
                }
                composable(PERSONA_DETAIL_ROUTE) { entry ->
                    val personaId = entry.arguments?.getString("personaId").orEmpty()
                    val tab = PersonaTab.fromRoute(entry.arguments?.getString("tab"))
                    val factory = remember(repositories, personaId) {
                        PeixueViewModelFactory(
                            repositories,
                            permissionInspector,
                            providerStore = providerStore,
                            personaId = personaId,
                        )
                    }
                    val viewModel: PersonaDetailViewModel = viewModel(key = "persona-$personaId", factory = factory)
                    PersonaDetailRoute(
                        viewModel = viewModel,
                        tab = tab,
                        onTabChange = { selected ->
                            navController.navigate(AppRoute.persona(personaId, selected)) { launchSingleTop = true }
                        },
                        onBack = { navController.popBackStack() },
                        snackbarHostState = snackbarHostState,
                        modifier = tabModifier,
                    )
                }
                composable(CUSTOM_PERSONA_NEW_ROUTE) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    val viewModel: CustomPersonaViewModel = viewModel(factory = factory)
                    CustomPersonaRoute(
                        viewModel = viewModel,
                        onSaved = { navController.popBackStack() },
                        onBack = { navController.popBackStack() },
                        modifier = tabModifier,
                    )
                }
                composable(CUSTOM_PERSONA_EDIT_ROUTE) { entry ->
                    val personaId = entry.arguments?.getString("personaId").orEmpty()
                    val factory = remember(repositories, personaId) {
                        PeixueViewModelFactory(
                            repositories,
                            permissionInspector,
                            providerStore = providerStore,
                            draftPersonaId = personaId,
                        )
                    }
                    val viewModel: CustomPersonaViewModel = viewModel(key = "custom-$personaId", factory = factory)
                    CustomPersonaRoute(
                        viewModel = viewModel,
                        onSaved = { navController.popBackStack() },
                        onBack = { navController.popBackStack() },
                        modifier = tabModifier,
                    )
                }
            }
        }
    }
}

/**
 * 主 tab 横向滑动方向与时长：
 * 往右 tab（目标序号更大）= 新页从左滑入、旧页向右退出；往左反向。
 * 时长按跨度：1 格 220ms、2 格 280ms、3 格 340ms，叠加淡入淡出。
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.mainTabEnterTransition(): EnterTransition {
    val from = mainTabIndex(initialState.destination.route)
    val to = mainTabIndex(targetState.destination.route)
    if (from < 0 || to < 0 || from == to) return fadeIn(tween(120))
    val duration = mainTabTransitionDurationMillis(from, to)
    val forward = to > from
    return slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) { width ->
        if (forward) -width else width
    } + fadeIn(tween(duration))
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.mainTabExitTransition(): ExitTransition {
    val from = mainTabIndex(initialState.destination.route)
    val to = mainTabIndex(targetState.destination.route)
    if (from < 0 || to < 0 || from == to) return fadeOut(tween(120))
    val duration = mainTabTransitionDurationMillis(from, to)
    val forward = to > from
    return slideOutHorizontally(tween(duration, easing = FastOutSlowInEasing)) { width ->
        if (forward) width else -width
    } + fadeOut(tween(duration))
}

private fun NavHostController.openChat() {
    navigate(AppRoute.Chat.route) { launchSingleTop = true }
}

private fun NavHostController.navigateMainTab(tab: MainTab) {
    navigate(tab.route) {
        popUpTo(AppRoute.Messages.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
