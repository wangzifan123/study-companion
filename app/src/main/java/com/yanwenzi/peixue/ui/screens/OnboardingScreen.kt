package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.ui.components.*
import com.yanwenzi.peixue.ui.state.OnboardingUiState

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onStateChange: (OnboardingUiState) -> Unit = {},
    onFinish: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("第一次，先认识一下", style = MaterialTheme.typography.headlineMedium)
        Text("第 ${state.step + 1} / 4 步 · 中断后可以继续", style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(progress = { (state.step + 1) / 4f }, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp))
        ScreenStatus(state)
        Box(Modifier.weight(1f)) {
            when (state.step) {
                0 -> ApiStep(state.api) { onStateChange(state.copy(api = it)) }
                1 -> PersonaStep(state) { onStateChange(state.copy(selectedPersonaId = it)) }
                2 -> PermissionStep(state, onStateChange)
                else -> ProfileStep(state.profile) { onStateChange(state.copy(profile = it)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.step > 0) {
                OutlinedButton(onClick = { onStateChange(state.copy(step = state.step - 1)) }, modifier = Modifier.weight(1f)) {
                    Text("上一步")
                }
            }
            Button(
                onClick = {
                    if (state.step == 3) onFinish() else onStateChange(state.copy(step = state.step + 1))
                },
                enabled = state.canContinue,
                modifier = Modifier.weight(1f),
            ) { Text(if (state.step == 3) "开始学习" else "继续") }
        }
    }
}

@Composable
private fun ApiStep(api: ApiSettings, onChange: (ApiSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("① 配置 AI 接口", style = MaterialTheme.typography.titleLarge)
        Text("对话会发送给你填写的第三方 API；密钥仅保存在本机。")
        OutlinedTextField(api.baseUrl, { onChange(api.copy(baseUrl = it)) }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            api.apiKey,
            { onChange(api.copy(apiKey = it)) },
            label = { Text("API Key") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(api.model, { onChange(api.copy(model = it)) }, label = { Text("模型名") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = {}, enabled = api.baseUrl.isNotBlank() && api.apiKey.isNotBlank() && api.model.isNotBlank()) {
            Text("测试连接")
        }
    }
}

@Composable
private fun PersonaStep(state: OnboardingUiState, onSelect: (String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("② 选择陪伴者", style = MaterialTheme.typography.titleLarge) }
        items(state.personas, key = { it.id }) { persona ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(persona.id) },
                colors = CardDefaults.cardColors(
                    containerColor = if (state.selectedPersonaId == persona.id) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Row(Modifier.padding(14.dp)) {
                    PersonaAvatar(persona)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(persona.name, style = MaterialTheme.typography.titleMedium)
                        Text(persona.tagline)
                    }
                }
            }
        }
        item { TextButton(onClick = {}) { Text("完全自定义：问卷 → 试演 → 对照捏人") } }
    }
}

@Composable
private fun PermissionStep(state: OnboardingUiState, onStateChange: (OnboardingUiState) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("③ 连接番茄ToDo", style = MaterialTheme.typography.titleLarge)
        Text("只读复制数据库，绝不写回；通知监听作为实时信号备用。权限也可以稍后在系统设置中开启。")
        Row {
            Text("Root 只读授权", Modifier.weight(1f))
            Switch(state.rootGranted, { onStateChange(state.copy(rootGranted = it)) })
        }
        Row {
            Text("通知使用权", Modifier.weight(1f))
            Switch(state.notificationAccessGranted, { onStateChange(state.copy(notificationAccessGranted = it)) })
        }
    }
}

@Composable
private fun ProfileStep(profile: StudyProfile, onChange: (StudyProfile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("④ 你的学习节奏", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(profile.educationLevel, { onChange(profile.copy(educationLevel = it)) }, label = { Text("学段") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            profile.subjects.joinToString("、"),
            { onChange(profile.copy(subjects = it.split("、", ",", "，").map(String::trim).filter(String::isNotEmpty))) },
            label = { Text("科目（用顿号分隔）") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            profile.dailyAvailableMinutes.takeIf { it > 0 }?.toString().orEmpty(),
            { onChange(profile.copy(dailyAvailableMinutes = it.toIntOrNull() ?: 0)) },
            label = { Text("每天可学习分钟数") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(profile.goal, { onChange(profile.copy(goal = it)) }, label = { Text("目标") }, minLines = 3, modifier = Modifier.fillMaxWidth())
    }
}
