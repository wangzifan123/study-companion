package com.yanwenzi.peixue.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.ui.components.ConfirmDialog
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.MainScreenHeader
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.TagChip
import com.yanwenzi.peixue.ui.state.ContactsUiState
import com.yanwenzi.peixue.ui.util.displayName
import com.yanwenzi.peixue.ui.util.reorderIdsByCenter
import com.yanwenzi.peixue.ui.viewmodel.ContactsViewModel
import kotlinx.coroutines.launch

/**
 * 联系人：人格列表（预置 + 自定义），点进去是角色页的 4 个 tab。
 * 交互：短按进入角色页；长按不动弹操作菜单（启用 / 编辑信息 / 删除）；
 * 长按后移动进入拖拽排序（松手保存顺序）。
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
    onPickAvatar: (Persona) -> Unit = {},
    onResetAvatar: (Persona) -> Unit = {},
    onReorder: (List<String>) -> Unit = {},
    onRestoreDefaults: () -> Unit = {},
) {
    var pendingDelete by remember { mutableStateOf<Persona?>(null) }

    // 拖拽排序状态：被拖卡片的 id、手指位移、拖拽开始时各卡片的屏幕位置。
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    var dragStartCenterY by remember { mutableFloatStateOf(0f) }
    val personas by rememberUpdatedState(state.personas)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MainScreenHeader("联系人", "同一套记忆，不同的相处方式") }
        item { ScreenStatus(state) }
        item {
            InfoBanner(
                "同一时间只启用一个人格。切换后聊天记录共用，关系进度各自独立。" +
                    "长按卡片可启用 / 编辑 / 删除，长按后上下拖动可排序。",
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        items(state.personas, key = { it.id }) { persona ->
            PersonaCard(
                persona = persona,
                active = persona.id == state.activePersonaId,
                milestone = state.personaStates[persona.id]?.relationship?.milestone?.displayName(),
                dragging = draggingId == persona.id,
                dragOffsetY = if (draggingId == persona.id) dragOffsetY else 0f,
                onBoundsChanged = { rect -> cardBounds[persona.id] = rect },
                onOpen = { onOpenPersona(persona.id) },
                onActivate = { onActivate(persona.id) },
                onEdit = { onEditCustom(persona.id) },
                onDelete = { pendingDelete = persona },
                onPickAvatar = { onPickAvatar(persona) },
                onResetAvatar = { onResetAvatar(persona) },
                onDragStart = {
                    draggingId = persona.id
                    dragOffsetY = 0f
                    dragStartCenterY = cardBounds[persona.id]?.center?.y ?: 0f
                },
                onDrag = { deltaY -> dragOffsetY += deltaY },
                onDragEnd = {
                    val current = personas
                    val draggedId = draggingId
                    if (draggedId != null) {
                        val draggedCenter = dragStartCenterY + dragOffsetY
                        val centerById = cardBounds.mapValues { it.value.center.y }
                        val newIds = reorderIdsByCenter(current.map { it.id }, draggedId, draggedCenter, centerById)
                        if (newIds != current.map { it.id }) onReorder(newIds)
                    }
                    draggingId = null
                    dragOffsetY = 0f
                },
                onDragCancel = {
                    draggingId = null
                    dragOffsetY = 0f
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
    dragOffsetY: Float,
    onBoundsChanged: (Rect) -> Unit,
    onOpen: () -> Unit,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPickAvatar: () -> Unit,
    onResetAvatar: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    var actionMenuOpen by remember { mutableStateOf(false) }
    var avatarMenuOpen by remember { mutableStateOf(false) }

    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) dragOffsetY else 0f }
            .onGloballyPositioned { coordinates -> onBoundsChanged(coordinates.boundsInRoot()) },
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(persona.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val longPress = awaitLongPressOrCancellation(down.id)
                        if (longPress == null) {
                            // 未到长按时间：如果抬手前没被列表滚动/取消，就是短按进入角色详情。
                            val up = waitForUpOrCancellation()
                            if (up != null) currentOnOpen()
                            return@awaitEachGesture
                        }
                        // 长按达到约 0.4s：手指不动也立即弹出操作菜单。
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
                // 右侧头像：点击只弹头像菜单（更换 / 恢复默认）。
                Box {
                    PersonaAvatar(
                        persona = persona,
                        size = 56.dp,
                        onClick = { avatarMenuOpen = true },
                    )
                    DropdownMenu(
                        expanded = avatarMenuOpen,
                        onDismissRequest = { avatarMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("更换头像") },
                            onClick = {
                                avatarMenuOpen = false
                                onPickAvatar()
                            },
                        )
                        if (!persona.avatarUri.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("恢复默认头像") },
                                onClick = {
                                    avatarMenuOpen = false
                                    onResetAvatar()
                                },
                            )
                        }
                    }
                }
            }
        }

        // 长按操作菜单：启用（当前已启用显示为「已启用」禁用）、编辑信息、删除。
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
    val context = LocalContext.current
    var pendingAvatarPersona by remember { mutableStateOf<Persona?>(null) }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val persona = pendingAvatarPersona
        pendingAvatarPersona = null
        if (uri == null || persona == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        viewModel.updateAvatar(persona, uri.toString())
        scope.launch { snackbarHostState.showSnackbar("已更换「${persona.name}」的头像") }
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
        onPickAvatar = { persona ->
            pendingAvatarPersona = persona
            avatarLauncher.launch(arrayOf("image/*"))
        },
        onResetAvatar = { persona ->
            viewModel.updateAvatar(persona, null)
            scope.launch { snackbarHostState.showSnackbar("已恢复默认头像") }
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
