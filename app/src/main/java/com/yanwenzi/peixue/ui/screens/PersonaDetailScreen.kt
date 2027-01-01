package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.ui.components.*
import com.yanwenzi.peixue.ui.navigation.PersonaTab
import com.yanwenzi.peixue.ui.state.PersonaDetailUiState

@Composable
fun PersonaDetailScreen(
    state: PersonaDetailUiState,
    tab: PersonaTab,
    onTabChange: (PersonaTab) -> Unit = {},
    onBack: () -> Unit = {},
    onToggleRelationship: (Boolean) -> Unit = {},
    onReviewRule: (String, ExpressionReviewAction) -> Unit = { _, _ -> },
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            PersonaAvatar(state.persona)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(state.persona?.name ?: "角色", style = MaterialTheme.typography.titleLarge)
                Text(state.persona?.tagline.orEmpty(), style = MaterialTheme.typography.bodySmall)
            }
        }
        ScreenStatus(state)
        TabRow(selectedTabIndex = tab.ordinal) {
            PersonaTab.entries.forEach { item ->
                Tab(selected = tab == item, onClick = { onTabChange(item) }, text = { Text(item.label) })
            }
        }
        when (tab) {
            PersonaTab.PROFILE -> ProfileContent(state, onToggleRelationship, onReviewRule)
            PersonaTab.MEMORY -> MemoryContent(state)
            PersonaTab.DIARY -> DiaryContent(state)
            PersonaTab.STATS -> StatsContent(state)
        }
    }
}

@Composable
private fun ProfileContent(
    state: PersonaDetailUiState,
    onToggleRelationship: (Boolean) -> Unit,
    onReviewRule: (String, ExpressionReviewAction) -> Unit,
) {
    val relationship = state.personaState?.relationship ?: RelationshipState()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("关系与情绪") {
                RelationshipAxis("熟悉", relationship.familiarity)
                RelationshipAxis("信任", relationship.trust)
                RelationshipAxis("共鸣", relationship.resonance)
                Text("里程碑：${relationship.milestone.name} · 仅提示语气，不锁功能", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("感情发展", Modifier.weight(1f))
                    Switch(checked = state.persona?.relationshipEnabled == true, onCheckedChange = onToggleRelationship)
                }
            }
        }
        item {
            SectionCard("人格提示词") {
                Text(state.persona?.systemPrompt.orEmpty())
                Text("语气：${state.persona?.style?.tone.orEmpty()}", style = MaterialTheme.typography.bodySmall)
            }
        }
        items(state.pendingExpressionRules, key = { it.id }) { rule ->
            SectionCard("表达学习候选 · ${rule.dimension.name}") {
                Text(rule.observation)
                Text(rule.proposal, style = MaterialTheme.typography.bodyMedium)
                Text("置信度 ${(rule.confidence * 100).toInt()}% · 仅保存证据句柄", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onReviewRule(rule.id, ExpressionReviewAction.ADOPT) }) { Text("采纳") }
                    OutlinedButton(onClick = { onReviewRule(rule.id, ExpressionReviewAction.REJECT) }) { Text("拒绝") }
                    TextButton(onClick = { onReviewRule(rule.id, ExpressionReviewAction.RECONSIDER) }) { Text("重审") }
                }
            }
        }
    }
}

@Composable
private fun RelationshipAxis(label: String, value: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(40.dp))
        LinearProgressIndicator(progress = { (value / 100.0).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.weight(1f))
        Text("${value.toInt()}", Modifier.width(36.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MemoryContent(state: PersonaDetailUiState) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { OutlinedTextField(value = "", onValueChange = {}, label = { Text("搜索记忆") }, modifier = Modifier.fillMaxWidth()) }
        items(state.memories, key = { it.id }) { memory ->
            SectionCard(memory.level.name) {
                Text(memory.content)
                Text(memory.keywords.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DiaryContent(state: PersonaDetailUiState) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.diaryEntries, key = { it.id }) { entry ->
            SectionCard("${entry.date}${if (entry.edited) " · 已编辑" else ""}") { Text(entry.text) }
        }
        items(state.dreams, key = { it.id }) { dream ->
            SectionCard("小梦 · ${dream.date}") { Text(dream.text) }
        }
    }
}

@Composable
private fun StatsContent(state: PersonaDetailUiState) {
    val stats = state.stats
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("今日", "${stats?.todayMinutes ?: 0} 分钟", Modifier.weight(1f))
                StatTile("本周", "${stats?.weekMinutes ?: 0} 分钟", Modifier.weight(1f))
                StatTile("连续", "${stats?.streakDays ?: 0} 天", Modifier.weight(1f))
            }
        }
        item {
            SectionCard("计划完成率") {
                LinearProgressIndicator(progress = { stats?.planCompletionRate ?: 0f }, modifier = Modifier.fillMaxWidth())
                Text("${stats?.completedTaskCount ?: 0} / ${stats?.totalTaskCount ?: 0} 项已完成")
            }
        }
        item {
            SectionCard("近 7 次情绪记录") {
                stats?.emotionTrend?.takeLast(7)?.forEach { log ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(log.labels.joinToString().ifBlank { "情绪" }, Modifier.width(56.dp))
                        LinearProgressIndicator(
                            progress = { ((log.valence + 1f) / 2f).coerceIn(0f, 1f) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        items(state.reviews, key = { it.id }) { review ->
            SectionCard(review.kind.name) { Text(review.text) }
        }
    }
}
