package com.yanwenzi.peixue.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.ResponseLength
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.SectionCard
import com.yanwenzi.peixue.ui.state.CustomPersonaUiState

private val PREVIEW_PROMPTS = listOf(
    "今天有点学不动了。",
    "这一轮我提前做完了，还要加量吗？",
    "我一直在想，学这些到底有什么意义。",
)

/**
 * 自定义人格（F2/F5）：问卷 → 试演 → 对照。
 * 试演内容在本地按当前设定即时生成，不发任何请求。
 */
@Composable
fun CustomPersonaScreen(
    state: CustomPersonaUiState,
    onDraftChange: ((Persona) -> Persona) -> Unit = {},
    onStepChange: (Int) -> Unit = {},
    onSave: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val draft = state.draft
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                if (draft?.name.isNullOrBlank()) "自定义人格" else "编辑「${draft?.name}」",
                style = MaterialTheme.typography.titleLarge,
            )
        }
        ScreenStatus(state)
        if (draft == null) {
            Spacer(Modifier.height(24.dp))
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("① 问卷", "② 试演", "③ 对照").forEachIndexed { index, label ->
                FilterChip(
                    selected = state.step == index,
                    onClick = { onStepChange(index) },
                    label = { Text(label) },
                )
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state.step) {
                0 -> questionnaire(draft, onDraftChange)
                1 -> rehearsal(draft)
                else -> comparison(draft, state.presets)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.step > 0) {
                OutlinedButton(onClick = { onStepChange(state.step - 1) }, modifier = Modifier.weight(1f)) {
                    Text("上一步")
                }
            }
            if (state.step < 2) {
                Button(onClick = { onStepChange(state.step + 1) }, modifier = Modifier.weight(1f)) {
                    Text("下一步")
                }
            } else {
                Button(
                    onClick = onSave,
                    enabled = state.canSave && !state.isSaving,
                    modifier = Modifier.weight(1f),
                ) { Text(if (state.isSaving) "保存中…" else "保存并使用") }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.questionnaire(
    draft: Persona,
    onDraftChange: ((Persona) -> Persona) -> Unit,
) {
    item {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { value -> onDraftChange { it.copy(name = value) } },
            label = { Text("名字") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        OutlinedTextField(
            value = draft.tagline,
            onValueChange = { value -> onDraftChange { it.copy(tagline = value) } },
            label = { Text("一句话介绍") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        OutlinedTextField(
            value = draft.style.tone,
            onValueChange = { value -> onDraftChange { it.copy(style = it.style.copy(tone = value)) } },
            label = { Text("说话语气") },
            placeholder = { Text("自然、亲切 / 直接、利落") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        OutlinedTextField(
            value = draft.style.addressForUser,
            onValueChange = { value -> onDraftChange { it.copy(style = it.style.copy(addressForUser = value)) } },
            label = { Text("怎么称呼你") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("回复长度", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ResponseLength.entries.forEach { length ->
                    FilterChip(
                        selected = draft.style.responseLength == length,
                        onClick = { onDraftChange { it.copy(style = it.style.copy(responseLength = length)) } },
                        label = {
                            Text(
                                when (length) {
                                    ResponseLength.SHORT -> "短"
                                    ResponseLength.ADAPTIVE -> "看情况"
                                    ResponseLength.DETAILED -> "详细"
                                },
                            )
                        },
                    )
                }
            }
        }
    }
    item {
        OutlinedTextField(
            value = draft.style.catchphrases.joinToString("、"),
            onValueChange = { value ->
                onDraftChange {
                    it.copy(
                        style = it.style.copy(
                            catchphrases = value.split("、", ",", "，").map(String::trim).filter(String::isNotEmpty),
                        ),
                    )
                }
            },
            label = { Text("口头禅（顿号分隔）") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        OutlinedTextField(
            value = draft.systemPrompt,
            onValueChange = { value -> onDraftChange { it.copy(systemPrompt = value) } },
            label = { Text("人格提示词") },
            placeholder = { Text("你是……；监督学习为主，不评判、不逼迫。") },
            minLines = 5,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        InfoBanner("人格提示词会作为固定前缀发给模型；同一人格跨轮逐字不变，方便缓存。")
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.rehearsal(draft: Persona) {
    item {
        InfoBanner("下面是按当前设定在本地即时生成的示意，不会发送任何请求。")
    }
    PREVIEW_PROMPTS.forEach { prompt ->
        item(key = "prompt-$prompt") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        previewReply(draft, prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.comparison(
    draft: Persona,
    presets: List<Persona>,
) {
    item {
        InfoBanner("和预置人格对照一下，确认这就是你想要的说话方式。")
    }
    item(key = "draft") {
        ComparisonCard(title = "你的设定", persona = draft, highlighted = true)
    }
    presets.forEach { preset ->
        item(key = preset.id) {
            ComparisonCard(title = "预置 · ${preset.name}", persona = preset, highlighted = false)
        }
    }
}

@Composable
private fun ComparisonCard(title: String, persona: Persona, highlighted: Boolean) {
    SectionCard(title = title) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonaAvatar(persona, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(persona.name.ifBlank { "（未命名）" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    persona.tagline.ifBlank { "（没有一句话介绍）" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            "语气：${persona.style.tone.ifBlank { "未设置" }} · 称呼：${persona.style.addressForUser} · 长度：${persona.style.responseLength.name}",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            previewReply(persona, PREVIEW_PROMPTS.first()),
            style = MaterialTheme.typography.bodyMedium,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 本地示意回复：只反映语气、称呼、口头禅与长度，不调用模型。 */
internal fun previewReply(persona: Persona, prompt: String): String {
    val opener = persona.style.catchphrases.firstOrNull()?.let { "$it，" } ?: ""
    val address = persona.style.addressForUser.ifBlank { "你" }
    val body = when {
        prompt.contains("学不动") -> "${opener}${address}今天不用硬撑。先共情一下，再从「再学 10 分钟 / 换一科 / 休息 5 分钟 / 今天到此为止」里挑一个就好。"
        prompt.contains("加量") -> "${opener}先别急着加量。把这一轮记下来，我们看今天的完成率再决定。"
        else -> "${opener}这个问题没有标准答案，我们边学边找。"
    }
    return when (persona.style.responseLength) {
        ResponseLength.SHORT -> body.substringBefore("。") + "。"
        ResponseLength.ADAPTIVE -> body
        ResponseLength.DETAILED -> body + "我会一直在这边陪着，做完一步跟我说一声。"
    }
}

@Composable
fun CustomPersonaRoute(
    viewModel: com.yanwenzi.peixue.ui.viewmodel.CustomPersonaViewModel,
    onSaved: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CustomPersonaScreen(
        state = state,
        onDraftChange = viewModel::updateDraft,
        onStepChange = viewModel::setStep,
        onSave = { viewModel.save(onSaved) },
        onBack = onBack,
        modifier = modifier,
    )
}
