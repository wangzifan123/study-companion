package com.yanwenzi.peixue.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.ui.graphics.vector.ImageVector

const val PERSONA_DETAIL_ROUTE = "persona/{personaId}/{tab}"
const val CUSTOM_PERSONA_NEW_ROUTE = "custom-persona"
const val CUSTOM_PERSONA_EDIT_ROUTE = "custom-persona/{personaId}"
const val MODEL_SETTINGS_ROUTE = "model-settings"

sealed class AppRoute(val route: String) {
    data object Onboarding : AppRoute("onboarding")
    data object Chat : AppRoute("chat")
    data object Messages : AppRoute(MainTab.MESSAGES.route)
    data object Today : AppRoute(MainTab.TODAY.route)
    data object Contacts : AppRoute(MainTab.CONTACTS.route)
    data object Settings : AppRoute(MainTab.SETTINGS.route)

    companion object {
        fun persona(personaId: String, tab: PersonaTab = PersonaTab.PROFILE) = "persona/$personaId/${tab.route}"
        fun customPersonaEdit(personaId: String) = "custom-persona/$personaId"
    }
}

enum class MainTab(val route: String, val label: String, val icon: ImageVector) {
    MESSAGES("messages", "消息", Icons.AutoMirrored.Filled.Message),
    TODAY("today", "今日", Icons.Filled.Today),
    CONTACTS("contacts", "联系人", Icons.Filled.Contacts),
    SETTINGS("settings", "设置", Icons.Filled.Settings),
}

/** 路由对应的主 tab 序号（按显示顺序）；不是主 tab 返回 -1。 */
fun mainTabIndex(route: String?): Int = MainTab.entries.indexOfFirst { it.route == route }

/**
 * 主 tab 切换动画时长（毫秒），随跨度变长：
 * 相邻 1 格 220ms、跨两格 280ms、跨三格 340ms（距离再大也按 340ms）。
 */
fun mainTabTransitionDurationMillis(fromIndex: Int, toIndex: Int): Int {
    if (fromIndex < 0 || toIndex < 0) return 220
    return when (kotlin.math.abs(toIndex - fromIndex)) {
        0, 1 -> 220
        2 -> 280
        else -> 340
    }
}

enum class PersonaTab(val route: String, val label: String) {
    PROFILE("profile", "资料"),
    MEMORY("memory", "记忆"),
    DIARY("diary", "日记"),
    STATS("stats", "统计"),
    ;

    companion object {
        fun fromRoute(route: String?): PersonaTab = entries.firstOrNull { it.route == route } ?: PROFILE
    }
}
