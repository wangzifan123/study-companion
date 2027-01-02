package com.yanwenzi.peixue.ui.util

/**
 * 拖拽排序纯函数：把 [draggedId] 从原列表拿出，按被拖卡片中心 y 与其余卡片中心 y 的相对位置插入。
 * [centerYById] 是各卡片的目标槽位中心 y；没有坐标的卡片排在被拖卡片之后（保持原相对顺序）。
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

/**
 * 按当前展示顺序与每张卡片高度，计算每张卡片在屏幕上的目标槽位中心 y。
 * [stackTop] 是第一张卡片槽位的顶部 y，[spacing] 为卡片间距；缺少高度的卡片用 [fallbackHeight]。
 */
fun computeSlotCenters(
    orderedIds: List<String>,
    stackTop: Float,
    heights: Map<String, Float>,
    spacing: Float,
    fallbackHeight: Float,
): Map<String, Float> {
    var top = stackTop
    val centers = LinkedHashMap<String, Float>(orderedIds.size)
    orderedIds.forEach { id ->
        val height = heights[id]?.takeIf { it > 0f } ?: fallbackHeight
        centers[id] = top + height / 2f
        top += height + spacing
    }
    return centers
}

/**
 * 拖拽中实时计算插入索引（0..others.size）：统计当前顺序里中心在 [draggedCenterY] 之上的其它卡片数量。
 * 被拖卡片不在列表里时返回 -1。
 */
fun dragInsertIndex(
    currentIds: List<String>,
    draggedId: String,
    draggedCenterY: Float,
    slotCenterById: Map<String, Float>,
): Int {
    if (draggedId !in currentIds) return -1
    val others = currentIds.filterNot { it == draggedId }
    return others.count { id ->
        val centerY = slotCenterById[id] ?: return@count false
        centerY < draggedCenterY
    }.coerceIn(0, others.size)
}

/**
 * 拖拽过程中的实时重排：每次根据当前顺序算出的槽位中心判断被拖卡片应插入的位置。
 * 其它卡片保持原来的相对顺序，只有被拖卡片在槽位之间移动。
 */
fun reorderIdsBySlotCenters(
    currentIds: List<String>,
    draggedId: String,
    draggedCenterY: Float,
    stackTop: Float,
    heights: Map<String, Float>,
    spacing: Float,
    fallbackHeight: Float,
): List<String> {
    if (draggedId !in currentIds || currentIds.size <= 1) return currentIds
    val centers = computeSlotCenters(currentIds, stackTop, heights, spacing, fallbackHeight)
    return reorderIdsByCenter(currentIds, draggedId, draggedCenterY, centers)
}
