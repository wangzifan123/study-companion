package com.yanwenzi.peixue.domain.model

/** 深色模式偏好：跟随系统 / 强制浅色 / 强制深色。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 四套配色主题的稳定持久化 id；未知值统一回退到蓝色。 */
object AppearanceThemeIds {
    const val BLUE = "blue"
    const val PURPLE = "purple"
    const val GREEN = "green"
    const val ORANGE = "orange"

    val ALL: List<String> = listOf(BLUE, PURPLE, GREEN, ORANGE)

    fun normalize(raw: String?): String = raw?.takeIf { it in ALL } ?: BLUE
}

/**
 * 外观设置：深色模式、配色主题与动态颜色。
 * 默认跟随系统、品牌蓝、开启动态颜色（Android 12 以下自动退回静态色板）。
 */
data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeId: String = AppearanceThemeIds.BLUE,
    val dynamicColor: Boolean = true,
)
