package com.yanwenzi.peixue.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.DiaryEntry
import com.yanwenzi.peixue.domain.model.Dream
import com.yanwenzi.peixue.domain.model.ExpressionReviewAction
import com.yanwenzi.peixue.domain.model.ExpressionRule
import com.yanwenzi.peixue.domain.model.MemoryItem
import com.yanwenzi.peixue.ui.components.ConfirmDialog
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.PersonaTabRow
import com.yanwenzi.peixue.ui.components.RelationshipAxis
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.SectionCard
import com.yanwenzi.peixue.ui.components.SettingSwitchRow
import com.yanwenzi.peixue.ui.dialogs.DiaryEditDialog
import com.yanwenzi.peixue.ui.dialogs.DreamDetailDialog
import com.yanwenzi.peixue.ui.dialogs.EmotionLogDialog
import com.yanwenzi.peixue.ui.dialogs.ExpressionReviewDialog
import com.yanwenzi.peixue.ui.dialogs.MemoryEditDialog
import com.yanwenzi.peixue.ui.navigation.PersonaTab
import com.yanwenzi.peixue.ui.navigation.personaTabIndicatorPosition
import com.yanwenzi.peixue.ui.state.PersonaDetailUiState
import com.yanwenzi.peixue.ui.util.FAMILIARITY_DAILY_CAP
import com.yanwenzi.peixue.ui.util.RESONANCE_DAILY_CAP
import com.yanwenzi.peixue.ui.util.TRUST_DAILY_CAP
import com.yanwenzi.peixue.ui.util.displayName
import com.yanwenzi.peixue.ui.util.formatDateTime
import com.yanwenzi.peixue.ui.viewmodel.PersonaDetailViewModel
import kotlinx.coroutines.launch

/**
 * 角色页：资料 ｜ 记忆 ｜ 日记 ｜ 统计。
 */
@Composable
fun PersonaDetailScreen(
    state: PersonaDetailUiState,
    tab: PersonaTab,
    onTabChange: (PersonaTab) -> Unit = {},
    onBack: () -> Unit = {},
    onToggleRelationship: (Boolean) -> Unit = {},
    onOpenRule: (ExpressionRule) -> Unit = {},
    onMemoryQueryChange: (String) -> Unit = {},
    onAddMemory: () -> Unit = {},
    onEditMemory: (MemoryItem) -> Unit = {},
    onDeleteMemory: (MemoryItem) -> Unit = {},
    onAddDiary: () -> Unit = {},
    onEditDiary: (DiaryEntry) -> Unit = {},
    onOpenDream: (Dream) -> Unit = {},
    onAddEmotion: () -> Unit = {},
    onPickAvatar: () -> Unit = {},
    onResetAvatar: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var avatarMenuOpen by remember { mutableStateOf(false) }
    // 4 个 tab 放进 HorizontalPager：支持左右滑动；初始页由路由 tab（rememberSaveable 恢复）决定。
    val pagerState = rememberPagerState(
        initialPage = tab.ordinal,
        pageCount = { PersonaTab.entries.size },
    )
    val scope = rememberCoroutineScope()
    val currentTab by rememberUpdatedState(tab)
    val currentOnTabChange by rememberUpdatedState(onTabChange)

    // 翻页（包括手指滑动）后同步当前 tab，供路由 rememberSaveable 保存。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            val target = PersonaTab.entries[page]
            if (target != currentTab) currentOnTabChange(target)
        }
    }
    // 外部（如路由恢复）指定 tab 时同步 pager 位置。
    LaunchedEffect(tab) {
        if (!pagerState.isScrollInProgress && pagerState.currentPage != tab.ordinal) {
            pagerState.scrollToPage(tab.ordinal)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回联系人")
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    state.persona?.name ?: "角色",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    state.persona?.tagline.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        PersonaTabRow(
            position = personaTabIndicatorPosition(
                currentPage = pagerState.currentPage,
                currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
            ),
            onSelect = { target ->
                if (pagerState.currentPage != target.ordinal) {
                    scope.launch { pagerState.animateScrollToPage(target.ordinal) }
                }
            },
        )
        ScreenStatus(state)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { page -> PersonaTab.entries[page].route },
        ) { page ->
            when (PersonaTab.entries[page]) {
                PersonaTab.PROFILE -> PersonaProfileTab(
                    state = state,
                    onToggleRelationship = onToggleRelationship,
                    onOpenRule = onOpenRule,
                    avatarMenuOpen = avatarMenuOpen,
                    onAvatarMenuOpenChange = { avatarMenuOpen = it },
                    onPickAvatar = onPickAvatar,
                    onResetAvatar = onResetAvatar,
                )
                PersonaTab.MEMORY -> PersonaMemoryTab(state, onMemoryQueryChange, onAddMemory, onEditMemory, onDeleteMemory)
                PersonaTab.DIARY -> PersonaDiaryTab(state, onAddDiary, onEditDiary, onOpenDream, onAddEmotion)
                PersonaTab.STATS -> PersonaStatsTab(state)
            }
        }
    }
}

