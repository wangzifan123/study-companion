package com.yanwenzi.peixue.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.ui.components.ConfirmDialog
import com.yanwenzi.peixue.ui.components.MainScreenHeader
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.TagChip
import com.yanwenzi.peixue.ui.components.rememberMainContentBottomPadding
import com.yanwenzi.peixue.ui.state.ContactsUiState
import com.yanwenzi.peixue.ui.util.computeSlotCenters
import com.yanwenzi.peixue.ui.util.displayName
import com.yanwenzi.peixue.ui.util.reorderIdsBySlotCenters
import com.yanwenzi.peixue.ui.viewmodel.ContactsViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val CardSpacing = 12.dp

/**
 * 联系人：人格列表（预置 + 自定义），点进去是角色页的 4 个 tab。
 * 交互：短按立即进入角色页；长按不动在按压位置弹操作菜单（启用 / 编辑信息 / 删除）；
 * 长按后移动进入拖拽排序：拖动中按被拖卡片中心实时算插入索引，其它卡片弹簧让位，松手保存顺序。
 */
@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onActivate: (String) -> Unit = {},
    onOpenPersona: (String) -> Unit = {},
    onCreateCustom: () -> Unit = {},
    modifier: Modifier = Modifier,
    onEditCustom: (String) -> Unit = {},
    onDeleteCustom: (Persona) -> Unit = {},
    onReorder: (List<String>) -> Unit = {},
    onRestoreDefaults: () -> Unit = {},
) {
    var pendingDelete by remember { mutableStateOf<Persona?>(null) }

    // 拖拽排序状态：本地展示顺序在松手落库后保留到数据库新顺序回来，避免松手跳一下。
    var localOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    var awaitingOrderCommit by remember { mutableStateOf(false) }
    val remoteIds = state.personas.map { it.id }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // 被拖卡片的 id、手指位移、拖拽开始时的槽位基准与卡片高度快照。
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragStartCenterY by remember { mutableFloatStateOf(0f) }
    var dragStackTop by remember { mutableFloatStateOf(0f) }
    var dragSpacing by remember { mutableFloatStateOf(0f) }
    var dragFallbackHeight by remember { mutableFloatStateOf(0f) }
    var dragHeights by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var dragOriginalIds by remember { mutableStateOf<List<String>>(emptyList()) }
    // 只用于拖拽计算、不参与界面渲染，普通 Map 即可，避免每次布局都触发重组。
    val cardBounds = remember { mutableMapOf<String, Rect>() }

    LaunchedEffect(remoteIds, draggingId) {
        if (draggingId != null) return@LaunchedEffect
        if (awaitingOrderCommit) {
            when {
                remoteIds == localOrder -> awaitingOrderCommit = false
                remoteIds.toSet() != localOrder.toSet() -> {
                    awaitingOrderCommit = false
                    localOrder = remoteIds
                }
            }
        } else if (remoteIds != localOrder) {
            localOrder = remoteIds
        }
    }

    // 排序落库失败时回退到数据库里的顺序，避免一直停在本地顺序。
    LaunchedEffect(state.errorMessage) {
        if (state.errorMessage != null && awaitingOrderCommit) {
            awaitingOrderCommit = false
            localOrder = remoteIds
        }
    }

    val displayPersonas = remember(state.personas, localOrder) {
        if (localOrder.isEmpty()) {
            state.personas
        } else {
            val byId = state.personas.associateBy { it.id }
            val ordered = localOrder.mapNotNull { byId[it] }
            val extras = state.personas.filter { it.id !in localOrder }
            ordered + extras
        }
    }

    val currentSlotCenters = if (draggingId != null && localOrder.isNotEmpty()) {
        computeSlotCenters(localOrder, dragStackTop, dragHeights, dragSpacing, dragFallbackHeight)
    } else {
        emptyMap()
    }
    val draggedTranslationY = draggingId?.let { id ->
        if (id in currentSlotCenters) {
            dragStartCenterY + dragOffsetY - currentSlotCenters.getValue(id)
        } else {
            0f
        }
    } ?: 0f

    val bottomPadding = rememberMainContentBottomPadding()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(CardSpacing),
    ) {
        item { MainScreenHeader("联系人") }
        item { ScreenStatus(state) }
        items(displayPersonas, key = { it.id }) { persona ->
            val isDragging = draggingId == persona.id
            val itemModifier = if (isDragging) {
                // 被拖卡片本身不参与位置动画：它跟手移动，槽位切换由 translationY 补偿，避免抖动。
                Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
            } else {
                // 其它卡片在顺序变化时用弹簧动画让出 / 收回空位。
                Modifier.animateItem(
                    fadeInSpec = null,
                    placementSpec = spring<IntOffset>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    fadeOutSpec = null,
                )
            }
            PersonaCard(
                persona = persona,
                active = persona.id == state.activePersonaId,
                milestone = state.personaStates[persona.id]?.relationship?.milestone?.displayName(),
                dragging = isDragging,
                translationY = if (isDragging) draggedTranslationY else 0f,
                itemModifier = itemModifier,
                onBoundsChanged = { rect -> cardBounds[persona.id] = rect },
                onOpen = { onOpenPersona(persona.id) },
                onActivate = { onActivate(persona.id) },
                onEdit = { onEditCustom(persona.id) },
                onDelete = { pendingDelete = persona },
                onDragStart = {
                    if (draggingId == null) {
                        val ids = displayPersonas.map { it.id }
                        val draggedRect = cardBounds[persona.id]
                        if (draggedRect != null) {
                            val spacingPx = with(density) { CardSpacing.toPx() }
                            val fallbackHeight = draggedRect.height.takeIf { it > 0f } ?: 1f
                            val heights = ids.mapNotNull { id ->
                                val height = cardBounds[id]?.height
                                if (height != null && height > 0f) id to height else null
                            }.toMap()
                            var prefixBefore = 0f
                            val startIndex = ids.indexOf(persona.id).coerceAtLeast(0)
                            for (index in 0 until startIndex) {
                                prefixBefore += (heights[ids[index]] ?: fallbackHeight) + spacingPx
                            }
                            draggingId = persona.id
                            dragOffsetY = 0f
                            dragStartCenterY = draggedRect.center.y
                            dragStackTop = draggedRect.top - prefixBefore
                            dragSpacing = spacingPx
                            dragHeights = heights
                            dragFallbackHeight = fallbackHeight
                            dragOriginalIds = ids
                            localOrder = ids
                        }
                    }
                },
                onDrag = { deltaY ->
                    val draggedId = draggingId
                    if (draggedId != null) {
                        dragOffsetY += deltaY
                        val targetCenterY = dragStartCenterY + dragOffsetY
                        val newOrder = reorderIdsBySlotCenters(
                            currentIds = localOrder,
                            draggedId = draggedId,
                            draggedCenterY = targetCenterY,
                            stackTop = dragStackTop,
                            heights = dragHeights,
                            spacing = dragSpacing,
                            fallbackHeight = dragFallbackHeight,
                        )
                        if (newOrder != localOrder) localOrder = newOrder
                    }
                },
                onDragEnd = {
                    val draggedId = draggingId
                    if (draggedId != null) {
                        val finalOrder = localOrder
                        val originalOrder = dragOriginalIds
                        val slotCenters = computeSlotCenters(
                            finalOrder,
                            dragStackTop,
                            dragHeights,
                            dragSpacing,
                            dragFallbackHeight,
                        )
                        val finalSlotCenter = slotCenters[draggedId] ?: (dragStartCenterY + dragOffsetY)
                        val targetOffset = finalSlotCenter - dragStartCenterY
                        val startOffset = dragOffsetY
                        if (finalOrder != originalOrder) {
                            awaitingOrderCommit = true
                            onReorder(finalOrder)
                        }
                        // 松手后从当前手指位置弹簧滑回最终槽位，避免跳变；期间继续保持最上层。
                        scope.launch {
                            val animation = Animatable(startOffset)
                            animation.animateTo(
                                targetValue = targetOffset,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ) {
                                dragOffsetY = value
                            }
                            dragOffsetY = 0f
                            draggingId = null
                            dragOriginalIds = emptyList()
                        }
                    }
                },
                onDragCancel = {
                    if (draggingId == persona.id) {
                        localOrder = dragOriginalIds
                        draggingId = null
                        dragOffsetY = 0f
                        dragOriginalIds = emptyList()
                    }
                },
            )
        }
        item {
            OutlinedButton(
                onClick = onCreateCustom,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) { Text("自定义人格（问卷 → 试演 → 对照）") }
        }
        item {
            TextButton(
                onClick = onRestoreDefaults,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) { Text("恢复默认人格") }
        }
    }

    pendingDelete?.let { persona ->
        ConfirmDialog(
            title = "删除「${persona.name}」？",
            text = "聊天记录和记忆都会保留，只删除这个角色；若删除的是当前启用人格，会自动启用剩下的第一个。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                pendingDelete = null
                onDeleteCustom(persona)
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonaCard(
    persona: Persona,
    active: Boolean,
    milestone: String?,
    dragging: Boolean,
    translationY: Float,
    itemModifier: Modifier,
    onBoundsChanged: (Rect) -> Unit,
    onOpen: () -> Unit,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    var actionMenuOpen by remember { mutableStateOf(false) }
    var pressPosition by remember { mutableStateOf(Offset.Zero) }

    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    Box(
        modifier = itemModifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .zIndex(if (dragging) 2f else 0f)
            // 测量放在 graphicsLayer 外层：拿到的是槽位布局位置，不含跟手平移量。
            .onGloballyPositioned { coordinates -> onBoundsChanged(coordinates.boundsInRoot()) }
            .graphicsLayer { this.translationY = if (dragging) translationY else 0f },
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(persona.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressPosition = down.position
                        val longPress = awaitLongPressOrCancellation(down.id)
                        if (longPress == null) {
                            // 短按：手指在原位抬起且未被滚动/其他手势消费时，立即进入角色详情。
                            val upChange = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (upChange != null && !upChange.pressed && !upChange.isConsumed) {
                                currentOnOpen()
                            }
                            return@awaitEachGesture
                        }
                        // 长按达到约 0.4s：手指不动也立即在按压位置弹出操作菜单。
                        actionMenuOpen = true
                        var isDragging = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val distance = (change.position - down.position).getDistance()
                            if (!isDragging && distance > viewConfiguration.touchSlop) {
                                // 长按后手指移动：收起菜单并进入拖拽排序。
                                isDragging = true
                                actionMenuOpen = false
                                currentOnDragStart()
                            }
                            if (isDragging) {
                                currentOnDrag(change.positionChange().y)
                                change.consume()
                            }
                        }
                        if (isDragging) currentOnDragEnd() else currentOnDragCancel()
                    }
                },
            colors = CardDefaults.cardColors(
                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
            ),
            shape = MaterialTheme.shapes.large,
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(persona.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (active) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    "使用中",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (persona.tagline.isNotBlank()) {
                        Text(persona.tagline, style = MaterialTheme.typography.bodyMedium)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TagChip(if (persona.isPreset) "预置" else "自定义")
                        milestone?.let { TagChip(it) }
                        TagChip(if (persona.relationshipEnabled) "感情发展开" else "感情发展关")
                    }
                }
                // 右侧头像只展示；更换 / 恢复默认头像统一收进人物详情页的资料 tab。
                PersonaAvatar(
                    persona = persona,
                    size = 56.dp,
                )
            }
        }

        // 长按操作菜单：锚定在手指按下的位置，Material3 会自动收进屏幕可见范围。
        if (actionMenuOpen) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(pressPosition.x.roundToInt(), pressPosition.y.roundToInt()) }
                    .size(0.dp),
            ) {
                DropdownMenu(
                    expanded = actionMenuOpen,
                    onDismissRequest = { actionMenuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (active) "已启用" else "启用") },
                        enabled = !active,
                        onClick = {
                            actionMenuOpen = false
                            onActivate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("编辑信息") },
                        onClick = {
                            actionMenuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("删除") },
                        onClick = {
                            actionMenuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ContactsRoute(
    viewModel: ContactsViewModel,
    onOpenPersona: (String) -> Unit,
    onCreateCustom: () -> Unit,
    onEditCustom: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    ContactsScreen(
        state = state,
        onActivate = { id ->
            viewModel.activate(id)
            val name = state.personas.firstOrNull { it.id == id }?.name.orEmpty()
            scope.launch { snackbarHostState.showSnackbar("已切换到 $name，聊天记录保持不变") }
        },
        onOpenPersona = onOpenPersona,
        onCreateCustom = onCreateCustom,
        onEditCustom = onEditCustom,
        onDeleteCustom = { persona ->
            viewModel.deletePersona(persona) {
                scope.launch { snackbarHostState.showSnackbar("已删除「${persona.name}」") }
            }
        },
        onReorder = viewModel::reorderPersonas,
        onRestoreDefaults = {
            viewModel.restoreDefaultPersonas {
                scope.launch { snackbarHostState.showSnackbar("已恢复缺失的默认人格（已存在的不会覆盖）") }
            }
        },
        modifier = modifier,
    )
}
