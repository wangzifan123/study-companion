package com.yanwenzi.peixue.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 主 tab 切换动画的纯函数：tab 序号与按跨度递增的时长。
 */
class MainTabTransitionTest {

    @Test
    fun `main tabs keep display order messages today contacts settings`() {
        assertEquals(
            listOf("messages", "today", "contacts", "settings"),
            MainTab.entries.map { it.route },
        )
        assertEquals(0, mainTabIndex("messages"))
        assertEquals(1, mainTabIndex("today"))
        assertEquals(2, mainTabIndex("contacts"))
        assertEquals(3, mainTabIndex("settings"))
        assertEquals(-1, mainTabIndex("chat"))
        assertEquals(-1, mainTabIndex(null))
    }

    @Test
    fun `transition duration grows with tab distance`() {
        // 相邻 1 格 220ms
        assertEquals(220, mainTabTransitionDurationMillis(0, 1))
        assertEquals(220, mainTabTransitionDurationMillis(3, 2))
        // 跨两格 280ms
        assertEquals(280, mainTabTransitionDurationMillis(0, 2))
        assertEquals(280, mainTabTransitionDurationMillis(3, 1))
        // 跨三格 340ms
        assertEquals(340, mainTabTransitionDurationMillis(0, 3))
        assertEquals(340, mainTabTransitionDurationMillis(3, 0))
        // 同 tab 或未知路由回退到最短时长
        assertEquals(220, mainTabTransitionDurationMillis(1, 1))
        assertEquals(220, mainTabTransitionDurationMillis(-1, 2))
        assertEquals(220, mainTabTransitionDurationMillis(0, -1))
    }
}
