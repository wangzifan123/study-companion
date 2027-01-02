package com.yanwenzi.peixue.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.yanwenzi.peixue.domain.model.AppearanceThemeIds
import com.yanwenzi.peixue.domain.model.ThemeMode

/** 设置页展示用的配色主题选项（id、中文名、色点示意色）。 */
data class ThemePaletteOption(
    val id: String,
    val label: String,
    val swatchArgb: Long,
)

/** 四套配色主题的展示顺序与色点，与 [AppearanceThemeIds] 保持一致。 */
val AppearancePaletteOptions: List<ThemePaletteOption> = listOf(
    ThemePaletteOption(AppearanceThemeIds.BLUE, "蓝", 0xFF3568D4),
    ThemePaletteOption(AppearanceThemeIds.PURPLE, "紫", 0xFF6C4BC4),
    ThemePaletteOption(AppearanceThemeIds.GREEN, "绿", 0xFF2F7D57),
    ThemePaletteOption(AppearanceThemeIds.ORANGE, "橙", 0xFFB45309),
)

/** 深色模式三选一的展示文案与顺序。 */
val ThemeModeOptions: List<Pair<ThemeMode, String>> = listOf(
    ThemeMode.SYSTEM to "跟随系统",
    ThemeMode.LIGHT to "浅色",
    ThemeMode.DARK to "深色",
)

/** 动态颜色需要 Android 12（API 31）及以上。 */
const val DYNAMIC_COLOR_MIN_SDK: Int = 31

/**
 * 纯函数：根据深色模式偏好和系统当前是否深色，决定最终是否使用深色色板。
 */
fun resolveDarkTheme(mode: ThemeMode, systemInDarkTheme: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemInDarkTheme
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * 纯函数：仅当用户开启动态颜色且系统版本 >= Android 12 时才走壁纸取色。
 */
fun shouldUseDynamicColor(dynamicColorEnabled: Boolean, sdkInt: Int): Boolean =
    dynamicColorEnabled && sdkInt >= DYNAMIC_COLOR_MIN_SDK

/** 纯函数：把任意持久化 id 归一化为四套配色之一，未知值回退到品牌蓝。 */
fun resolveThemeId(themeId: String?): String = AppearanceThemeIds.normalize(themeId)

/**
 * 纯函数：按配色 id 与明暗取对应 ColorScheme；未知 id 回退蓝色。
 * 浅色与深色均按 Material3 的 tonal 关系手写，保证与现有组件观感一致、对比度正常。
 */
fun themeColorScheme(themeId: String?, darkTheme: Boolean): ColorScheme {
    val id = resolveThemeId(themeId)
    return if (darkTheme) darkSchemeFor(id) else lightSchemeFor(id)
}

private fun lightSchemeFor(id: String): ColorScheme = when (id) {
    AppearanceThemeIds.PURPLE -> PurpleLightColors
    AppearanceThemeIds.GREEN -> GreenLightColors
    AppearanceThemeIds.ORANGE -> OrangeLightColors
    else -> BlueLightColors
}

private fun darkSchemeFor(id: String): ColorScheme = when (id) {
    AppearanceThemeIds.PURPLE -> PurpleDarkColors
    AppearanceThemeIds.GREEN -> GreenDarkColors
    AppearanceThemeIds.ORANGE -> OrangeDarkColors
    else -> BlueDarkColors
}

internal val BlueLightColors = lightColorScheme(
    primary = PeixueBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF0B2A6B),
    secondary = Color(0xFF715B9B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEADDFF),
    onSecondaryContainer = Color(0xFF291749),
    tertiary = Color(0xFF9B4057),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD9E1),
    onTertiaryContainer = Color(0xFF3F0017),
    background = Color(0xFFF7F8FC),
    onBackground = Color(0xFF191B20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191B20),
    surfaceVariant = Color(0xFFE1E3EC),
    onSurfaceVariant = Color(0xFF44474F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F4FA),
    surfaceContainer = Color(0xFFECEEF5),
    surfaceContainerHigh = Color(0xFFE6E9F1),
    surfaceContainerHighest = Color(0xFFE0E3EC),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

