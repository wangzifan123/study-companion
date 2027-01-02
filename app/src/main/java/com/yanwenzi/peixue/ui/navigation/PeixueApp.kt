package com.yanwenzi.peixue.ui.navigation

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yanwenzi.peixue.domain.model.Persona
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
import kotlinx.coroutines.launch

/**
 * 导航壳（F1）：主界面是 NavHost 里的一个入口，内部用 HorizontalPager 承载
 * 4 个主页面（消息 / 今日 / 联系人 / 设置），支持手指左右滑动切换；
 * 聊天页、角色页、模型设置、自定义人格、引导页等仍是独立全屏路由，仅主界面显示底栏。
 */
@Composable
fun PeixueApp(repositories: AppRepositories) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val permissionInspector = remember { PermissionInspector(context) }
    val providerStore = remember { DataStoreProviderStore(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { MainTab.entries.size })
    // 联系人长按「编辑信息」时把已加载的人格随手带上，编辑页首帧即可直接出表单。
    var editingPersona by remember { mutableStateOf<Persona?>(null) }
    val canReturnToFirstTab by remember { derivedStateOf { pagerState.currentPage != 0 } }

    // 首次读到的值是 null：避免用默认值（未完成引导）误跳到引导页。
    val settings by repositories.settings.observeSettings()
        .collectAsStateWithLifecycle(initialValue = null)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val onMainRoute = currentRoute == AppRoute.Main.route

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
        AppRoute.Main.route
    }

    Scaffold(
        bottomBar = {
            if (onMainRoute) {
                MainBottomBar(
                    position = {
                        mainTabIndicatorPosition(
                            currentPage = pagerState.currentPage,
                            currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                        )
                    },
                    onSelect = { index ->
                        if (shouldSwitchMainTab(pagerState.currentPage, index)) {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = index,
                                    animationSpec = tween(
                                        durationMillis = MAIN_TAB_SWITCH_DURATION_MS,
                                        easing = FastOutSlowInEasing,
                                    ),
                                )
                            }
                        }
                    },
                )
            }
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
                    route = AppRoute.Main.route,
                    // 去聊天页时主界面向左退让 1/5；其它子页保持原来的淡出。
                    exitTransition = {
                        if (targetState.destination.route == AppRoute.Chat.route) {
                            slideOutHorizontally(
                                tween(CHAT_PUSH_DURATION_MS, easing = FastOutSlowInEasing),
                            ) { -mainBackdropShift(it) } + fadeOut(tween(160))
                        } else {
                            fadeOut(tween(110))
                        }
                    },
                    // 从聊天页返回时主界面从左侧 1/5 回位，而不是只淡入。
                    popEnterTransition = {
                        if (initialState.destination.route == AppRoute.Chat.route) {
                            slideInHorizontally(
                                tween(CHAT_PUSH_DURATION_MS, easing = FastOutSlowInEasing),
                            ) { -mainBackdropShift(it) } + fadeIn(tween(160))
                        } else {
                            fadeIn(tween(140))
                        }
                    },
                ) {
                    val factory = remember(repositories) {
                        PeixueViewModelFactory(repositories, permissionInspector, providerStore = providerStore)
                    }
                    // ViewModel 挂在主界面这个 NavBackStackEntry 上：页面滑走/去子页再回来都不重建。
                    val conversationsViewModel: ConversationListViewModel = viewModel(factory = factory)
                    val messageViewModel: MessageViewModel = viewModel(factory = factory)
                    val contactsViewModel: ContactsViewModel = viewModel(factory = factory)
                    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)

                    // 系统返回键：不在第 0 页（消息）时先回第 0 页，第 0 页才退出应用。
                    BackHandler(enabled = canReturnToFirstTab) {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = 0,
                                animationSpec = tween(
                                    durationMillis = MAIN_TAB_SWITCH_DURATION_MS,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                        }
                    }

                    // 4 个主页面全部预组合（beyondViewportPageCount = 3），点击跨页不临时组合目标页。
                    // 只应用顶部 inset：页面内容延伸到底部，从浮空的底栏浮岛下方滚过。
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                        beyondViewportPageCount = MAIN_TAB_PRECOMPOSE_PAGES,
                        key = { page -> MainTab.entries[page].route },
                    ) { page ->
                        when (MainTab.entries[page]) {
                            MainTab.MESSAGES -> ConversationListRoute(
                                viewModel = conversationsViewModel,
                                onOpenChat = { navController.openChat() },
                                onMessageClick = { navController.openChat() },
                                snackbarHostState = snackbarHostState,
                                modifier = Modifier.fillMaxSize(),
                            )

                            MainTab.TODAY -> MessageRoute(
                                viewModel = messageViewModel,
                                onOpenChat = { navController.openChat() },
                                snackbarHostState = snackbarHostState,
                                modifier = Modifier.fillMaxSize(),
                            )

                            MainTab.CONTACTS -> ContactsRoute(
                                viewModel = contactsViewModel,
                                onOpenPersona = { personaId -> navController.navigate(AppRoute.persona(personaId)) },
                                onCreateCustom = { navController.navigate(CUSTOM_PERSONA_NEW_ROUTE) },
                                onEditCustom = { personaId ->
                                    editingPersona = contactsViewModel.state.value.personas
                                        .firstOrNull { it.id == personaId }
                                    navController.navigate(AppRoute.customPersonaEdit(personaId))
                                },
                                snackbarHostState = snackbarHostState,
                                modifier = Modifier.fillMaxSize(),
                            )

                            MainTab.SETTINGS -> SettingsRoute(
                                viewModel = settingsViewModel,
                                onOpenModelSettings = { navController.navigate(MODEL_SETTINGS_ROUTE) },
                                onOpenOnboarding = { navController.navigate(AppRoute.Onboarding.route) },
                                snackbarHostState = snackbarHostState,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
                composable(
                    route = AppRoute.Chat.route,
                    // QQ 式整页推入：聊天页从右侧整页滑入，退出时整页向右滑回。
                    enterTransition = {
                        slideInHorizontally(
                            tween(CHAT_PUSH_DURATION_MS, easing = FastOutSlowInEasing),
                        ) { it } + fadeIn(tween(160))
                    },
                    popExitTransition = {
                        slideOutHorizontally(
                            tween(CHAT_POP_DURATION_MS, easing = FastOutSlowInEasing),
                        ) { it } + fadeOut(tween(120))
                    },
                ) {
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
                            scope.launch { pagerState.scrollToPage(0) }
                            navController.navigate(AppRoute.Main.route) {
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
                    val initialPersona = editingPersona?.takeIf { it.id == personaId }
                    val factory = remember(repositories, personaId, initialPersona) {
                        PeixueViewModelFactory(
                            repositories,
                            permissionInspector,
                            providerStore = providerStore,
                            draftPersonaId = personaId,
                            draftPersona = initialPersona,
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

private fun NavHostController.openChat() {
    navigate(AppRoute.Chat.route) { launchSingleTop = true }
}
