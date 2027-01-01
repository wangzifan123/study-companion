package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.ui.components.*
import com.yanwenzi.peixue.ui.state.MessageUiState

@Composable
fun MessageScreen(
    state: MessageUiState,
    onTaskToggle: (TaskItem) -> Unit = {},
    onTaskSelect: (TaskItem) -> Unit = {},
    onMessageClick: (Message) -> Unit = {},
    onOverwhelmed: () -> Unit = {},
    onStopToday: () -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MainScreenHeader("消息", "今天的节奏，由你自己决定") }
        item { ScreenStatus(state) }
        item {
            SectionCard("今日学习", Modifier.padding(horizontal = 16.dp)) {
                Text(state.plan?.text ?: "今天还没有计划，可以先从一件小事开始。")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("已专注", "${state.stats?.todayMinutes ?: 0} 分钟", Modifier.weight(1f))
                    StatTile("番茄钟", "${state.stats?.pomodoroCount ?: 0} 轮", Modifier.weight(1f))
                    StatTile("计划完成", "${((state.stats?.planCompletionRate ?: 0f) * 100).toInt()}%", Modifier.weight(1f))
                }
                state.activeSession?.let { session ->
                    Text(
                        "番茄ToDo 进行中 · 剩余约 ${((session.remainingSeconds ?: 0) + 59) / 60} 分钟",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOverwhelmed, modifier = Modifier.weight(1f)) { Text("学不动了") }
                    TextButton(onClick = onStopToday, modifier = Modifier.weight(1f)) { Text("今天到此为止") }
                }
            }
        }
        item {
            SectionCard("今日待办", Modifier.padding(horizontal = 16.dp)) {
                if (state.tasks.isEmpty()) Text("暂无待办，去聊天里和我一起定计划吧。")
            }
        }
        items(state.tasks, key = { it.id }) { task ->
            TaskRow(
                task,
                onToggle = { onTaskToggle(task) },
                onSelect = { onTaskSelect(task) },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            Text("AI 的消息", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
        }
        items(state.aiMessages, key = { it.id }) { message ->
            ListItem(
                headlineContent = { Text(message.content, maxLines = 2) },
                supportingContent = { Text(formatTime(message.createdAt)) },
                modifier = Modifier.clickable { onMessageClick(message) }.padding(horizontal = 8.dp),
            )
        }
    }
}
