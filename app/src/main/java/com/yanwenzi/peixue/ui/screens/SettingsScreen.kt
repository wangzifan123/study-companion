package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.BuildConfig
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.CheckInMode
import com.yanwenzi.peixue.domain.model.CheckInSettings
import com.yanwenzi.peixue.domain.model.ExpressionSettings
import com.yanwenzi.peixue.domain.model.StudySchedule
import com.yanwenzi.peixue.ui.components.BannerTone
import com.yanwenzi.peixue.ui.components.ConfirmDialog
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.MainScreenHeader
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.SectionCard
import com.yanwenzi.peixue.ui.components.SettingSwitchRow
import com.yanwenzi.peixue.ui.components.TagChip
import com.yanwenzi.peixue.ui.state.SettingsUiState
import com.yanwenzi.peixue.ui.system.PermissionInspector
import com.yanwenzi.peixue.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.util.UUID

private enum class TimeTarget { NEW_START, NEW_END, QUIET_START, QUIET_END }

/**
 * 设置（F6）：接口、学习时段、探班节奏、人格管理、表达学习、权限、备份/清空、关于。
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onApiChange: (ApiSettings) -> Unit = {},
    onTestApi: () -> Unit = {},
    onSchedulesChange: (List<StudySchedule>) -> Unit = {},
    onCheckInChange: (CheckInSettings) -> Unit = {},
    onExpressionChange: (ExpressionSettings) -> Unit = {},
    onSync: () -> Unit = {},
    onProbeRoot: () -> Unit = {},
    onOpenNotificationListenerSettings: () -> Unit = {},
    onOpenAppNotificationSettings: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onClearAllData: () -> Unit = {},
    onOpenPersonaManagement: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    var apiDraft by remember(settings.api) { mutableStateOf(settings.api) }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var checkInDraft by remember(settings.checkIn) { mutableStateOf(settings.checkIn) }
    var expressionDraft by remember(settings.expression) { mutableStateOf(settings.expression) }
    var newStart by rememberSaveable { mutableStateOf(LocalTime.of(19, 0)) }
    var newEnd by rememberSaveable { mutableStateOf(LocalTime.of(21, 0)) }
    var timeTarget by remember { mutableStateOf<TimeTarget?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MainScreenHeader("设置", "数据保存在本机，AI 接口由你自己配置") }
        item { ScreenStatus(state) }

        item {
            SectionCard("OpenAI 兼容接口", Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = apiDraft.baseUrl,
                    onValueChange = { apiDraft = apiDraft.copy(baseUrl = it) },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://api.example.com/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiDraft.apiKey,
                    onValueChange = { apiDraft = apiDraft.copy(apiKey = it) },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showKey) "隐藏密钥" else "显示密钥",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiDraft.model,
                    onValueChange = { apiDraft = apiDraft.copy(model = it) },
                    label = { Text("模型名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiDraft.visionModel.orEmpty(),
                    onValueChange = { apiDraft = apiDraft.copy(visionModel = it.ifBlank { null }) },
                    label = { Text("视觉模型（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiDraft.embeddingModel.orEmpty(),
                    onValueChange = { apiDraft = apiDraft.copy(embeddingModel = it.ifBlank { null }) },
                    label = { Text("Embedding 模型（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onApiChange(apiDraft) },
                        enabled = apiDraft != settings.api,
                        modifier = Modifier.weight(1f),
                    ) { Text("保存") }
                    OutlinedButton(
                        onClick = onTestApi,
                        enabled = !state.isTestingApi && settings.api.baseUrl.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (state.isTestingApi) "测试中…" else "测试连接") }
                }
                state.apiTestMessage?.let { message ->
                    InfoBanner(
                        message,
                        tone = if (state.apiTestPassed == true) BannerTone.INFO else BannerTone.ERROR,
                    )
                }
                Text(
                    "密钥只保存在本机；对话内容会发送给你填写的第三方接口。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard("学习时段", Modifier.padding(horizontal = 16.dp)) {
                Text(
                    "到点可以提醒你开始；你也可以随时在聊天里说「开始」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (settings.studySchedules.isEmpty()) {
                    Text("还没有设置学习时段。", style = MaterialTheme.typography.bodyMedium)
                }
                settings.studySchedules.forEach { schedule ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${schedule.start} – ${schedule.end}",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            TagChip(
                                if (schedule.reminderEnabled) "到点提醒" else "不提醒",
                                selected = schedule.reminderEnabled,
                                onClick = {
                                    onSchedulesChange(
                                        settings.studySchedules.map {
                                            if (it.id == schedule.id) it.copy(reminderEnabled = !it.reminderEnabled) else it
                                        },
                                    )
                                },
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = schedule.enabled,
                            onCheckedChange = { enabled ->
                                onSchedulesChange(
                                    settings.studySchedules.map {
                                        if (it.id == schedule.id) it.copy(enabled = enabled) else it
                                    },
                                )
                            },
                        )
                        IconButton(onClick = { onSchedulesChange(settings.studySchedules.filterNot { it.id == schedule.id }) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "删除时段 ${schedule.start} 到 ${schedule.end}")
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { timeTarget = TimeTarget.NEW_START }, modifier = Modifier.weight(1f)) {
                        Text("开始 $newStart")
                    }
                    OutlinedButton(onClick = { timeTarget = TimeTarget.NEW_END }, modifier = Modifier.weight(1f)) {
                        Text("结束 $newEnd")
                    }
                    Button(
                        onClick = {
                            onSchedulesChange(
                                settings.studySchedules + StudySchedule(
                                    id = UUID.randomUUID().toString(),
                                    start = newStart,
                                    end = newEnd,
                                ),
                            )
                        },
                        enabled = newEnd > newStart,
                    ) { Text("添加") }
                }
            }
        }

        item {
            SectionCard("探班节奏", Modifier.padding(horizontal = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = checkInDraft.mode == CheckInMode.FOLLOW_TOMATO,
                        onClick = { onCheckInChange(checkInDraft.copy(mode = CheckInMode.FOLLOW_TOMATO)) },
                        label = { Text("跟番茄ToDo 通知") },
                    )
                    FilterChip(
                        selected = checkInDraft.mode == CheckInMode.CUSTOM_INTERVAL,
                        onClick = { onCheckInChange(checkInDraft.copy(mode = CheckInMode.CUSTOM_INTERVAL)) },
                        label = { Text("自定义间隔") },
                    )
                }
                if (checkInDraft.mode == CheckInMode.CUSTOM_INTERVAL) {
                    Text("每隔 ${checkInDraft.intervalMinutes} 分钟探一次班", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = checkInDraft.intervalMinutes.toFloat(),
                        onValueChange = { checkInDraft = checkInDraft.copy(intervalMinutes = it.toInt()) },
                        onValueChangeFinished = { onCheckInChange(checkInDraft) },
                        valueRange = 15f..120f,
                        steps = 20,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("免打扰", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { timeTarget = TimeTarget.QUIET_START }) {
                        Text(checkInDraft.quietHoursStart.toString())
                    }
                    Text("到", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { timeTarget = TimeTarget.QUIET_END }) {
                        Text(checkInDraft.quietHoursEnd.toString())
                    }
                }
                Text("每天最多主动联系 ${checkInDraft.dailyBudget} 次", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = checkInDraft.dailyBudget.toFloat(),
                    onValueChange = { checkInDraft = checkInDraft.copy(dailyBudget = it.toInt()) },
                    onValueChangeFinished = { onCheckInChange(checkInDraft) },
                    valueRange = 0f..12f,
                    steps = 11,
                )
                OutlinedButton(onClick = onSync, enabled = !state.isSyncing) {
                    Text(if (state.isSyncing) "同步中…" else "立即同步番茄ToDo")
                }
                state.lastSyncAt?.let { syncedAt ->
                    Text(
                        "上次同步：${java.time.Instant.ofEpochMilli(syncedAt).let { com.yanwenzi.peixue.ui.util.formatDateTime(it) }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            SectionCard("人格", Modifier.padding(horizontal = 16.dp)) {
                Text(
                    "当前：${state.activePersonaName ?: "未选择"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "同一时间只启用一个人格，关系进度各自独立，记忆共用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onOpenPersonaManagement, modifier = Modifier.fillMaxWidth()) {
                    Text("管理人设与自定义人格")
                }
            }
        }

        item {
            SectionCard("表达学习与隐私", Modifier.padding(horizontal = 16.dp)) {
                SettingSwitchRow(
                    title = "从获准会话学习",
                    description = "学到的说话方式默认要你确认后才注入。",
                    checked = expressionDraft.learningEnabled,
                    onCheckedChange = {
                        expressionDraft = expressionDraft.copy(learningEnabled = it)
                        onExpressionChange(expressionDraft)
                    },
                )
                SettingSwitchRow(
                    title = "自动采纳",
                    description = "默认关闭；开启后候选不再等你确认。",
                    checked = expressionDraft.autoAdoptEnabled,
                    onCheckedChange = {
                        expressionDraft = expressionDraft.copy(autoAdoptEnabled = it)
                        onExpressionChange(expressionDraft)
                    },
                    enabled = expressionDraft.learningEnabled,
                )
                SettingSwitchRow(
                    title = "已生成回复复核",
                    description = "默认关闭；复核失败时放行。",
                    checked = expressionDraft.styleReviewEnabled,
                    onCheckedChange = {
                        expressionDraft = expressionDraft.copy(styleReviewEnabled = it)
                        onExpressionChange(expressionDraft)
                    },
                    enabled = expressionDraft.learningEnabled,
                )
                Text("每轮最多注入 ${expressionDraft.rulesPerTurn} 条", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = expressionDraft.rulesPerTurn.toFloat(),
                    onValueChange = { expressionDraft = expressionDraft.copy(rulesPerTurn = it.toInt()) },
                    onValueChangeFinished = { onExpressionChange(expressionDraft) },
                    valueRange = 0f..5f,
                    steps = 4,
                )
                Text("注入预算 ${expressionDraft.payloadChars} 字符", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = expressionDraft.payloadChars.toFloat(),
                    onValueChange = { expressionDraft = expressionDraft.copy(payloadChars = it.toInt()) },
                    onValueChangeFinished = { onExpressionChange(expressionDraft) },
                    valueRange = 500f..8000f,
                    steps = 14,
                )
                Text(
                    "只保存证据句柄，不保存原话。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard("权限状态", Modifier.padding(horizontal = 16.dp)) {
                PermissionRow(
                    title = "Root 只读授权",
                    granted = state.permissions.rootGranted,
                    grantedText = "已授权",
                    deniedText = "未授权（只读复制番茄ToDo 数据库）",
                    actionLabel = "检测并授权",
                    onAction = onProbeRoot,
                )
                PermissionRow(
                    title = "通知使用权",
                    granted = state.permissions.notificationAccessGranted,
                    grantedText = "已开启",
                    deniedText = "未开启（监听服务由后端任务提供）",
                    actionLabel = "去系统设置",
                    onAction = onOpenNotificationListenerSettings,
                )
                PermissionRow(
                    title = "通知权限",
                    granted = state.permissions.postNotificationsGranted,
                    grantedText = "已允许",
                    deniedText = "未允许（收不到探班提醒）",
                    actionLabel = "去系统设置",
                    onAction = onOpenAppNotificationSettings,
                )
            }
        }

        item {
            SectionCard("数据", Modifier.padding(horizontal = 16.dp)) {
                OutlinedButton(
                    onClick = onExportBackup,
                    enabled = !state.isBackupBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.isBackupBusy) "处理中…" else "导出备份（JSON）") }
                OutlinedButton(
                    onClick = { confirmImport = true },
                    enabled = !state.isBackupBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("导入备份") }
                Button(
                    onClick = { confirmClear = true },
                    enabled = !state.isClearing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.isClearing) "清空中…" else "清空全部数据") }
                state.backupMessage?.let { message ->
                    InfoBanner(message)
                }
                Text(
                    "无账号、无服务端、无统计上报。备份包含 API Key，请自己保管好文件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard("关于", Modifier.padding(horizontal = 16.dp)) {
                Text("应用名：(╯‵□′)╯︵┻━┻", style = MaterialTheme.typography.bodyMedium)
                Text("包名：com.yanwenzi.peixue · 版本 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "学习监督为主、情感陪伴为辅；计时数据来自番茄ToDo，本 App 不自建计时器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenOnboarding) { Text("重新走一遍首次启动引导") }
            }
        }
    }

    timeTarget?.let { target ->
        val initial = when (target) {
            TimeTarget.NEW_START -> newStart
            TimeTarget.NEW_END -> newEnd
            TimeTarget.QUIET_START -> checkInDraft.quietHoursStart
            TimeTarget.QUIET_END -> checkInDraft.quietHoursEnd
        }
        TimePickDialog(
            title = when (target) {
                TimeTarget.NEW_START -> "新时段开始时间"
                TimeTarget.NEW_END -> "新时段结束时间"
                TimeTarget.QUIET_START -> "免打扰开始"
                TimeTarget.QUIET_END -> "免打扰结束"
            },
            initial = initial,
            onDismiss = { timeTarget = null },
            onConfirm = { picked ->
                when (target) {
                    TimeTarget.NEW_START -> newStart = picked
                    TimeTarget.NEW_END -> newEnd = picked
                    TimeTarget.QUIET_START -> onCheckInChange(checkInDraft.copy(quietHoursStart = picked))
                    TimeTarget.QUIET_END -> onCheckInChange(checkInDraft.copy(quietHoursEnd = picked))
                }
                timeTarget = null
            },
        )
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "清空全部数据？",
            text = "会删除聊天、计划、待办、记忆、日记、情绪与表达规则，并回到首次启动引导。此操作无法撤销。",
            confirmLabel = "清空",
            destructive = true,
            onConfirm = {
                confirmClear = false
                onClearAllData()
            },
            onDismiss = { confirmClear = false },
        )
    }

    if (confirmImport) {
        ConfirmDialog(
            title = "导入备份？",
            text = "会按 id 合并导入，不会清空现有数据；设置会被备份里的设置覆盖。聊天记录不在备份范围内。",
            confirmLabel = "选择文件",
            onConfirm = {
                confirmImport = false
                onImportBackup()
            },
            onDismiss = { confirmImport = false },
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    grantedText: String,
    deniedText: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (granted) grantedText else deniedText,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickDialog(
    title: String,
    initial: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val pickerState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = pickerState) },
        confirmButton = {
            Button(onClick = { onConfirm(LocalTime.of(pickerState.hour, pickerState.minute)) }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onOpenPersonaManagement: () -> Unit,
    onOpenOnboarding: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val inspector = remember { PermissionInspector(context) }

    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.exportBackup { json ->
            withContext(Dispatchers.IO) {
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("无法打开文件")
                stream.use { it.write(json.toByteArray()) }
            }
        }
    }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                snackbarHostState.showSnackbar("读取备份文件失败")
            } else {
                viewModel.importBackup(text)
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions(probeRoot = false)
    }

    SettingsScreen(
        state = state,
        onApiChange = viewModel::updateApi,
        onTestApi = viewModel::testApi,
        onSchedulesChange = viewModel::updateSchedules,
        onCheckInChange = viewModel::updateCheckIn,
        onExpressionChange = viewModel::updateExpression,
        onSync = viewModel::sync,
        onProbeRoot = { viewModel.refreshPermissions(probeRoot = true) },
        onOpenNotificationListenerSettings = {
            runCatching { context.startActivity(inspector.notificationListenerSettingsIntent()) }
                .onFailure { scope.launch { snackbarHostState.showSnackbar("打不开系统设置") } }
        },
        onOpenAppNotificationSettings = {
            runCatching { context.startActivity(inspector.appNotificationSettingsIntent()) }
                .onFailure { scope.launch { snackbarHostState.showSnackbar("打不开系统设置") } }
        },
        onExportBackup = { exportLauncher.launch("peixue-backup.json") },
        onImportBackup = { importLauncher.launch(arrayOf("application/json", "text/*")) },
        onClearAllData = viewModel::clearAllData,
        onOpenPersonaManagement = onOpenPersonaManagement,
        onOpenOnboarding = onOpenOnboarding,
        modifier = modifier,
    )
}
