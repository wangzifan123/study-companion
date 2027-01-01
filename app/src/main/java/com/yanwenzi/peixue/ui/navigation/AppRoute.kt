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
