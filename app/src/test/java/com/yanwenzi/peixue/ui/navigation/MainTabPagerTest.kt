package com.yanwenzi.peixue.ui.navigation

import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.ui.components.MAIN_BOTTOM_BAR_BOTTOM_MARGIN
import com.yanwenzi.peixue.ui.components.MAIN_BOTTOM_BAR_CORNER_RADIUS
import com.yanwenzi.peixue.ui.components.MAIN_BOTTOM_BAR_HEIGHT
import com.yanwenzi.peixue.ui.components.MAIN_BOTTOM_BAR_HORIZONTAL_MARGIN
import com.yanwenzi.peixue.ui.components.MAIN_CONTENT_BOTTOM_GAP
import com.yanwenzi.peixue.ui.components.mainContentBottomPadding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主界面 HorizontalPager 对应的纯函数：tab 顺序、底栏指示器连续位置与选中程度。
 */
class MainTabPagerTest {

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
        assertEquals("main", AppRoute.Main.route)
    }

    @Test
    fun `indicator position follows pager page plus offset fraction continuously`() {
        // 停在整页上
        assertEquals(0f, mainTabIndicatorPosition(0, 0f), 0.0001f)
        assertEquals(2f, mainTabIndicatorPosition(2, 0f), 0.0001f)
        // 手指从第 0 页滑向第 1 页：当前页仍为 0 时偏移为正，越过中线后当前页变 1、偏移为负，两段连续
        assertEquals(0.3f, mainTabIndicatorPosition(0, 0.3f), 0.0001f)
        assertEquals(0.7f, mainTabIndicatorPosition(1, -0.3f), 0.0001f)
        assertEquals(1.5f, mainTabIndicatorPosition(1, 0.5f), 0.0001f)
        assertEquals(1.5f, mainTabIndicatorPosition(2, -0.5f), 0.0001f)
        // 越界值夹回 0..3
        assertEquals(0f, mainTabIndicatorPosition(0, -0.4f), 0.0001f)
        assertEquals(3f, mainTabIndicatorPosition(3, 0.4f), 0.0001f)
    }

    @Test
    fun `selection fraction peaks at the tab center and fades with distance`() {
        assertEquals(1f, mainTabSelectionFraction(1f, 1), 0.0001f)
        assertEquals(0.5f, mainTabSelectionFraction(1.5f, 1), 0.0001f)
        assertEquals(0.5f, mainTabSelectionFraction(1.5f, 2), 0.0001f)
        assertEquals(0f, mainTabSelectionFraction(0f, 2), 0.0001f)
        assertEquals(0f, mainTabSelectionFraction(3f, 0), 0.0001f)
        // 两个相邻 tab 的选中程度在中间位置各占一半，总和为 1
        val a = mainTabSelectionFraction(0.4f, 0)
        val b = mainTabSelectionFraction(0.4f, 1)
        assertEquals(1f, a + b, 0.0001f)
    }

    @Test
    fun `persona tab pager keeps four tabs and indicator follows swipe continuously`() {
        assertEquals(listOf("资料", "记忆", "日记", "统计"), PersonaTab.entries.map { it.label })
        assertEquals(PersonaTab.MEMORY, PersonaTab.fromRoute("memory"))
        assertEquals(PersonaTab.PROFILE, PersonaTab.fromRoute("unknown"))
        assertEquals(PersonaTab.PROFILE, PersonaTab.fromRoute(null))

        // 停在整页上
        assertEquals(0f, personaTabIndicatorPosition(0, 0f), 0.0001f)
        assertEquals(3f, personaTabIndicatorPosition(3, 0f), 0.0001f)
        // 滑动过程中连续跟手（跨页时两段连续）
        assertEquals(1.4f, personaTabIndicatorPosition(1, 0.4f), 0.0001f)
        assertEquals(1.4f, personaTabIndicatorPosition(2, -0.6f), 0.0001f)
        assertEquals(2.5f, personaTabIndicatorPosition(2, 0.5f), 0.0001f)
        // 越界夹回 0..3
        assertEquals(0f, personaTabIndicatorPosition(0, -0.3f), 0.0001f)
        assertEquals(3f, personaTabIndicatorPosition(3, 0.3f), 0.0001f)
    }

    @Test
    fun `main tab click switch uses fixed tween and precomposes every page`() {
        // 4 个主页面全部预组合（beyondViewportPageCount = 3），点击跨 2–3 页不临时组合目标页
        assertEquals(3, MAIN_TAB_PRECOMPOSE_PAGES)
        assertEquals(MainTab.entries.size - 1, MAIN_TAB_PRECOMPOSE_PAGES)
        // 固定时长 tween，约 120ms（极短滑动），落在 110–130ms 区间
        assertTrue(MAIN_TAB_SWITCH_DURATION_MS in 110..130)
        // 点当前页不动作，点其它页才切换
        assertFalse(shouldSwitchMainTab(currentPage = 1, targetIndex = 1))
        assertTrue(shouldSwitchMainTab(currentPage = 0, targetIndex = 3))
        assertTrue(shouldSwitchMainTab(currentPage = 2, targetIndex = 0))
    }

    @Test
    fun `chat push and pop durations and main backdrop shift match qq style`() {
        assertTrue(CHAT_PUSH_DURATION_MS in 220..260)
        assertTrue(CHAT_POP_DURATION_MS in 220..260)
        assertEquals(5, MAIN_BACKDROP_SHIFT_DIVISOR)
        assertEquals(200, mainBackdropShift(1000))
        assertEquals(108, mainBackdropShift(540))
    }

    @Test
    fun `floating bottom bar dimensions and content bottom padding clear the island`() {
        assertEquals(64.dp, MAIN_BOTTOM_BAR_HEIGHT)
        assertEquals(16.dp, MAIN_BOTTOM_BAR_HORIZONTAL_MARGIN)
        assertEquals(12.dp, MAIN_BOTTOM_BAR_BOTTOM_MARGIN)
        assertEquals(24.dp, MAIN_BOTTOM_BAR_CORNER_RADIUS)
        assertTrue(MAIN_CONTENT_BOTTOM_GAP >= 12.dp)

        // 没有系统导航栏时底部留白 64 + 12 + 20 = 96dp，落在要求的 96–100dp 区间
        val noNavBar = mainContentBottomPadding(0.dp)
        assertEquals(96.dp, noNavBar)
        assertTrue(noNavBar.value in 96f..100f)

        // 有系统手势条时在其上叠加，最后一项始终能滚到浮岛上方
        val withNavBar = mainContentBottomPadding(24.dp)
        assertEquals(120.dp, withNavBar)
        assertTrue(withNavBar > MAIN_BOTTOM_BAR_HEIGHT + MAIN_BOTTOM_BAR_BOTTOM_MARGIN)
    }
}