internal val BlueDarkColors = darkColorScheme(
    primary = PeixueBlueDark,
    onPrimary = Color(0xFF0B2A6B),
    primaryContainer = Color(0xFF1E3F8F),
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Color(0xFFDFBFF7),
    onSecondary = Color(0xFF3F2A5F),
    secondaryContainer = Color(0xFF574177),
    onSecondaryContainer = Color(0xFFEADDFF),
    tertiary = Color(0xFFFFB1C2),
    onTertiary = Color(0xFF5E1129),
    tertiaryContainer = Color(0xFF7B2940),
    onTertiaryContainer = Color(0xFFFFD9E1),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E8),
    surface = Color(0xFF191B20),
    onSurface = Color(0xFFE2E2E8),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFF0C0E12),
    surfaceContainerLow = Color(0xFF191B20),
    surfaceContainer = Color(0xFF1D2025),
    surfaceContainerHigh = Color(0xFF272A30),
    surfaceContainerHighest = Color(0xFF32353B),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474F),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

internal val PurpleLightColors = lightColorScheme(
    primary = Color(0xFF6C4BC4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DDFF),
    onPrimaryContainer = Color(0xFF23005B),
    secondary = Color(0xFF6E5B8A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEADDFF),
    onSecondaryContainer = Color(0xFF291749),
    tertiary = Color(0xFF8D4F6B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD8E6),
    onTertiaryContainer = Color(0xFF3A071E),
    background = Color(0xFFF9F8FD),
    onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE6E0EC),
    onSurfaceVariant = Color(0xFF49454F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F1F9),
    surfaceContainer = Color(0xFFEDEAF4),
    surfaceContainerHigh = Color(0xFFE7E3EF),
    surfaceContainerHighest = Color(0xFFE1DCEA),
    outline = Color(0xFF79757F),
    outlineVariant = Color(0xFFCAC4D0),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

internal val PurpleDarkColors = darkColorScheme(
    primary = Color(0xFFD3BBFF),
    onPrimary = Color(0xFF3B1E7A),
    primaryContainer = Color(0xFF52349A),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFD0BCFF),
    onSecondary = Color(0xFF3A2A50),
    secondaryContainer = Color(0xFF533F6B),
    onSecondaryContainer = Color(0xFFEADDFF),
    tertiary = Color(0xFFFFB0CC),
    onTertiary = Color(0xFF55112E),
    tertiaryContainer = Color(0xFF703450),
    onTertiaryContainer = Color(0xFFFFD8E6),
    background = Color(0xFF131219),
    onBackground = Color(0xFFE5E1E9),
    surface = Color(0xFF1B1A21),
    onSurface = Color(0xFFE5E1E9),
    surfaceVariant = Color(0xFF49454F),
    onSurfaceVariant = Color(0xFFCAC4D0),
    surfaceContainerLowest = Color(0xFF0E0D13),
    surfaceContainerLow = Color(0xFF1B1A21),
    surfaceContainer = Color(0xFF201F26),
    surfaceContainerHigh = Color(0xFF2A2931),
    surfaceContainerHighest = Color(0xFF35343C),
    outline = Color(0xFF8F8A95),
    outlineVariant = Color(0xFF49454F),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

internal val GreenLightColors = lightColorScheme(
    primary = Color(0xFF2F7D57),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB4F1CF),
    onPrimaryContainer = Color(0xFF00210F),
    secondary = Color(0xFF4F6A5B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2E8DA),
    onSecondaryContainer = Color(0xFF0C1F15),
    tertiary = Color(0xFF3F6375),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC3E8FF),
    onTertiaryContainer = Color(0xFF001E2B),
    background = Color(0xFFF6FAF6),
    onBackground = Color(0xFF191D19),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191D19),
    surfaceVariant = Color(0xFFDDE5DC),
    onSurfaceVariant = Color(0xFF414942),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5F0),
    surfaceContainer = Color(0xFFEAF0EA),
    surfaceContainerHigh = Color(0xFFE4EAE4),
    surfaceContainerHighest = Color(0xFFDEE5DE),
    outline = Color(0xFF717971),
    outlineVariant = Color(0xFFC1C9C1),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

