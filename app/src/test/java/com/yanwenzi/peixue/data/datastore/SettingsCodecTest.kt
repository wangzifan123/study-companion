package com.yanwenzi.peixue.data.datastore

import com.yanwenzi.peixue.domain.model.AppSettings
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
        )

        val decoded = SettingsCodec.decode(SettingsCodec.encode(settings), apiKey = "")

        assertEquals(1_767_348_000_000L, decoded.lastSyncAt)
        assertEquals(3, decoded.lastSyncImportedCount)
        assertEquals(2, decoded.lastSyncSkippedCount)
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
    }

    @Test
    fun `invalid sync result fields are sanitized or dropped`() {
        val raw = """{"lastSyncAt":-1,"lastSyncImportedCount":-3,"lastSyncSkippedCount":-2}"""

        val decoded = SettingsCodec.decode(raw, apiKey = "")

        assertNull(decoded.lastSyncAt)
        assertEquals(0, decoded.lastSyncImportedCount)
        assertEquals(0, decoded.lastSyncSkippedCount)
    }
}