@Composable
private fun PersonaProfileTab(
    state: PersonaDetailUiState,
    onToggleRelationship: (Boolean) -> Unit,
    onOpenRule: (ExpressionRule) -> Unit,
    avatarMenuOpen: Boolean,
    onAvatarMenuOpenChange: (Boolean) -> Unit,
    onPickAvatar: () -> Unit,
    onResetAvatar: () -> Unit,
) {
    val relationship = state.personaState?.relationship
    val emotion = state.personaState?.emotion
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("关系与情绪") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RelationshipAxis(
                            label = "熟悉",
                            value = relationship?.familiarity ?: 0.0,
                            dailyGain = relationship?.dailyFamiliarityGain ?: 0.0,
                            dailyCap = FAMILIARITY_DAILY_CAP,
                        )
                        RelationshipAxis(
                            label = "信任",
                            value = relationship?.trust ?: 0.0,
                            dailyGain = relationship?.dailyTrustGain ?: 0.0,
                            dailyCap = TRUST_DAILY_CAP,
                        )
                        RelationshipAxis(
                            label = "共鸣",
                            value = relationship?.resonance ?: 0.0,
                            dailyGain = relationship?.dailyResonanceGain ?: 0.0,
                            dailyCap = RESONANCE_DAILY_CAP,
                        )
                    }
                    // 右侧大头像：点击弹「更换头像 / 恢复默认头像」菜单。
                    Box {
                        PersonaAvatar(
                            persona = state.persona,
                            size = 88.dp,
                            onClick = { onAvatarMenuOpenChange(true) },
                        )
                        DropdownMenu(
                            expanded = avatarMenuOpen,
                            onDismissRequest = { onAvatarMenuOpenChange(false) },
                        ) {
                            DropdownMenuItem(
                                text = { Text("更换头像") },
                                onClick = {
                                    onAvatarMenuOpenChange(false)
                                    onPickAvatar()
                                },
                            )
                            if (!state.persona?.avatarUri.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text("恢复默认头像") },
                                    onClick = {
                                        onAvatarMenuOpenChange(false)
                                        onResetAvatar()
                                    },
                                )
                            }
                        }
                    }
                }
                Text(
                    "里程碑：${relationship?.milestone?.displayName() ?: "初识"} · 只影响语气，不锁功能",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (emotion != null) {
                    val micro = buildList {
                        if (emotion.joy > 0f) add("喜悦 ${"%.2f".format(emotion.joy)}")
                        if (emotion.warmth > 0f) add("温暖 ${"%.2f".format(emotion.warmth)}")
                        if (emotion.sadness > 0f) add("低落 ${"%.2f".format(emotion.sadness)}")
                        if (emotion.anxiety > 0f) add("不安 ${"%.2f".format(emotion.anxiety)}")
                        if (emotion.irritation > 0f) add("烦躁 ${"%.2f".format(emotion.irritation)}")
                    }
                    Text(
                        "此刻情绪：${if (emotion.valence >= 0) "+" else ""}${emotion.valence}" +
                            (emotion.negativeMode?.let { " · ${it.name}" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (micro.isNotEmpty()) {
                        Text(
                            micro.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                state.personaState?.activeExpectation?.let { expectation ->
                    Text(
                        "TA 在等：${expectation.text}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                SettingSwitchRow(
                    title = "感情发展",
                    description = "默认关闭；开启后关系会朝更亲近的方向走。",
                    checked = state.persona?.relationshipEnabled == true,
                    onCheckedChange = onToggleRelationship,
                )
            }
        }
        item {
            SectionCard("人格设定") {
                Text(
                    state.persona?.systemPrompt.orEmpty().ifBlank { "（还没有写人格提示词）" },
                    style = MaterialTheme.typography.bodyMedium,
                )
                val style = state.persona?.style
                if (style != null) {
                    Text(
                        "语气：${style.tone.ifBlank { "未设置" }} · 称呼你为「${style.addressForUser}」· 回复${style.responseLength.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            SectionCard(
                title = "表达学习",
                trailing = {
                    Text(
                        "待审核 ${state.pendingExpressionRules.size} · 已采纳 ${state.adoptedRuleCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                Text(
                    "从获准的会话里学到的说话方式，默认人工确认；每轮最多注入 2 条。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.expressionRuns.firstOrNull()?.let { run ->
                    Text(
                        "最近一次学习：${run.state.name} · ${formatDateTime(run.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.expressionRules.isEmpty()) {
                    Text("还没有候选规则。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    state.expressionRules.forEach { rule ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenRule(rule) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        rule.observation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${rule.dimension.displayName()} · ${rule.state.displayName()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PersonaDetailRoute(
    viewModel: PersonaDetailViewModel,
    tab: PersonaTab,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // tab 改为页内状态：不再 push 新路由，返回键直接回联系人页。
    var selectedRoute by rememberSaveable { mutableStateOf(tab.route) }
    val selectedTab = PersonaTab.fromRoute(selectedRoute)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        viewModel.updateAvatar(uri.toString())
        scope.launch { snackbarHostState.showSnackbar("已更换头像") }
    }

    var reviewingRule by remember { mutableStateOf<ExpressionRule?>(null) }
    var memoryDialogOpen by remember { mutableStateOf(false) }
    var memoryDraft by remember { mutableStateOf<MemoryItem?>(null) }
    var pendingMemoryDelete by remember { mutableStateOf<MemoryItem?>(null) }
    var diaryDialogOpen by remember { mutableStateOf(false) }
    var diaryDraft by remember { mutableStateOf<DiaryEntry?>(null) }
    var pendingDiaryDelete by remember { mutableStateOf<DiaryEntry?>(null) }
    var dreamToView by remember { mutableStateOf<Dream?>(null) }
    var emotionDialogOpen by remember { mutableStateOf(false) }

    PersonaDetailScreen(
        state = state,
        tab = selectedTab,
        onTabChange = { selectedRoute = it.route },
        onBack = onBack,
        onToggleRelationship = viewModel::toggleRelationship,
        onOpenRule = { reviewingRule = it },
        onMemoryQueryChange = viewModel::setMemoryQuery,
        onAddMemory = {
            memoryDraft = null
            memoryDialogOpen = true
        },
        onEditMemory = {
            memoryDraft = it
            memoryDialogOpen = true
        },
        onDeleteMemory = { pendingMemoryDelete = it },
        onAddDiary = {
            diaryDraft = null
            diaryDialogOpen = true
        },
        onEditDiary = {
            diaryDraft = it
            diaryDialogOpen = true
        },
        onOpenDream = { dreamToView = it },
        onAddEmotion = { emotionDialogOpen = true },
        onPickAvatar = { avatarLauncher.launch(arrayOf("image/*")) },
        onResetAvatar = {
            viewModel.updateAvatar(null)
            scope.launch { snackbarHostState.showSnackbar("已恢复默认头像") }
        },
        modifier = modifier,
    )

    reviewingRule?.let { rule ->
        ExpressionReviewDialog(
            rule = rule,
            onDismiss = { reviewingRule = null },
            onAction = { action, edited ->
                viewModel.reviewRule(rule.id, action, edited)
                reviewingRule = null
                scope.launch { snackbarHostState.showSnackbar(ruleActionMessage(action)) }
            },
        )
    }

    if (memoryDialogOpen) {
        val draft = memoryDraft
        MemoryEditDialog(
            memory = draft,
            onDismiss = { memoryDialogOpen = false },
            onSave = { content, keywords, level, importance ->
                if (draft == null) {
                    viewModel.addMemory(content, keywords, level, importance)
                } else {
                    viewModel.updateMemory(
                        draft.copy(content = content, keywords = keywords, level = level, importance = importance),
                    )
                }
                memoryDialogOpen = false
            },
        )
    }

    pendingMemoryDelete?.let { memory ->
        ConfirmDialog(
            title = "删除这条记忆？",
            text = memory.content.take(40),
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                pendingMemoryDelete = null
                viewModel.deleteMemory(memory.id)
            },
            onDismiss = { pendingMemoryDelete = null },
        )
    }

    if (diaryDialogOpen) {
        val draft = diaryDraft
        DiaryEditDialog(
            entry = draft,
            onDismiss = { diaryDialogOpen = false },
            onSave = { text ->
                if (draft == null) viewModel.addDiary(text) else viewModel.updateDiary(draft, text)
                diaryDialogOpen = false
            },
            onDelete = if (draft == null) null else {
                {
                    diaryDialogOpen = false
                    pendingDiaryDelete = draft
                }
            },
        )
    }

    pendingDiaryDelete?.let { entry ->
        ConfirmDialog(
            title = "删除这篇日记？",
            text = "${entry.date} · ${entry.text.take(40)}",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                pendingDiaryDelete = null
                viewModel.deleteDiary(entry.id)
            },
            onDismiss = { pendingDiaryDelete = null },
        )
    }

    dreamToView?.let { dream -> DreamDetailDialog(dream = dream, onDismiss = { dreamToView = null }) }

    if (emotionDialogOpen) {
        EmotionLogDialog(
            onDismiss = { emotionDialogOpen = false },
            onSave = { valence, labels, note ->
                viewModel.addEmotionLog(valence, labels, note)
                emotionDialogOpen = false
            },
        )
    }
}

private fun ruleActionMessage(action: ExpressionReviewAction): String = when (action) {
    ExpressionReviewAction.ADOPT -> "已采纳，之后会按轮换注入"
    ExpressionReviewAction.REJECT -> "已拒绝"
    ExpressionReviewAction.EDIT -> "已按你的修改保存并采纳"
    ExpressionReviewAction.RECONSIDER -> "已放回待重审"
    ExpressionReviewAction.RETIRE -> "已退休，不再注入"
}