internal val GreenDarkColors = darkColorScheme(
    primary = Color(0xFF8FD5AC),
    onPrimary = Color(0xFF003920),
    primaryContainer = Color(0xFF14543A),
    onPrimaryContainer = Color(0xFFB4F1CF),
    secondary = Color(0xFFB6CCBD),
    onSecondary = Color(0xFF223529),
    secondaryContainer = Color(0xFF384C3F),
    onSecondaryContainer = Color(0xFFD2E8DA),
    tertiary = Color(0xFFA7CCE0),
    onTertiary = Color(0xFF0A3546),
    tertiaryContainer = Color(0xFF264B5D),
    onTertiaryContainer = Color(0xFFC3E8FF),
    background = Color(0xFF101510),
    onBackground = Color(0xFFE0E4DE),
    surface = Color(0xFF181D18),
    onSurface = Color(0xFFE0E4DE),
    surfaceVariant = Color(0xFF414942),
    onSurfaceVariant = Color(0xFFC1C9C1),
    surfaceContainerLowest = Color(0xFF0B0F0B),
    surfaceContainerLow = Color(0xFF181D18),
    surfaceContainer = Color(0xFF1C211C),
    surfaceContainerHigh = Color(0xFF272B26),
    surfaceContainerHighest = Color(0xFF323630),
    outline = Color(0xFF8B938B),
    outlineVariant = Color(0xFF414942),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

internal val OrangeLightColors = lightColorScheme(
    primary = Color(0xFFB45309),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCC2),
    onPrimaryContainer = Color(0xFF331200),
    secondary = Color(0xFF74584A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBC8),
    onSecondaryContainer = Color(0xFF2B170D),
    tertiary = Color(0xFF5F6137),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE4E6B3),
    onTertiaryContainer = Color(0xFF1C1D00),
    background = Color(0xFFFFF8F5),
    onBackground = Color(0xFF201A17),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF201A17),
    surfaceVariant = Color(0xFFF2DFD5),
    onSurfaceVariant = Color(0xFF52443C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDF1EA),
    surfaceContainer = Color(0xFFF7ECE5),
    surfaceContainerHigh = Color(0xFFF1E6DF),
    surfaceContainerHighest = Color(0xFFEBE0DA),
    outline = Color(0xFF85736B),
    outlineVariant = Color(0xFFD8C2B8),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

internal val OrangeDarkColors = darkColorScheme(
    primary = Color(0xFFFFB77C),
    onPrimary = Color(0xFF4D2600),
    primaryContainer = Color(0xFF7A3E00),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFE5BFA8),
    onSecondary = Color(0xFF422B1E),
    secondaryContainer = Color(0xFF5A4133),
    onSecondaryContainer = Color(0xFFFFDBC8),
    tertiary = Color(0xFFC8CA96),
    onTertiary = Color(0xFF323200),
    tertiaryContainer = Color(0xFF484A20),
    onTertiaryContainer = Color(0xFFE4E6B3),
    background = Color(0xFF18120F),
    onBackground = Color(0xFFEDE0D9),
    surface = Color(0xFF201A17),
    onSurface = Color(0xFFEDE0D9),
    surfaceVariant = Color(0xFF52443C),
    onSurfaceVariant = Color(0xFFD8C2B8),
    surfaceContainerLowest = Color(0xFF120D0A),
    surfaceContainerLow = Color(0xFF201A17),
    surfaceContainer = Color(0xFF241E1B),
    surfaceContainerHigh = Color(0xFF2F2825),
    surfaceContainerHighest = Color(0xFF39322F),
    outline = Color(0xFF998D86),
    outlineVariant = Color(0xFF52443C),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)
