package com.yanwenzi.peixue.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DragReorderTest {
    private val centers = mapOf("a" to 100f, "b" to 300f, "c" to 500f)

    @Test
    fun `dragging down inserts after crossed cards`() {
        assertEquals(listOf("b", "c", "a"), reorderIdsByCenter(listOf("a", "b", "c"), "a", 550f, centers))
        assertEquals(listOf("b", "a", "c"), reorderIdsByCenter(listOf("a", "b", "c"), "a", 310f, centers))
    }

    @Test
    fun `dragging up inserts before crossed cards`() {
        assertEquals(listOf("c", "a", "b"), reorderIdsByCenter(listOf("a", "b", "c"), "c", 50f, centers))
        assertEquals(listOf("a", "c", "b"), reorderIdsByCenter(listOf("a", "b", "c"), "c", 290f, centers))
    }

    @Test
    fun `unchanged when drag stays in place or input is invalid`() {
        assertEquals(listOf("a", "b", "c"), reorderIdsByCenter(listOf("a", "b", "c"), "b", 300f, centers))
        assertEquals(listOf("a"), reorderIdsByCenter(listOf("a"), "a", 100f, centers))
        assertEquals(listOf("a", "b"), reorderIdsByCenter(listOf("a", "b"), "missing", 0f, centers))
    }

    @Test
    fun `slot centers account for variable card heights and spacing`() {
        val heights = mapOf("a" to 100f, "b" to 200f, "c" to 60f)
        val centers = computeSlotCenters(listOf("a", "b", "c"), 0f, heights, spacing = 10f, fallbackHeight = 80f)
        assertEquals(50f, centers.getValue("a"), 0.001f)
        assertEquals(210f, centers.getValue("b"), 0.001f)
        assertEquals(350f, centers.getValue("c"), 0.001f)
        // 缺失高度时用 fallbackHeight 占位，不影响已有高度卡片的相对计算
        val withMissing = computeSlotCenters(listOf("a", "x", "b"), 0f, heights, spacing = 0f, fallbackHeight = 80f)
        assertEquals(50f, withMissing.getValue("a"), 0.001f)
        assertEquals(140f, withMissing.getValue("x"), 0.001f)
        assertEquals(280f, withMissing.getValue("b"), 0.001f)
    }

    @Test
    fun `insertion index is recalculated live while dragging across neighbors`() {
        val heights = mapOf("a" to 100f, "b" to 200f, "c" to 100f)
        val order = listOf("a", "b", "c")
        // 槽位中心：a=50, b=210, c=370
        val centers = computeSlotCenters(order, 0f, heights, 10f, 100f)
        assertEquals(0, dragInsertIndex(order, "a", 100f, centers))
        assertEquals(1, dragInsertIndex(order, "a", 250f, centers))
        assertEquals(2, dragInsertIndex(order, "a", 400f, centers))
        assertEquals(-1, dragInsertIndex(order, "missing", 100f, centers))

        // 拖动中实时重排：越过 b 中心后插入到 b 后面
        assertEquals(order, reorderIdsBySlotCenters(order, "a", 100f, 0f, heights, 10f, 100f))
        val moved = reorderIdsBySlotCenters(order, "a", 250f, 0f, heights, 10f, 100f)
        assertEquals(listOf("b", "a", "c"), moved)
        // 新顺序槽位中心：b=100, a=260, c=370；手指还停留在 180 时保持 [b,a,c]
        assertEquals(listOf("b", "a", "c"), reorderIdsBySlotCenters(moved, "a", 180f, 0f, heights, 10f, 100f))
        // 往回拖过 b 的新中心 100 之后才回到首位
        assertEquals(order, reorderIdsBySlotCenters(moved, "a", 80f, 0f, heights, 10f, 100f))
        // 一直拖到底部
        assertEquals(listOf("b", "c", "a"), reorderIdsBySlotCenters(order, "a", 500f, 0f, heights, 10f, 100f))
    }
}
