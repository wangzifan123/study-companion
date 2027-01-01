package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.DiarySource
import com.yanwenzi.peixue.domain.model.Dream
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.ui.components.EmotionCurve
import com.yanwenzi.peixue.ui.components.EmptyState
import com.yanwenzi.peixue.ui.components.SectionCard
import com.yanwenzi.peixue.ui.components.StatTile
import com.yanwenzi.peixue.ui.components.TagChip
import com.yanwenzi.peixue.ui.components.WeeklyMinutesChart
import com.yanwenzi.peixue.ui.state.PersonaDetailUiState
import com.yanwenzi.peixue.ui.util.displayName
import com.yanwenzi.peixue.ui.util.formatDate
import com.yanwenzi.peixue.ui.util.formatDateTime
import com.yanwenzi.peixue.ui.util.formatMinutes
import com.yanwenzi.peixue.ui.util.formatPercent
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun PersonaMemoryTab(
    state: PersonaDetailUiState,
    onQueryChange: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: (MemoryItem) -> Unit,
    onDelete: (MemoryItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = state.memoryQuery,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("搜索记忆") },
                singleLine = true,
                trailingIcon = {
                    if (state.memoryQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "清空搜索")
                        }
                    }
                },
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "共 ${state.memories.size} 条 · 跨人格共用",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onAdd) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("手动添加")
                }
            }
        }
        if (state.memories.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.Psychology,
                    title = if (state.memoryQuery.isBlank()) "还没有记忆" else "没有匹配的记忆",
                    description = "聊天里说过的事会自动被记住；你也可以手动加一条。",
                )
            }
        } else {
            items(state.memories, key = { it.id }) { memory ->
                MemoryCard(memory = memory, onEdit = { onEdit(memory) }, onDelete = { onDelete(memory) })
            }
        }
    }
}

@Composable
private fun MemoryCard(memory: MemoryItem, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(memory.content, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TagChip(memory.level.displayName())
                    TagChip("重要度 ${formatPercent(memory.importance)}")
                }
                if (memory.keywords.isNotEmpty()) {
                    Text(
                        memory.keywords.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "删除这条记忆")
            }
        }
    }
}

@Composable
fun PersonaDiaryTab(
    state: PersonaDetailUiState,
    onAddDiary: () -> Unit,
    onEditDiary: (DiaryEntry) -> Unit,
    onOpenDream: (Dream) -> Unit,
    onAddEmotion: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAddDiary, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Book, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("写一篇")
                }
                OutlinedButton(onClick = onAddEmotion, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Mood, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("记情绪")
                }
            }
        }
        item {
            SectionCard("情绪曲线") {
                EmotionCurve(state.emotionLogs.takeLast(14))
            }
        }
        item {
            Text("日记", style = MaterialTheme.typography.titleMedium)
        }
        if (state.diaryEntries.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.Book,
                    title = "还没有日记",
                    description = "AI 每天会自动写一篇，你也可以自己写。",
                )
            }
        } else {
            items(state.diaryEntries, key = { it.id }) { entry ->
                DiaryCard(entry = entry, onClick = { onEditDiary(entry) })
            }
        }
        item {
            Text("小梦", style = MaterialTheme.typography.titleMedium)
        }
        if (state.dreams.isEmpty()) {
            item {
                Text(
                    "AI 不在聊天时写的小梦会出现在这里，不会主动推给你。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.dreams, key = { it.id }) { dream ->
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenDream(dream) },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.NightsStay, contentDescription = null)
                        Column(Modifier.weight(1f)) {
                            Text(dream.text, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text(
                                formatDate(dream.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryCard(entry: DiaryEntry, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(formatDate(entry.date), style = MaterialTheme.typography.titleSmall)
                TagChip(if (entry.source == DiarySource.AI) "AI 写的" else "你写的")
                if (entry.edited) TagChip("已编辑")
            }
            Text(entry.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun PersonaStatsTab(state: PersonaDetailUiState) {
    val stats = state.stats
    val today = stats?.date ?: LocalDate.now()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("今日", formatMinutes(stats?.todayMinutes ?: 0), Modifier.weight(1f), highlighted = true)
                StatTile("本周", formatMinutes(stats?.weekMinutes ?: 0), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("连续", "${stats?.streakDays ?: 0} 天", Modifier.weight(1f))
                StatTile("番茄钟", "${stats?.pomodoroCount ?: 0} 轮", Modifier.weight(1f))
            }
        }
        item {
            SectionCard("计划完成率") {
                LinearProgressIndicator(
                    progress = { stats?.planCompletionRate ?: 0f },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                )
                Text(
                    "${stats?.completedTaskCount ?: 0} / ${stats?.totalTaskCount ?: 0} 项已完成 · ${formatPercent(stats?.planCompletionRate ?: 0f)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            SectionCard("近 7 天专注（番茄ToDo）") {
                WeeklyMinutesChart(records = state.pomodoroRecords, today = today)
            }
        }
        item {
            SectionCard("情绪曲线") {
                EmotionCurve(state.emotionLogs.takeLast(14))
            }
        }
        item {
            SectionCard("复盘") {
                if (state.reviews.isEmpty()) {
                    Text("还没有复盘记录。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    state.reviews.forEach { review ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "${review.kind.displayName()} · ${formatDateTime(review.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(review.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        item {
            SectionCard("最近的番茄钟") {
                if (state.pomodoroRecords.isEmpty()) {
                    Text("还没有同步到番茄ToDo 记录。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    state.pomodoroRecords.take(10).forEach { record ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(record.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    formatDateTime(record.startDate),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                "${record.minutes} 分钟 · ${record.completionPct}%",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}
