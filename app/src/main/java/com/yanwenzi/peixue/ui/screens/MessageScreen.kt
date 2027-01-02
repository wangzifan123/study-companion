package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.TaskItem
import com.yanwenzi.peixue.domain.model.TaskStatus
import com.yanwenzi.peixue.ui.components.AddTaskRow
import com.yanwenzi.peixue.ui.components.AiMessageRow
import com.yanwenzi.peixue.ui.components.ConfirmDialog
import com.yanwenzi.peixue.ui.components.EmptyState
import com.yanwenzi.peixue.ui.components.MainScreenHeader
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.SectionCard
import com.yanwenzi.peixue.ui.components.StatTile
import com.yanwenzi.peixue.ui.components.TaskRow
import com.yanwenzi.peixue.ui.state.MessageUiState
import com.yanwenzi.peixue.ui.util.formatDayLabel
import com.yanwenzi.peixue.ui.util.formatMinutes
import com.yanwenzi.peixue.ui.util.formatPercent
import com.yanwenzi.peixue.ui.util.formatRemaining
import com.yanwenzi.peixue.ui.viewmodel.MessageViewModel
import java.time.ZoneId

/**
 * 消息页：顶部「今日学习」状态条 → 上半今日待办 → 下半 AI 消息时间线。
 */
@Composable
fun MessageScreen(
    state: MessageUiState,
    onTaskToggle: (TaskItem) -> Unit = {},
    onTaskSelect: (TaskItem) -> Unit = {},
    onTaskAdd: (String) -> Unit = {},
    onTaskEdit: (TaskItem) -> Unit = {},
    onTaskDelete: (TaskItem) -> Unit = {},
    onMessageClick: (Message) -> Unit = {},
    onOverwhelmed: () -> Unit = {},
    onStopToday: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var newTaskTitle by rememberSaveable { mutableStateOf("") }
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var confirmStop by remember { mutableStateOf(false) }

    val grouped = remember(state.aiMessages) {
        state.aiMessages.groupBy { it.createdAt.atZone(ZoneId.systemDefault()).toLocalDate() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MainScreenHeader("消息") }
        item { ScreenStatus(state) }
        item {
            TodayStatusCard(
                state = state,
                onOverwhelmed = onOverwhelmed,
                onStopToday = { confirmStop = true },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item {
            SectionCard(
                title = "今日待办",
                modifier = Modifier.padding(horizontal = 16.dp),
                trailing = {
                    Text(
                        "${state.tasks.count { it.status == TaskStatus.DONE }} / ${state.tasks.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                if (state.tasks.isEmpty()) {
                    Text(
                        "还没有待办。可以让 AI 帮你定计划，也可以直接手动加一项。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    state.tasks.forEach { task ->
                        TaskRow(
                            task = task,
                            onToggle = { onTaskToggle(task) },
                            onSelectForRound = { onTaskSelect(task) },
                            onEdit = { editingTask = task },
                            onDelete = { onTaskDelete(task) },
                        )
                    }
                }
                AddTaskRow(
                    value = newTaskTitle,
                    onValueChange = { newTaskTitle = it },
                    onAdd = {
                        onTaskAdd(newTaskTitle)
                        newTaskTitle = ""
                    },
                )
            }
        }
        item {
            Text(
                "AI 的消息",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (state.aiMessages.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.NotificationsNone,
                    title = "今天 AI 还没主动找你",
                    description = "开始学习后，探班和复盘提醒会出现在这里。",
                )
            }
        } else {
            grouped.entries.sortedByDescending { it.key }.forEach { (date, messages) ->
                item(key = "day-$date") {
                    Text(
                        formatDayLabel(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
                items(messages, key = { it.id }) { message ->
                    AiMessageRow(message = message, onClick = { onMessageClick(message) })
                }
            }
        }
    }

    editingTask?.let { task ->
        TaskEditDialog(
            task = task,
            onDismiss = { editingTask = null },
            onConfirm = { updated ->
                onTaskEdit(updated)
                editingTask = null
            },
        )
    }

    if (confirmStop) {
        ConfirmDialog(
            title = "今天到此为止？",
            text = "AI 会陪你做 3–5 分钟的长复盘，并把今天的总结记进记忆。",
            confirmLabel = "结束今天",
            onConfirm = {
                confirmStop = false
                onStopToday()
            },
            onDismiss = { confirmStop = false },
        )
    }
}

@Composable
private fun TodayStatusCard(
    state: MessageUiState,
    onOverwhelmed: () -> Unit,
    onStopToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.activeSession
    SectionCard(title = "今日学习", modifier = modifier) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = if (session != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                if (session != null) {
                    "番茄ToDo 进行中 · 剩余 ${formatRemaining(session.remainingSeconds)}"
                } else {
                    "现在没有进行中的番茄钟"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (session != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Text(
            state.plan?.text ?: "今天还没有总计划。先挑一件 25 分钟能做完的小事就好。",
            style = MaterialTheme.typography.bodyMedium,
        )
        state.roundTask?.let { task ->
            Text(
                "本轮：${task.title}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("已专注", formatMinutes(state.stats?.todayMinutes ?: 0), Modifier.weight(1f))
            StatTile("番茄钟", "${state.stats?.pomodoroCount ?: state.todayRecords.size} 轮", Modifier.weight(1f))
            StatTile("计划完成", formatPercent(state.stats?.planCompletionRate ?: 0f), Modifier.weight(1f))
        }
        if (state.isSyncingTomato) {
            Text(
                "正在同步番茄ToDo…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (state.syncError != null) {
            Text(
                "番茄ToDo 同步失败：${state.syncError}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onOverwhelmed, modifier = Modifier.weight(1f)) { Text("学不动了") }
            OutlinedButton(onClick = onStopToday, modifier = Modifier.weight(1f)) { Text("今天到此为止") }
        }
    }
}

@Composable
private fun TaskEditDialog(
    task: TaskItem,
    onDismiss: () -> Unit,
    onConfirm: (TaskItem) -> Unit,
) {
    var title by rememberSaveable(task.id) { mutableStateOf(task.title) }
    var minutes by rememberSaveable(task.id) { mutableStateOf(task.estimatedMinutes?.toString().orEmpty()) }
    var note by rememberSaveable(task.id) { mutableStateOf(task.note) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑待办") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("内容") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it.filter(Char::isDigit).take(4) },
                    label = { Text("预计分钟（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        task.copy(
                            title = title.trim().ifBlank { task.title },
                            estimatedMinutes = minutes.toIntOrNull(),
                            note = note.trim(),
                        ),
                    )
                },
                enabled = title.isNotBlank(),
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun MessageRoute(
    viewModel: MessageViewModel,
    onOpenChat: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val deleted by viewModel.recentlyDeleted.collectAsStateWithLifecycle()

    LaunchedEffect(deleted?.id) {
        val task = deleted ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "已删除「${task.title}」",
            actionLabel = "撤销",
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete()
    }

    MessageScreen(
        state = state,
        onTaskToggle = viewModel::toggleTask,
        onTaskSelect = viewModel::selectForRound,
        onTaskAdd = { viewModel.addTask(it) },
        onTaskEdit = viewModel::updateTask,
        onTaskDelete = viewModel::deleteTask,
        onMessageClick = { onOpenChat() },
        onOverwhelmed = {
            viewModel.sendOverwhelmed()
            onOpenChat()
        },
        onStopToday = {
            viewModel.sendStopToday()
            onOpenChat()
        },
        modifier = modifier,
    )
}
