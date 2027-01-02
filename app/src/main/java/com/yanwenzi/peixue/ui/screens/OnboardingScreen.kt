package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.ui.components.BannerTone
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.ProviderPresetCardItem
import com.yanwenzi.peixue.ui.components.ProviderPresetGrid
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.TagChip
import com.yanwenzi.peixue.ui.state.OnboardingUiState
import com.yanwenzi.peixue.ui.system.API_PROVIDER_PRESETS
import com.yanwenzi.peixue.ui.system.PermissionInspector
import com.yanwenzi.peixue.ui.system.presetById
import com.yanwenzi.peixue.ui.viewmodel.OnboardingViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EDUCATION_LEVELS = listOf("小学", "初中", "高中", "大学", "其他")
private val SUBJECT_SUGGESTIONS = listOf("数学", "英语", "语文", "物理", "化学", "生物", "历史", "政治", "地理")

/**
 * 首次启动 4 步（F2）：① 接口 ② 选人格 ③ 授权 ④ 学段/科目/时长/目标。
 * 每一步的进度都会写回设置，中断后从当前步继续。
 */
@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onApiChange: (ApiSettings) -> Unit = {},
    onApplyPreset: (String) -> Unit = {},
    onFetchModels: () -> Unit = {},
    onTestApi: () -> Unit = {},
    onSelectPersona: (String) -> Unit = {},
    onProfileChange: (StudyProfile) -> Unit = {},
    onNext: () -> Unit = {},
    onBack: () -> Unit = {},
    onProbeRoot: () -> Unit = {},
    onOpenNotificationListenerSettings: () -> Unit = {},
    onOpenAppNotificationSettings: () -> Unit = {},
    onCreateCustomPersona: () -> Unit = {},
    onFinish: () -> Unit = {},
    onExit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("第一次，先认识一下", style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (state.isReplay) {
                        "第 ${state.step + 1} / ${state.stepCount} 步 · 重新走一遍，现有数据不受影响"
                    } else {
                        "第 ${state.step + 1} / ${state.stepCount} 步 · 中断后可以从这一步继续"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isReplay) {
                TextButton(onClick = onExit) { Text("退出") }
            }
        }
        LinearProgressIndicator(
            progress = { (state.step + 1) / state.stepCount.toFloat() },
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        )
        ScreenStatus(state, onRetry = null)
        Box(Modifier.weight(1f)) {
            when (state.step) {
                0 -> ApiStep(state, onApiChange, onApplyPreset, onFetchModels, onTestApi)
                1 -> PersonaStep(state, onSelectPersona, onCreateCustomPersona)
                2 -> PermissionStep(
                    state = state,
                    onProbeRoot = onProbeRoot,
                    onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                    onOpenAppNotificationSettings = onOpenAppNotificationSettings,
                )

                else -> ProfileStep(state.profile, onProfileChange)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.step > 0) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("上一步") }
            }
            Button(
                onClick = { if (state.step == state.stepCount - 1) onFinish() else onNext() },
                enabled = state.canContinue,
                modifier = Modifier.weight(1f),
            ) { Text(if (state.step == state.stepCount - 1) "开始学习" else "继续") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ApiStep(
    state: OnboardingUiState,
    onApiChange: (ApiSettings) -> Unit,
    onApplyPreset: (String) -> Unit,
    onFetchModels: () -> Unit,
    onTestApi: () -> Unit,
) {
    var showKey by remember { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    val api = state.api
    val preset = presetById(state.presetId)
    val hasModelOptions = state.availableModels.isNotEmpty()

    // 地址或密钥填好后自动拉一次模型列表（防抖 600ms）。
    LaunchedEffect(api.baseUrl, api.apiKey) {
        val needsKey = preset?.requiresKey ?: true
        if (api.baseUrl.startsWith("http") && (!needsKey || api.apiKey.isNotBlank())) {
            delay(600)
            onFetchModels()
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("① 配置 AI 接口", style = MaterialTheme.typography.titleLarge) }
        item {
            Text(
                "对话会发送给你填写的第三方 API；密钥只保存在本机。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("常用接口（点一下自动填地址）", style = MaterialTheme.typography.titleSmall)
                ProviderPresetGrid(
                    items = API_PROVIDER_PRESETS.map { item ->
                        ProviderPresetCardItem(id = item.id, name = item.name, baseUrl = item.baseUrl)
                    },
                    selectedId = state.presetId,
                    onSelect = { presetId -> presetId?.let(onApplyPreset) },
                )
            }
        }
        item {
            OutlinedTextField(
                value = api.baseUrl,
                onValueChange = { onApiChange(api.copy(baseUrl = it)) },
                label = { Text("Base URL") },
                placeholder = { Text("https://api.example.com/v1") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = api.apiKey,
                onValueChange = { onApiChange(api.copy(apiKey = it)) },
                label = { Text("API Key") },
                placeholder = { Text(preset?.keyHint ?: "在供应商控制台创建") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "隐藏" else "显示") }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            ExposedDropdownMenuBox(
                expanded = modelMenuExpanded && hasModelOptions,
                onExpandedChange = { if (hasModelOptions) modelMenuExpanded = !modelMenuExpanded },
            ) {
                OutlinedTextField(
                    value = api.model,
                    onValueChange = { onApiChange(api.copy(model = it)) },
                    label = { Text("模型") },
                    placeholder = { Text("填好地址和密钥后自动拉取，也可以手动写") },
                    singleLine = true,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuExpanded && hasModelOptions)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = modelMenuExpanded && hasModelOptions,
                    onDismissRequest = { modelMenuExpanded = false },
                ) {
                    state.availableModels.take(120).forEach { model ->
                        val selected = model == api.model
                        DropdownMenuItem(
                            text = {
                                Text(
                                    model,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            onClick = {
                                onApiChange(api.copy(model = model))
                                modelMenuExpanded = false
                            },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "当前模型",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onFetchModels,
                    enabled = !state.isFetchingModels && api.baseUrl.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text(if (state.isFetchingModels) "获取中…" else "获取模型") }
                OutlinedButton(
                    onClick = onTestApi,
                    enabled = !state.isTestingApi && api.baseUrl.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text(if (state.isTestingApi) "测试中…" else "测试连接") }
            }
        }
        state.modelFetchMessage?.let { message ->
            item {
                InfoBanner(
                    message,
                    tone = if (state.availableModels.isEmpty() && !state.isFetchingModels) {
                        BannerTone.WARNING
                    } else {
                        BannerTone.INFO
                    },
                )
            }
        }
        state.apiTestMessage?.let { message ->
            item {
                InfoBanner(
                    message,
                    tone = if (state.apiTestPassed == true) BannerTone.INFO else BannerTone.ERROR,
                )
            }
        }
        if (state.availableModels.isNotEmpty()) {
            item {
                Text(
                    "可选模型（${state.availableModels.size}）",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.availableModels.take(60).forEach { model ->
                        TagChip(
                            model,
                            selected = model == api.model,
                            onClick = { onApiChange(api.copy(model = model)) },
                        )
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = api.visionModel.orEmpty(),
                onValueChange = { onApiChange(api.copy(visionModel = it.ifBlank { null })) },
                label = { Text("视觉模型（可空，之后在设置里补）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PersonaStep(
    state: OnboardingUiState,
    onSelect: (String) -> Unit,
    onCreateCustom: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("② 选择陪伴者", style = MaterialTheme.typography.titleLarge) }
        item {
            Text(
                "之后随时可以切换；记忆共用，关系进度各自独立。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(state.personas, key = { it.id }) { persona ->
            val selected = state.selectedPersonaId == persona.id
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(persona.id) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    PersonaAvatar(persona)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(persona.name, style = MaterialTheme.typography.titleMedium)
                        Text(persona.tagline, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (selected) TagChip("已选", selected = true)
                }
            }
        }
        item {
            OutlinedButton(onClick = onCreateCustom, modifier = Modifier.fillMaxWidth()) {
                Text("完全自定义：问卷 → 试演 → 对照捏人")
            }
        }
    }
}

@Composable
private fun PermissionStep(
    state: OnboardingUiState,
    onProbeRoot: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("③ 连接番茄ToDo", style = MaterialTheme.typography.titleLarge) }
        item {
            Text(
                "只读复制数据库，绝不写回；通知监听作为实时信号备用。这些权限也可以之后在设置里再开。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OnboardingPermissionRow(
                title = "Root 只读授权",
                description = "只读复制番茄ToDo 数据库，不写回",
                granted = state.rootGranted,
                actionLabel = "检测并授权",
                onAction = onProbeRoot,
            )
        }
        item {
            OnboardingPermissionRow(
                title = "通知使用权",
                description = "监听番茄ToDo 的计时通知",
                granted = state.notificationAccessGranted,
                actionLabel = "去系统设置",
                onAction = onOpenNotificationListenerSettings,
            )
        }
        item {
            OnboardingPermissionRow(
                title = "通知权限",
                description = "用于探班提醒",
                granted = state.postNotificationsGranted,
                actionLabel = "去系统设置",
                onAction = onOpenAppNotificationSettings,
            )
        }
        item {
            InfoBanner("这一步可以跳过；没有这些权限时 App 仍可用于聊天与计划，只是没有番茄ToDo 数据。")
        }
    }
}

@Composable
private fun OnboardingPermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (granted) {
            TagChip("已获取", selected = true)
        } else {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun ProfileStep(profile: StudyProfile, onChange: (StudyProfile) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("④ 你的学习节奏", style = MaterialTheme.typography.titleLarge) }
        item {
            OutlinedTextField(
                value = profile.educationLevel,
                onValueChange = { onChange(profile.copy(educationLevel = it)) },
                label = { Text("学段") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                EDUCATION_LEVELS.forEach { level ->
                    TagChip(
                        level,
                        selected = profile.educationLevel == level,
                        onClick = { onChange(profile.copy(educationLevel = level)) },
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = profile.subjects.joinToString("、"),
                onValueChange = {
                    onChange(
                        profile.copy(
                            subjects = it.split("、", ",", "，").map(String::trim).filter(String::isNotEmpty),
                        ),
                    )
                },
                label = { Text("科目（用顿号分隔）") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    SUBJECT_SUGGESTIONS.take(5).forEach { subject ->
                        TagChip(
                            subject,
                            selected = subject in profile.subjects,
                            onClick = {
                                val subjects = if (subject in profile.subjects) {
                                    profile.subjects - subject
                                } else {
                                    profile.subjects + subject
                                }
                                onChange(profile.copy(subjects = subjects))
                            },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    SUBJECT_SUGGESTIONS.drop(5).forEach { subject ->
                        TagChip(
                            subject,
                            selected = subject in profile.subjects,
                            onClick = {
                                val subjects = if (subject in profile.subjects) {
                                    profile.subjects - subject
                                } else {
                                    profile.subjects + subject
                                }
                                onChange(profile.copy(subjects = subjects))
                            },
                        )
                    }
                }
            }
        }
        item {
            Text(
                "每天大概能学 ${profile.dailyAvailableMinutes} 分钟",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        item {
            Slider(
                value = profile.dailyAvailableMinutes.coerceIn(30, 480).toFloat(),
                onValueChange = { onChange(profile.copy(dailyAvailableMinutes = it.toInt())) },
                valueRange = 30f..480f,
                steps = 29,
            )
        }
        item {
            OutlinedTextField(
                value = profile.goal,
                onValueChange = { onChange(profile.copy(goal = it)) },
                label = { Text("目标（想达成什么）") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
fun OnboardingRoute(
    viewModel: OnboardingViewModel,
    onDone: () -> Unit,
    onCreateCustomPersona: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    onExit: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val inspector = remember { PermissionInspector(context) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions(probeRoot = false)
    }

    OnboardingScreen(
        state = state,
        onApiChange = viewModel::updateApi,
        onApplyPreset = viewModel::applyPreset,
        onFetchModels = viewModel::fetchModels,
        onTestApi = viewModel::testApi,
        onSelectPersona = viewModel::selectPersona,
        onProfileChange = viewModel::updateProfile,
        onNext = viewModel::next,
        onBack = viewModel::back,
        onProbeRoot = { viewModel.refreshPermissions(probeRoot = true) },
        onOpenNotificationListenerSettings = {
            runCatching { context.startActivity(inspector.notificationListenerSettingsIntent()) }
                .onFailure { scope.launch { snackbarHostState.showSnackbar("打不开系统设置") } }
        },
        onOpenAppNotificationSettings = {
            runCatching { context.startActivity(inspector.appNotificationSettingsIntent()) }
                .onFailure { scope.launch { snackbarHostState.showSnackbar("打不开系统设置") } }
        },
        onCreateCustomPersona = onCreateCustomPersona,
        onFinish = { viewModel.finish(onDone) },
        onExit = onExit,
        modifier = modifier,
    )
}
