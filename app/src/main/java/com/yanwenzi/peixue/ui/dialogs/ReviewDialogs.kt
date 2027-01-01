package com.yanwenzi.peixue.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.Dream
import com.yanwenzi.peixue.domain.model.ExpressionReviewAction
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.ExpressionRuleState
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.domain.model.MemoryLevel
import com.yanwenzi.peixue.ui.util.displayName
import com.yanwenzi.peixue.ui.util.formatDateTime
import com.yanwenzi.peixue.ui.util.formatPercent

/**
 * F7 表达学习审核：候选详情 + 采纳 / 拒绝 / 编辑 / 重审 / 退休。
 * 编辑后按契约走 [ExpressionReviewAction.EDIT] 并带上改过的规则。
 */
@Composable
fun ExpressionReviewDialog(
    rule: ExpressionRule,
    onDismiss: () -> Unit,
    onAction: (ExpressionReviewAction, ExpressionRule?) -> Unit,
) {
    var editing by rememberSaveable(rule.id) { mutableStateOf(false) }
    var observation by rememberSaveable(rule.id) { mutableStateOf(rule.observation) }
    var proposal by rememberSaveable(rule.id) { mutableStateOf(rule.proposal) }
    var situation by rememberSaveable(rule.id) { mutableStateOf(rule.situation) }
    var pattern by rememberSaveable(rule.id) { mutableStateOf(rule.pattern) }
    var avoid by rememberSaveable(rule.id) { mutableStateOf(rule.avoid) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("表达学习候选")
                Text(
                    "${rule.dimension.displayName()} · ${rule.kind.displayName()} · ${rule.state.displayName()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (editing) {
                    OutlinedTextField(
                        value = observation,
                        onValueChange = { observation = it },
                        label = { Text("观察（学到了什么）") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = proposal,
                        onValueChange = { proposal = it },
                        label = { Text("建议（怎么用）") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = situation,
                        onValueChange = { situation = it },
                        label = { Text("适用情境") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text("句式 / 写法") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = avoid,
                        onValueChange = { avoid = it },
                        label = { Text("要避免") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    DetailBlock("观察", rule.observation)
                    DetailBlock("建议", rule.proposal)
                    if (rule.situation.isNotBlank()) DetailBlock("适用情境", rule.situation)
                    if (rule.pattern.isNotBlank()) DetailBlock("句式 / 写法", rule.pattern)
                    if (rule.avoid.isNotBlank()) DetailBlock("要避免", rule.avoid)
                    val applicability = buildList {
                        if (rule.applicability.keywords.isNotEmpty()) add("关键词：${rule.applicability.keywords.joinToString("、")}")
                        if (rule.applicability.intents.isNotEmpty()) add("意图：${rule.applicability.intents.joinToString("、")}")
                        if (rule.applicability.emotionGates.isNotEmpty()) add("情绪：${rule.applicability.emotionGates.joinToString("、")}")
                        if (rule.applicability.relationshipStages.isNotEmpty()) {
                            add("关系阶段：${rule.applicability.relationshipStages.joinToString("、") { it.displayName() }}")
                        }
                    }
                    if (applicability.isNotEmpty()) {
                        DetailBlock("适用范围", applicability.joinToString("\n"))
                    }
                    Text(
                        "置信度 ${formatPercent(rule.confidence)} · 已注入 ${rule.injectionCount} 次",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (rule.evidenceHandles.isNotEmpty()) {
                        Text(
                            "证据句柄：${rule.evidenceHandles.joinToString("、")}（不保存原话）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (editing) {
                Button(
                    onClick = {
                        onAction(
                            ExpressionReviewAction.EDIT,
                            rule.copy(
                                observation = observation.trim(),
                                proposal = proposal.trim(),
                                situation = situation.trim(),
                                pattern = pattern.trim(),
                                avoid = avoid.trim(),
                            ),
                        )
                    },
                    enabled = observation.isNotBlank() && proposal.isNotBlank(),
                ) { Text("保存并采纳") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (rule.state) {
                        ExpressionRuleState.PENDING, ExpressionRuleState.RECONSIDER -> {
                            Button(onClick = { onAction(ExpressionReviewAction.ADOPT, null) }) { Text("采纳") }
                        }

                        ExpressionRuleState.ADOPTED -> {
                            Button(onClick = { onAction(ExpressionReviewAction.RETIRE, null) }) { Text("退休") }
                        }

                        ExpressionRuleState.REJECTED, ExpressionRuleState.RETIRED -> {
                            Button(onClick = { onAction(ExpressionReviewAction.RECONSIDER, null) }) { Text("重审") }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (editing) {
                TextButton(onClick = { editing = false }) { Text("取消") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { editing = true }) { Text("编辑") }
                    if (rule.state == ExpressionRuleState.PENDING || rule.state == ExpressionRuleState.RECONSIDER) {
                        TextButton(onClick = { onAction(ExpressionReviewAction.REJECT, null) }) { Text("拒绝") }
                    }
                    if (rule.state == ExpressionRuleState.ADOPTED) {
                        TextButton(onClick = { onAction(ExpressionReviewAction.RECONSIDER, null) }) { Text("重审") }
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
            }
        },
    )
}

@Composable
private fun DetailBlock(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 记忆新增 / 编辑。 */
@Composable
fun MemoryEditDialog(
    memory: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (content: String, keywords: List<String>, level: MemoryLevel, importance: Float) -> Unit,
) {
    var content by rememberSaveable(memory?.id) { mutableStateOf(memory?.content.orEmpty()) }
    var keywords by rememberSaveable(memory?.id) { mutableStateOf(memory?.keywords?.joinToString("、").orEmpty()) }
    var level by rememberSaveable(memory?.id) { mutableStateOf(memory?.level ?: MemoryLevel.STABLE) }
    var importance by rememberSaveable(memory?.id) { mutableStateOf(memory?.importance ?: 0.5f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (memory == null) "手动添加记忆" else "编辑记忆") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("内容") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = keywords,
                    onValueChange = { keywords = it },
                    label = { Text("关键词（顿号分隔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("层级", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoryLevel.entries.forEach { item ->
                        FilterChip(
                            selected = level == item,
                            onClick = { level = item },
                            label = { Text(item.displayName()) },
                        )
                    }
                }
                Text("重要度 ${formatPercent(importance)}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = importance,
                    onValueChange = { importance = it },
                    valueRange = 0f..1f,
                    steps = 9,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        content.trim(),
                        keywords.split("、", ",", "，").map(String::trim).filter(String::isNotEmpty),
                        level,
                        importance,
                    )
                },
                enabled = content.isNotBlank(),
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 日记编辑 / 手写。 */
@Composable
fun DiaryEditDialog(
    entry: DiaryEntry?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var text by rememberSaveable(entry?.id) { mutableStateOf(entry?.text.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entry == null) "写一篇日记" else "编辑日记") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry != null) {
                    Text(
                        "${entry.date} · ${if (entry.source.name == "AI") "AI 写的" else "你写的"}${if (entry.edited) " · 已编辑" else ""}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text) }, enabled = text.isNotBlank()) { Text("保存") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

/** 梦境查看（只读，不主动推）。 */
@Composable
fun DreamDetailDialog(dream: Dream, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("小梦 · ${dream.date}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(dream.text, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "写于 ${formatDateTime(dream.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

private val EMOTION_LABELS = listOf("平静", "专注", "疲惫", "焦虑", "开心", "烦躁")

/** 轻量情绪记录：并入日记页。 */
@Composable
fun EmotionLogDialog(
    onDismiss: () -> Unit,
    onSave: (valence: Float, labels: List<String>, note: String) -> Unit,
) {
    var valence by rememberSaveable { mutableStateOf(0f) }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }
    var note by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("记一下现在的感觉") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when {
                        valence > 0.3f -> "偏正向 ${"%.1f".format(valence)}"
                        valence < -0.3f -> "偏低落 ${"%.1f".format(valence)}"
                        else -> "差不多中性 ${"%.1f".format(valence)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                )
                Slider(value = valence, onValueChange = { valence = it }, valueRange = -1f..1f, steps = 8)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    EMOTION_LABELS.take(3).forEach { label ->
                        FilterChip(
                            selected = label in selected,
                            onClick = { selected = if (label in selected) selected - label else selected + label },
                            label = { Text(label) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    EMOTION_LABELS.drop(3).forEach { label ->
                        FilterChip(
                            selected = label in selected,
                            onClick = { selected = if (label in selected) selected - label else selected + label },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("想补一句吗（可空）") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(valence, selected.toList(), note.trim()) }) { Text("记下来") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
