package com.yanwenzi.peixue.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.BuildConfig
import com.yanwenzi.peixue.domain.model.AppearanceSettings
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
import com.yanwenzi.peixue.ui.components.rememberMainContentBottomPadding
import com.yanwenzi.peixue.ui.state.SettingsUiState
import com.yanwenzi.peixue.ui.system.PermissionInspector
import com.yanwenzi.peixue.ui.theme.AppearancePaletteOptions
import com.yanwenzi.peixue.ui.theme.DYNAMIC_COLOR_MIN_SDK
import com.yanwenzi.peixue.ui.theme.ThemeModeOptions
import com.yanwenzi.peixue.ui.theme.resolveThemeId
import com.yanwenzi.peixue.ui.theme.shouldUseDynamicColor
import com.yanwenzi.peixue.ui.util.formatSyncDateTime
import com.yanwenzi.peixue.ui.util.formatSyncSummary
import com.yanwenzi.peixue.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalTime
import java.util.UUID

private enum class TimeTarget { NEW_START, NEW_END, QUIET_START, QUIET_END }

/** 设置的二级分类：以后加新功能只需要在这里加一项。 */
private enum class SettingsCategory(val title: String, val subtitle: String, val icon: ImageVector) {
    MODEL("模型设置", "供应商、密钥与模型", Icons.Filled.AutoAwesome),
    APPEARANCE("外观", "动态颜色、配色主题、深色模式", Icons.Filled.Palette),
    PERMISSION("权限与同步", "番茄ToDo 读取、通知与立即同步", Icons.Filled.Shield),
    REMINDER("学习提醒", "学习时段与探班节奏", Icons.Filled.Schedule),
    EXPRESSION("表达学习", "从获准会话里学说话方式", Icons.Filled.RecordVoiceOver),
    DATA("数据与备份", "导出、导入与清空", Icons.Filled.Storage),
    ABOUT("关于", "版本信息与首次启动引导", Icons.Filled.Info),
}

