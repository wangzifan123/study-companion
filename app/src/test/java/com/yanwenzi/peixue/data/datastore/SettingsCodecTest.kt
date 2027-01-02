package com.yanwenzi.peixue.data.datastore

import com.yanwenzi.peixue.domain.model.AppSettings
import com.yanwenzi.peixue.domain.model.AppearanceSettings
import com.yanwenzi.peixue.domain.model.AppearanceThemeIds
import com.yanwenzi.peixue.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsCodecTest {

    @Test
    fun `sync result fields round trip through settings codec`() {
        val settings = AppSettings(
            lastSyncAt = 1_767_348_000_000L,
            lastSyncImportedCount = 3,
            lastSyncSkippedCount = 2,
            lastSyncError = "找不到 Record2 表（现有表：t1, t2）",
        )

        val decoded = SettingsCodec.decode(SettingsCodec.encode(settings), apiKey = "")

        assertEquals(1_767_348_000_000L, decoded.lastSyncAt)
        assertEquals(3, decoded.lastSyncImportedCount)
        assertEquals(2, decoded.lastSyncSkippedCount)
        assertEquals("找不到 Record2 表（现有表：t1, t2）", decoded.lastSyncError)
    }

    @Test
    fun `legacy settings json without sync fields falls back to null defaults`() {
        val legacy = """{"recentContextCount":20,"api":{"baseUrl":"https://example.com/v1","model":"demo"}}"""

        val decoded = SettingsCodec.decode(legacy, apiKey = "")

        assertEquals(20, decoded.recentContextCount)
        assertEquals("demo", decoded.api.model)
        assertNull(decoded.lastSyncAt)
        assertNull(decoded.lastSyncImportedCount)
        assertNull(decoded.lastSyncSkippedCount)
        assertNull(decoded.lastSyncError)
    }

    @Test
    fun `invalid sync result fields are sanitized or dropped`() {
        val raw = """{"lastSyncAt":-1,"lastSyncImportedCount":-3,"lastSyncSkippedCount":-2}"""

        val decoded = SettingsCodec.decode(raw, apiKey = "")

        assertNull(decoded.lastSyncAt)
        assertEquals(0, decoded.lastSyncImportedCount)
        assertEquals(0, decoded.lastSyncSkippedCount)
    }

    @Test
    fun `appearance settings round trip through settings codec`() {
        val settings = AppSettings(
            appearance = AppearanceSettings(
                themeMode = ThemeMode.DARK,
                themeId = AppearanceThemeIds.GREEN,
                dynamicColor = false,
            ),
        )

        val decoded = SettingsCodec.decode(SettingsCodec.encode(settings), apiKey = "")

        assertEquals(ThemeMode.DARK, decoded.appearance.themeMode)
        assertEquals("green", decoded.appearance.themeId)
        assertEquals(false, decoded.appearance.dynamicColor)
    }

    @Test
    fun `legacy settings json without appearance falls back to default appearance`() {
        val legacy = """{"recentContextCount":20,"api":{"baseUrl":"https://example.com/v1","model":"demo"}}"""

        val decoded = SettingsCodec.decode(legacy, apiKey = "")

        assertEquals(AppearanceSettings(), decoded.appearance)
        assertEquals(ThemeMode.SYSTEM, decoded.appearance.themeMode)
        assertEquals("blue", decoded.appearance.themeId)
        assertEquals(true, decoded.appearance.dynamicColor)
    }

    @Test
    fun `invalid appearance fields are sanitized to defaults`() {
        val raw = """{"appearance":{"themeMode":"NEON","themeId":"pink","dynamicColor":false}}"""

        val decoded = SettingsCodec.decode(raw, apiKey = "")

        assertEquals(ThemeMode.SYSTEM, decoded.appearance.themeMode)
        assertEquals("blue", decoded.appearance.themeId)
        assertEquals(false, decoded.appearance.dynamicColor)
    }
}
