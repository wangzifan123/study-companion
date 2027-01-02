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
}
