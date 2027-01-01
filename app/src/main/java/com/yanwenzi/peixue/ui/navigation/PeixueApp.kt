package com.yanwenzi.peixue.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.components.MainBottomBar
import com.yanwenzi.peixue.ui.screens.ChatRoute
import com.yanwenzi.peixue.ui.screens.ContactsRoute
import com.yanwenzi.peixue.ui.screens.CustomPersonaRoute
import com.yanwenzi.peixue.ui.screens.MessageRoute
import com.yanwenzi.peixue.ui.screens.OnboardingRoute
import com.yanwenzi.peixue.ui.screens.PersonaDetailRoute
import com.yanwenzi.peixue.ui.screens.SettingsRoute
import com.yanwenzi.peixue.ui.system.PermissionInspector
import com.yanwenzi.peixue.ui.viewmodel.ChatViewModel
import com.yanwenzi.peixue.ui.viewmodel.ContactsViewModel
import com.yanwenzi.peixue.ui.viewmodel.CustomPersonaViewModel
import com.yanwenzi.peixue.ui.viewmodel.MessageViewModel
import com.yanwenzi.peixue.ui.viewmodel.OnboardingViewModel
import com.yanwenzi.peixue.ui.viewmodel.PeixueViewModelFactory
import com.yanwenzi.peixue.ui.viewmodel.PersonaDetailViewModel
import com.yanwenzi.peixue.ui.viewmodel.SettingsViewModel

/**
 * 导航壳（F1）：底部 4 tab（聊天 / 消息 / 联系人 / 设置）+ 角色页 4 tab + 首次启动 + 自定义人格。
 * 底部栏只在主 tab 显示；角色页、引导页和自定义人格页是全屏页。
 */
@Composable
fun PeixueApp(repositories: AppRepositories) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val permissionInspector = remember { PermissionInspector(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    // 首次读到的值是 null：避免用默认值（未完成引导）误跳到引导页。
    val settings by repositories.settings.observeSettings()
        .collectAsStateWithLifecycle(initialValue = null)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentTab = MainTab.entries.firstOrNull { it.route == currentRoute }

    LaunchedEffect(settings?.onboarding?.completed, currentRoute) {
        val completed = settings?.onboarding?.completed ?: return@LaunchedEffect
        if (!completed && currentRoute != null && currentRoute != AppRoute.Onboarding.route) {
            navController.navigate(AppRoute.Onboarding.route) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        bottomBar = {
            currentTab?.let { tab -> MainBottomBar(tab) { selected -> navController.navigateMainTab(selected) } }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = AppRoute.Chat.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(AppRoute.Chat.route) {
                val factory = remember(repositories) { PeixueViewModelFactory(repositories, permissionInspector) }
                val viewModel: ChatViewModel = viewModel(factory = factory)
                ChatRoute(
                    viewModel = viewModel,
                    onBack = { navController.navigateMainTab(MainTab.MESSAGES) },
                    onOpenPersona = { personaId -> navController.navigate(AppRoute.persona(personaId)) },
                    snackbarHostState = snackbarHostState,
                )
            }
            composable(AppRoute.Messages.route) {
                val factory = remember(repositories) { PeixueViewModelFactory(repositories, permissionInspector) }
                val viewModel: MessageViewModel = viewModel(factory = factory)
                MessageRoute(
                    viewModel = viewModel,
                    onOpenChat = { navController.navigateMainTab(MainTab.CHAT) },
                    snackbarHostState = snackbarHostState,
                )
            }
            composable(AppRoute.Contacts.route) {
                val factory = remember(repositories) { PeixueViewModelFactory(repositories, permissionInspector) }
                val viewModel: ContactsViewModel = viewModel(factory = factory)
                ContactsRoute(
                    viewModel = viewModel,
                    onOpenPersona = { personaId -> navController.navigate(AppRoute.persona(personaId)) },
                    onCreateCustom = { navController.navigate(CUSTOM_PERSONA_NEW_ROUTE) },
                    onEditCustom = { personaId -> navController.navigate(AppRoute.customPersonaEdit(personaId)) },
                    snackbarHostState = snackbarHostState,
                )
            }
            composable(AppRoute.Settings.route) {
                val factory = remember(repositories) { PeixueViewModelFactory(repositories, permissionInspector) }
                val viewModel: SettingsViewModel = viewModel(factory = factory)
                SettingsRoute(
                    viewModel = viewModel,
                    onOpenPersonaManagement = { navController.navigateMainTab(MainTab.CONTACTS) },
                    onOpenOnboarding = { navController.navigate(AppRoute.Onboarding.route) },
                    snackbarHostState = snackbarHostState,
                )
            }
            composable(AppRoute.Onboarding.route) {
                val factory = remember(repositories) { PeixueViewModelFactory(repositories, permissionInspector) }
                val viewModel: OnboardingViewModel = viewModel(factory = factory)
                OnboardingRoute(
                    viewModel = viewModel,
                    onDone = {
                        navController.navigate(AppRoute.Chat.route) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onCreateCustomPersona = { navController.navigate(CUSTOM_PERSONA_NEW_ROUTE) },
                    snackbarHostState = snackbarHostState,
                )
            }
            composable(PERSONA_DETAIL_ROUTE) { entry ->
                val personaId = entry.arguments?.getString("personaId").orEmpty()
                val tab = PersonaTab.fromRoute(entry.arguments?.getString("tab"))
                val factory = remember(repositories, personaId) {
                    PeixueViewModelFactory(repositories, permissionInspector, personaId = personaId)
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
                )
            }
            composable(CUSTOM_PERSONA_NEW_ROUTE) {
                val factory = remember(repositories) { PeixueViewModelFactory(repositories, permissionInspector) }
                val viewModel: CustomPersonaViewModel = viewModel(factory = factory)
                CustomPersonaRoute(
                    viewModel = viewModel,
                    onSaved = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(CUSTOM_PERSONA_EDIT_ROUTE) { entry ->
                val personaId = entry.arguments?.getString("personaId").orEmpty()
                val factory = remember(repositories, personaId) {
                    PeixueViewModelFactory(repositories, permissionInspector, draftPersonaId = personaId)
                }
                val viewModel: CustomPersonaViewModel = viewModel(key = "custom-$personaId", factory = factory)
                CustomPersonaRoute(
                    viewModel = viewModel,
                    onSaved = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

private fun NavHostController.navigateMainTab(tab: MainTab) {
    navigate(tab.route) {
        popUpTo(AppRoute.Chat.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
