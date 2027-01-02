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
const val MAIN_ROUTE = "main"

sealed class AppRoute(val route: String) {
    data object Onboarding : AppRoute("onboarding")
    data object Chat : AppRoute("chat")

    /** 主界面（4 个主 tab 放进 HorizontalPager 的唯一入口）。 */
    data object Main : AppRoute(MAIN_ROUTE)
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
 * 底栏选中指示器的连续位置（0..3）：由 HorizontalPager 的
 * currentPage + currentPageOffsetFraction 计算，手指滑动时实时跟手。
 */
fun mainTabIndicatorPosition(currentPage: Int, currentPageOffsetFraction: Float): Float {
    val lastIndex = (MainTab.entries.size - 1).toFloat()
    return (currentPage + currentPageOffsetFraction).coerceIn(0f, lastIndex)
}

/** 人物详情 4 个 tab（资料/记忆/日记/统计）的 pager 连续指示器位置（0..3）。 */
fun personaTabIndicatorPosition(currentPage: Int, currentPageOffsetFraction: Float): Float {
    val lastIndex = (PersonaTab.entries.size - 1).toFloat()
    return (currentPage + currentPageOffsetFraction).coerceIn(0f, lastIndex)
}

/**
 * 某个 tab 在连续位置 [position] 下的选中程度（0..1），
 * 用于图标/文字颜色随手指位置连续插值；位于该 tab 正中时为 1。
 */
fun mainTabSelectionFraction(position: Float, index: Int): Float =
    (1f - kotlin.math.abs(position - index)).coerceIn(0f, 1f)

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
