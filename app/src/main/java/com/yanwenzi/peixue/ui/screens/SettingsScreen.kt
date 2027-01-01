package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.ui.components.*
import com.yanwenzi.peixue.ui.state.SettingsUiState

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onOpenOnboarding: () -> Unit = {},
    onSync: () -> Unit = {},
    onExpressionEnabled: (Boolean) -> Unit = {},
) {
    val settings = state.settings
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MainScreenHeader("设置", "数据保存在本机，AI 接口由你自己配置") }
        item { ScreenStatus(state) }
        item {
            SectionCard("OpenAI 兼容接口", Modifier.padding(horizontal = 16.dp)) {
                Text("Base URL：${settings.api.baseUrl.ifBlank { "未配置" }}")
                Text("模型：${settings.api.model.ifBlank { "未配置" }}")
                Text("API Key：${if (settings.api.apiKey.isBlank()) "未配置" else "已保存（本机）"}")
                OutlinedButton(onClick = onOpenOnboarding) { Text("编辑接口并演示首次启动") }
            }
        }
        item {
            SectionCard("学习节奏", Modifier.padding(horizontal = 16.dp)) {
                Text("${settings.studyProfile.educationLevel.ifBlank { "未设置学段" }} · 每天 ${settings.studyProfile.dailyAvailableMinutes} 分钟")
                Text("科目：${settings.studyProfile.subjects.joinToString("、").ifBlank { "未设置" }}")
                Text("探班：${settings.checkIn.mode.name} · 每日预算 ${settings.checkIn.dailyBudget} 条")
                Text("番茄ToDo：${if (state.permissions.rootGranted) "Root 已授权" else "Root 待授权"}；通知监听：${if (state.permissions.notificationAccessGranted) "已授权" else "待授权"}")
                OutlinedButton(onClick = onSync) { Text("同步番茄ToDo（Fake）") }
                state.lastSyncAt?.let { Text("演示同步已完成：$it", style = MaterialTheme.typography.bodySmall) }
            }
        }
        item {
            SectionCard("表达学习与隐私", Modifier.padding(horizontal = 16.dp)) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("从获准会话学习")
                        Text("默认人工审核；每轮最多 2 条 / 4000 字符", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.expression.learningEnabled, onCheckedChange = onExpressionEnabled)
                }
                Text("自动采纳：${if (settings.expression.autoAdoptEnabled) "开启" else "关闭"}")
                Text("回复复核：${if (settings.expression.styleReviewEnabled) "开启" else "关闭"}")
            }
        }
        item {
            SectionCard("数据", Modifier.padding(horizontal = 16.dp)) {
                OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("导出 / 导入备份") }
                OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("清空全部数据（需确认）") }
                Text("无账号、无服务端、无统计上报。聊天内容只会发送到你填写的第三方 API。", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
