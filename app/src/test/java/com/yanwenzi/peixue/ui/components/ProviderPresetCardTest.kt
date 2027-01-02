package com.yanwenzi.peixue.ui.components

import com.yanwenzi.peixue.ui.system.API_PROVIDER_PRESETS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预设卡片：每个官方预设都要映射到本地矢量 Logo 与品牌色；没有 Logo 的预设退回首字。
 */
class ProviderPresetCardTest {

    @Test
    fun `every api provider preset has a local vector logo and brand color`() {
        val expectedIds = setOf(
            "deepseek", "siliconflow", "dashscope", "moonshot",
            "zhipu", "openai", "openrouter", "ollama",
        )
        assertEquals(expectedIds, API_PROVIDER_PRESETS.map { it.id }.toSet())

        val logoResList = API_PROVIDER_PRESETS.map { providerLogoRes(it.id) }
        logoResList.forEach { res ->
            assertTrue("每个预设都应映射到本地 drawable", res != 0)
        }
        assertEquals("8 个品牌应各自对应不同 Logo", 8, logoResList.distinct().size)

        API_PROVIDER_PRESETS.forEach { preset ->
            val color = providerBrandColor(preset.id)
            assertNotNull("${preset.id} 应有品牌色", color)
            // 不透明 ARGB：alpha 通道为 0xFF
            assertEquals(0xFFL, (color!! ushr 24) and 0xFFL)
        }
    }

    @Test
    fun `unknown or custom preset falls back to initial when no logo exists`() {
        assertEquals(0, providerLogoRes(null))
        assertEquals(0, providerLogoRes("custom"))
        assertNull(providerBrandColor(null))
        assertNull(providerBrandColor("custom"))

        val custom = ProviderPresetCardItem(id = null, name = "自定义", baseUrl = "手动填写 Base URL")
        assertEquals(0, custom.logoRes)
        assertNull(custom.brandColorArgb)

        // 卡片数据默认从 id 推导 Logo 与品牌色，调用方只需要给 id/name/baseUrl。
        val deepseek = ProviderPresetCardItem(id = "deepseek", name = "DeepSeek", baseUrl = "https://api.deepseek.com/v1")
        assertEquals(providerLogoRes("deepseek"), deepseek.logoRes)
        assertEquals(providerBrandColor("deepseek"), deepseek.brandColorArgb)
        // data class：相同字段即相等，方便 Compose 跳过重组。
        assertEquals(deepseek, deepseek.copy())
    }
}
