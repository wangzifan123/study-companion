package com.yanwenzi.peixue.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.yanwenzi.peixue.domain.model.AppearanceSettings
import com.yanwenzi.peixue.domain.model.AppearanceThemeIds
import com.yanwenzi.peixue.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外观设置的纯函数映射：默认值、深色判定、动态颜色开关、四套配色与对比度。
 */
class ThemePaletteTest {

    @Test
    fun `appearance defaults follow system with blue palette and dynamic color on`() {
        val appearance = AppearanceSettings()
        assertEquals(ThemeMode.SYSTEM, appearance.themeMode)
        assertEquals("blue", appearance.themeId)
        assertEquals(AppearanceThemeIds.BLUE, appearance.themeId)
        assertTrue(appearance.dynamicColor)
    }

    @Test
    fun `resolve dark theme follows mode and system setting`() {
        assertFalse(resolveDarkTheme(ThemeMode.SYSTEM, systemInDarkTheme = false))
        assertTrue(resolveDarkTheme(ThemeMode.SYSTEM, systemInDarkTheme = true))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, systemInDarkTheme = false))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, systemInDarkTheme = true))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, systemInDarkTheme = false))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, systemInDarkTheme = true))
    }

    @Test
    fun `dynamic color only takes effect when enabled on android 12 plus`() {
        assertTrue(shouldUseDynamicColor(dynamicColorEnabled = true, sdkInt = 31))
        assertTrue(shouldUseDynamicColor(dynamicColorEnabled = true, sdkInt = 34))
        assertFalse(shouldUseDynamicColor(dynamicColorEnabled = false, sdkInt = 34))
        assertFalse(shouldUseDynamicColor(dynamicColorEnabled = true, sdkInt = 30))
        assertFalse(shouldUseDynamicColor(dynamicColorEnabled = false, sdkInt = 30))
    }

    @Test
    fun `theme id normalization keeps four ids and falls back to blue`() {
        assertEquals(listOf("blue", "purple", "green", "orange"), AppearanceThemeIds.ALL)
        AppearanceThemeIds.ALL.forEach { id ->
            assertEquals(id, resolveThemeId(id))
        }
        assertEquals(AppearanceThemeIds.BLUE, resolveThemeId(null))
        assertEquals(AppearanceThemeIds.BLUE, resolveThemeId(""))
        assertEquals(AppearanceThemeIds.BLUE, resolveThemeId("pink"))
        assertEquals(AppearanceThemeIds.BLUE, resolveThemeId("BLUE"))
    }

    @Test
    fun `four palette options map to unique ids and swatches`() {
        assertEquals(4, AppearancePaletteOptions.size)
        assertEquals(AppearanceThemeIds.ALL, AppearancePaletteOptions.map { it.id })
        assertEquals(listOf("蓝", "紫", "绿", "橙"), AppearancePaletteOptions.map { it.label })
        // 色点都是不透明颜色
        AppearancePaletteOptions.forEach { option ->
            assertEquals(0xFFL, (option.swatchArgb ushr 24) and 0xFFL)
        }
        // 深色模式三选一：跟随系统 / 浅色 / 深色
        assertEquals(
            listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK),
            ThemeModeOptions.map { it.first },
        )
        assertEquals(listOf("跟随系统", "浅色", "深色"), ThemeModeOptions.map { it.second })
    }

    @Test
    fun `each palette has distinct light and dark schemes with normal contrast`() {
        val lightPrimaries = AppearanceThemeIds.ALL.map { themeColorScheme(it, darkTheme = false).primary }
        val darkPrimaries = AppearanceThemeIds.ALL.map { themeColorScheme(it, darkTheme = true).primary }
        // 四套配色主色互不相同
        assertEquals(4, lightPrimaries.distinct().size)
        assertEquals(4, darkPrimaries.distinct().size)

        AppearanceThemeIds.ALL.forEach { id ->
            val light = themeColorScheme(id, darkTheme = false)
            val dark = themeColorScheme(id, darkTheme = true)
            assertNotEquals("${id} 浅色与深色应使用不同色板", light.primary, dark.primary)
            // 浅色背景比深色背景亮
            assertTrue("${id} 浅色背景应比深色背景亮", light.background.luminance() > dark.background.luminance())
            // 主色 / 正文对比度达到正常可读标准（>= 4.5）
            assertTrue("${id} 浅色主色对比度不足", contrast(light.primary, light.onPrimary) >= 4.5f)
            assertTrue("${id} 深色主色对比度不足", contrast(dark.primary, dark.onPrimary) >= 4.5f)
            assertTrue("${id} 浅色正文对比度不足", contrast(light.onSurface, light.surface) >= 4.5f)
            assertTrue("${id} 深色正文对比度不足", contrast(dark.onSurface, dark.surface) >= 4.5f)
        }

        // 未知 id 回退到默认蓝色色板
        assertEquals(
            themeColorScheme(AppearanceThemeIds.BLUE, darkTheme = false).primary,
            themeColorScheme("unknown", darkTheme = false).primary,
        )
        assertEquals(
            themeColorScheme(AppearanceThemeIds.BLUE, darkTheme = true).background,
            themeColorScheme(null, darkTheme = true).background,
        )
    }

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