/**
 * 设置（F6 / F8）：主页只列分类，点进去才是具体设置。
 * 人格在「联系人」里管理，这里不再重复。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onOpenModelSettings: () -> Unit = {},
    onSchedulesChange: (List<StudySchedule>) -> Unit = {},
    onCheckInChange: (CheckInSettings) -> Unit = {},
    onExpressionChange: (ExpressionSettings) -> Unit = {},
    onAppearanceChange: (AppearanceSettings) -> Unit = {},
    onSync: () -> Unit = {},
    onProbeRoot: () -> Unit = {},
    onOpenNotificationListenerSettings: () -> Unit = {},
    onOpenAppNotificationSettings: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onClearAllData: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }

    BackHandler(enabled = category != null) { category = null }

    Column(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = category,
            transitionSpec = {
                when {
                    // 从主页进入二级页：轻位移 + 淡入，160ms 内完成，避免大面积内容长时间参与动画。
                    initialState == null && targetState != null ->
                        (fadeIn(tween(160)) + slideInHorizontally(tween(160, easing = FastOutSlowInEasing)) { it / 8 }) togetherWith fadeOut(tween(80))

                    // 从二级页返回主页：反向轻位移 + 淡入。
                    targetState == null ->
                        (fadeIn(tween(160)) + slideInHorizontally(tween(160, easing = FastOutSlowInEasing)) { -it / 8 }) togetherWith fadeOut(tween(80))

                    // 二级页之间：只做短交叉淡入淡出。
                    else -> fadeIn(tween(140)) togetherWith fadeOut(tween(80))
                }
            },
            label = "settings-category",
        ) { current ->
            when (current) {
                null -> SettingsHome(state = state, onOpen = { picked ->
                    if (picked == SettingsCategory.MODEL) onOpenModelSettings() else category = picked
                })

                else -> {
                    // 顶栏在上、内容在下：内容区用 weight(1f) 吃掉剩余高度，
                    // 不再像以前那样把 LazyColumn 和 TopAppBar 叠在同一个 Box 里互相遮挡。
                    Column(Modifier.fillMaxSize()) {
                        TopAppBar(
                            title = { Text(current.title) },
                            navigationIcon = {
                                IconButton(onClick = { category = null }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回设置")
                                }
                            },
                        )
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when (current) {
                                SettingsCategory.PERMISSION -> PermissionSection(
                                    state = state,
                                    onProbeRoot = onProbeRoot,
                                    onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                                    onOpenAppNotificationSettings = onOpenAppNotificationSettings,
                                    onSync = onSync,
                                )

                                SettingsCategory.REMINDER -> ReminderSection(
                                    state = state,
                                    onSchedulesChange = onSchedulesChange,
                                    onCheckInChange = onCheckInChange,
                                )

                                SettingsCategory.EXPRESSION -> ExpressionSection(
                                    state = state,
                                    onExpressionChange = onExpressionChange,
                                )

                                SettingsCategory.APPEARANCE -> AppearanceSection(
                                    state = state,
                                    onAppearanceChange = onAppearanceChange,
                                )

                                SettingsCategory.DATA -> DataSection(
                                    state = state,
                                    onExportBackup = onExportBackup,
                                    onImportBackup = onImportBackup,
                                    onClearAllData = onClearAllData,
                                )

                                SettingsCategory.ABOUT -> AboutSection(onOpenOnboarding = onOpenOnboarding)
                                SettingsCategory.MODEL -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHome(state: SettingsUiState, onOpen: (SettingsCategory) -> Unit) {
    val bottomPadding = rememberMainContentBottomPadding()
    LazyColumn(contentPadding = PaddingValues(bottom = bottomPadding)) {
        item { MainScreenHeader("设置") }
        item { ScreenStatus(state) }
        SettingsCategory.entries.forEach { category ->
            item(key = category.name) {
                CategoryRow(
                    category = category,
                    detail = if (category == SettingsCategory.MODEL) {
                        state.settings.api.model.ifBlank { "还没有配置模型" }
                    } else {
                        null
                    },
                    onClick = { onOpen(category) },
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(start = 72.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(category: SettingsCategory, detail: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Icon(
                category.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(10.dp).size(22.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(category.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                detail ?: category.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PermissionSection(
    state: SettingsUiState,
    onProbeRoot: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit,
    onSync: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("权限状态") {
                PermissionRow(
                    title = "Root 只读授权",
                    description = "只读复制番茄ToDo 数据库，不写回",
                    granted = state.permissions.rootGranted,
                    actionLabel = "检测并授权",
                    onAction = onProbeRoot,
                )
                PermissionRow(
                    title = "通知使用权",
                    description = "监听番茄ToDo 的计时通知（服务由后端任务提供）",
                    granted = state.permissions.notificationAccessGranted,
                    actionLabel = "去系统设置",
                    onAction = onOpenNotificationListenerSettings,
                )
                PermissionRow(
                    title = "通知权限",
                    description = "用于探班提醒",
                    granted = state.permissions.postNotificationsGranted,
                    actionLabel = "去系统设置",
                    onAction = onOpenAppNotificationSettings,
                )
            }
        }
        item {
            SectionCard("番茄ToDo 同步") {
                OutlinedButton(
                    onClick = onSync,
                    enabled = !state.isSyncing,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.isSyncing) "同步中…" else "立即同步番茄ToDo") }
                if (state.isSyncing) {
                    Text(
                        "同步中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    state.errorMessage?.let { message ->
                        InfoBanner(text = message, tone = BannerTone.ERROR)
                    }
                    state.lastSyncAt?.let { syncedAt ->
                        Text(
                            "上次同步：${formatSyncDateTime(Instant.ofEpochMilli(syncedAt))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val imported = state.lastSyncImportedCount
                        val skipped = state.lastSyncSkippedCount
                        if (imported != null && skipped != null) {
                            Text(
                                formatSyncSummary(imported, skipped),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderSection(
    state: SettingsUiState,
    onSchedulesChange: (List<StudySchedule>) -> Unit,
    onCheckInChange: (CheckInSettings) -> Unit,
) {
    val settings = state.settings
    var checkInDraft by remember(settings.checkIn) { mutableStateOf(settings.checkIn) }
    var newStart by rememberSaveable { mutableStateOf(LocalTime.of(19, 0)) }
    var newEnd by rememberSaveable { mutableStateOf(LocalTime.of(21, 0)) }
    var timeTarget by remember { mutableStateOf<TimeTarget?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("学习时段") {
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
                            Text("${schedule.start} – ${schedule.end}", style = MaterialTheme.typography.bodyLarge)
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
                        Switch(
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
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "删除时段 ${schedule.start} 到 ${schedule.end}",
                            )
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
            SectionCard("探班节奏") {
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
}

@Composable
private fun ExpressionSection(state: SettingsUiState, onExpressionChange: (ExpressionSettings) -> Unit) {
    var expressionDraft by remember(state.settings.expression) { mutableStateOf(state.settings.expression) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("表达学习与隐私") {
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
    }
}

@Composable
private fun AppearanceSection(
    state: SettingsUiState,
    onAppearanceChange: (AppearanceSettings) -> Unit,
) {
    val appearance = state.settings.appearance
    val dynamicSupported = Build.VERSION.SDK_INT >= DYNAMIC_COLOR_MIN_SDK
    val dynamicActive = shouldUseDynamicColor(appearance.dynamicColor, Build.VERSION.SDK_INT)
    val selectedThemeId = resolveThemeId(appearance.themeId)

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("动态颜色") {
                SettingSwitchRow(
                    title = "动态颜色",
                    description = "跟随系统壁纸取色（Android 12+）",
                    checked = appearance.dynamicColor && dynamicSupported,
                    onCheckedChange = { enabled ->
                        onAppearanceChange(appearance.copy(dynamicColor = enabled))
                    },
                    enabled = dynamicSupported,
                )
                if (!dynamicSupported) {
                    Text(
                        "当前系统版本低于 Android 12，无法使用动态颜色，已使用下方配色主题。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            SectionCard("配色主题") {
                if (dynamicActive) {
                    InfoBanner("动态颜色开启时以壁纸取色为准；关闭动态颜色后下方主题才会生效。")
                }
                AppearancePaletteOptions.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onAppearanceChange(appearance.copy(themeId = option.id)) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(option.swatchArgb)),
                        )
                        Text(
                            option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        RadioButton(
                            selected = selectedThemeId == option.id,
                            onClick = { onAppearanceChange(appearance.copy(themeId = option.id)) },
                        )
                    }
                }
            }
        }
        item {
            SectionCard("深色模式") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeModeOptions.forEach { (mode, label) ->
                        FilterChip(
                            selected = appearance.themeMode == mode,
                            onClick = { onAppearanceChange(appearance.copy(themeMode = mode)) },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DataSection(
    state: SettingsUiState,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearAllData: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("备份") {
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
                state.backupMessage?.let { message -> InfoBanner(message) }
                Text(
                    "备份包含 API Key，请自己保管好文件；聊天记录与番茄ToDo 记录不在备份范围内。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard("危险操作") {
                Button(
                    onClick = { confirmClear = true },
                    enabled = !state.isClearing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.isClearing) "清空中…" else "清空全部数据") }
            }
        }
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
private fun AboutSection(onOpenOnboarding: () -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("关于") {
                Text("应用名：(╯‵□′)╯︵┻━┻", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "包名：com.yanwenzi.peixue · 版本 ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "学习监督为主、情感陪伴为辅；计时数据来自番茄ToDo，本 App 不自建计时器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenOnboarding) { Text("重新走一遍首次启动引导") }
            }
        }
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
    onOpenModelSettings: () -> Unit,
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
        onOpenModelSettings = onOpenModelSettings,
        onSchedulesChange = viewModel::updateSchedules,
        onCheckInChange = viewModel::updateCheckIn,
        onExpressionChange = viewModel::updateExpression,
        onAppearanceChange = viewModel::updateAppearance,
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
        onOpenOnboarding = onOpenOnboarding,
        modifier = modifier,
    )
}
