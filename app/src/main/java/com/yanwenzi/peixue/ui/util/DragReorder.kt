package com.yanwenzi.peixue.ui.util

/**
 * 拖拽排序纯函数：把 [draggedId] 从原列表拿出，按被拖卡片中心 y 与其余卡片中心 y 的相对位置插入。
 * [centerYById] 是拖拽开始时各卡片在屏幕上的中心 y；没有坐标的卡片排在被拖卡片之后（保持原相对顺序）。
 */
fun reorderIdsByCenter(
    currentIds: List<String>,
    draggedId: String,
    draggedCenterY: Float,
    centerYById: Map<String, Float>,
): List<String> {
    if (draggedId !in currentIds || currentIds.size <= 1) return currentIds
    val others = currentIds.filterNot { it == draggedId }
    val insertIndex = others.count { id ->
        val centerY = centerYById[id] ?: return@count false
        centerY < draggedCenterY
    }
    return others.toMutableList().also { it.add(insertIndex.coerceIn(0, it.size), draggedId) }
}
