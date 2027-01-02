package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.ui.components.BannerTone
import com.yanwenzi.peixue.ui.components.ConfirmDialog
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.ProviderPresetCardItem
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.TagChip
import com.yanwenzi.peixue.ui.components.providerPresetRows
import com.yanwenzi.peixue.ui.state.ModelSettingsUiState
import com.yanwenzi.peixue.ui.system.API_PROVIDER_PRESETS
import com.yanwenzi.peixue.ui.system.ApiProvider
import com.yanwenzi.peixue.ui.system.presetById
import com.yanwenzi.peixue.ui.viewmodel.ModelSettingsViewModel
import kotlinx.coroutines.delay

/** 预设卡片数据只构建一次：卡片是 @Immutable 的，滚动时不需要反复新建对象。 */
private val PRESET_CARD_ITEMS: List<ProviderPresetCardItem> = API_PROVIDER_PRESETS.map { preset ->
    ProviderPresetCardItem(id = preset.id, name = preset.name, baseUrl = preset.baseUrl)
}
private val CUSTOM_PRESET_CARD = ProviderPresetCardItem(id = null, name = "自定义", baseUrl = "手动填写 Base URL")
private val ADD_PROVIDER_PRESET_ITEMS: List<ProviderPresetCardItem> = PRESET_CARD_ITEMS + CUSTOM_PRESET_CARD

/**
 * 模型设置：先看已有的供应商列表，再添加新的供应商；启用哪一个就会同步进接口设置。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelProvidersScreen(
    state: ModelSettingsUiState,
    onBack: () -> Unit = {},
    onStartCreate: (String?) -> Unit = {},
    onStartEdit: (String) -> Unit = {},
    onApplyPreset: (String) -> Unit = {},
    onDraftChange: ((ApiProvider) -> ApiProvider) -> Unit = {},
    onFetchModels: () -> Unit = {},
    onTest: () -> Unit = {},
    onSaveDraft: () -> Unit = {},
    onCancelDraft: () -> Unit = {},
    onSetActive: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<ApiProvider?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEditing) "供应商" else "模型设置") },
                navigationIcon = {
                    IconButton(onClick = { if (state.isEditing) onCancelDraft() else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            ScreenStatus(state)
            if (state.isEditing) {
                ProviderEditor(
                    state = state,
                    onApplyPreset = onApplyPreset,
                    onDraftChange = onDraftChange,
                    onFetchModels = onFetchModels,
                    onTest = onTest,
                    onSaveDraft = onSaveDraft,
                    onCancelDraft = onCancelDraft,
                )
            } else {
                ProviderList(
                    state = state,
                    onStartCreate = onStartCreate,
                    onStartEdit = onStartEdit,
                    onSetActive = onSetActive,
                    onDelete = { pendingDelete = it },
                )
            }
        }
    }

    pendingDelete?.let { provider ->
        ConfirmDialog(
            title = "删除「${provider.name}」？",
            text = "只会删除这个供应商配置；如果它正在启用，会自动换成列表里的下一个。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                pendingDelete = null
                onDelete(provider.id)
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun ProviderList(
    state: ModelSettingsUiState,
    onStartCreate: (String?) -> Unit,
    onStartEdit: (String) -> Unit,
    onSetActive: (String) -> Unit,
    onDelete: (ApiProvider) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "启用中的供应商会用于所有对话。密钥只保存在本机。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.message?.let { message -> item { InfoBanner(message) } }
        if (state.providers.isEmpty() && state.isLoaded) {
            item { Text("还没有供应商，先从下面的预设里加一个。", style = MaterialTheme.typography.bodyMedium) }
        }
        items(state.providers, key = { it.id }) { provider ->
            ProviderCard(
                provider = provider,
                active = provider.id == state.activeId,
                onSetActive = { onSetActive(provider.id) },
                onEdit = { onStartEdit(provider.id) },
                onDelete = { onDelete(provider) },
            )
        }
        item(key = "add-provider-title") {
            Text("添加新的供应商", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        // 预设按行拆成 LazyColumn 的扁平 item：滚到这一屏才组合对应行，不再一次性组合 9 张卡。
        providerPresetRows(
            presets = ADD_PROVIDER_PRESET_ITEMS,
            selectedId = null,
            onSelect = { presetId -> onStartCreate(presetId) },
            keyPrefix = "add-provider-preset",
        )
    }
}

@Composable
private fun ProviderCard(
    provider: ApiProvider,
    active: Boolean,
    onSetActive: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    provider.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (active) {
                    Surface(shape = MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.primary) {
                        Text(
                            "已启用",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                provider.baseUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "模型：${provider.model.ifBlank { "未选择" }}" +
                    if (provider.models.isNotEmpty()) "（共 ${provider.models.size} 个可选）" else "",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onSetActive, enabled = !active) { Text(if (active) "使用中" else "启用") }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "编辑 ${provider.name}") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "删除 ${provider.name}")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ProviderEditor(
    state: ModelSettingsUiState,
    onApplyPreset: (String) -> Unit,
    onDraftChange: ((ApiProvider) -> ApiProvider) -> Unit,
    onFetchModels: () -> Unit,
    onTest: () -> Unit,
    onSaveDraft: () -> Unit,
    onCancelDraft: () -> Unit,
) {
    val draft = state.draft ?: return
    var showKey by rememberSaveable { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    val preset = presetById(state.draftPresetId)

    // 地址或密钥变了就自动重新拉一次模型列表（防抖 600ms）。
    LaunchedEffect(draft.baseUrl, draft.apiKey) {
        val needsKey = preset?.requiresKey ?: true
        if (draft.baseUrl.startsWith("http") && (!needsKey || draft.apiKey.isNotBlank())) {
            delay(600)
            onFetchModels()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        providerPresetRows(
            presets = PRESET_CARD_ITEMS,
            selectedId = state.draftPresetId,
            onSelect = { presetId -> presetId?.let(onApplyPreset) },
            keyPrefix = "editor-provider-preset",
        )
        item {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { value -> onDraftChange { it.copy(name = value) } },
                label = { Text("名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = draft.baseUrl,
                onValueChange = { value -> onDraftChange { it.copy(baseUrl = value) } },
                label = { Text("Base URL") },
                placeholder = { Text("https://api.example.com/v1") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = draft.apiKey,
                onValueChange = { value -> onDraftChange { it.copy(apiKey = value) } },
                label = { Text("API Key") },
                placeholder = { Text(preset?.keyHint ?: "在供应商控制台创建") },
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
        }
        item {
            val hasModelOptions = draft.models.isNotEmpty()
            val menuExpanded = modelMenuExpanded && hasModelOptions
            ExposedDropdownMenuBox(
                expanded = menuExpanded,
                onExpandedChange = { if (hasModelOptions) modelMenuExpanded = !modelMenuExpanded },
            ) {
                OutlinedTextField(
                    value = draft.model,
                    onValueChange = { value -> onDraftChange { it.copy(model = value) } },
                    label = { Text("模型") },
                    placeholder = { Text("点右侧箭头选用已拉取的模型，或手动填写") },
                    singleLine = true,
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onFetchModels, enabled = !state.isFetchingModels) {
                                Icon(Icons.Filled.Refresh, contentDescription = "获取模型列表")
                            }
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuExpanded)
                        }
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { modelMenuExpanded = false },
                ) {
                    draft.models.take(120).forEach { model ->
                        val selected = model == draft.model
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
                                onDraftChange { it.copy(model = model) }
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
                    enabled = !state.isFetchingModels && draft.baseUrl.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text(if (state.isFetchingModels) "获取中…" else "获取模型") }
                OutlinedButton(
                    onClick = onTest,
                    enabled = !state.isTesting && draft.baseUrl.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text(if (state.isTesting) "测试中…" else "测试连接") }
            }
        }
        state.message?.let { message ->
            item {
                InfoBanner(
                    message,
                    tone = if (state.testPassed == false) BannerTone.ERROR else BannerTone.INFO,
                )
            }
        }
        if (draft.models.isNotEmpty()) {
            item {
                Text(
                    "可选模型（${draft.models.size}）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    draft.models.take(60).forEach { model ->
                        TagChip(
                            model,
                            selected = model == draft.model,
                            onClick = { onDraftChange { current -> current.copy(model = model) } },
                        )
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = draft.visionModel.orEmpty(),
                onValueChange = { value -> onDraftChange { it.copy(visionModel = value.ifBlank { null }) } },
                label = { Text("视觉模型（可空）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = draft.embeddingModel.orEmpty(),
                onValueChange = { value -> onDraftChange { it.copy(embeddingModel = value.ifBlank { null }) } },
                label = { Text("Embedding 模型（可空）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCancelDraft, modifier = Modifier.weight(1f)) { Text("取消") }
                Button(
                    onClick = onSaveDraft,
                    enabled = state.canSaveDraft,
                    modifier = Modifier.weight(1f),
                ) { Text("保存") }
            }
        }
        item {
            Text(
                "对话内容会发送给你启用的第三方接口；密钥只保存在本机。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ModelProvidersRoute(
    viewModel: ModelSettingsViewModel,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ModelProvidersScreen(
        state = state,
        onBack = onBack,
        onStartCreate = viewModel::startCreate,
        onStartEdit = viewModel::startEdit,
        onApplyPreset = viewModel::applyPreset,
        onDraftChange = viewModel::updateDraft,
        onFetchModels = viewModel::fetchModels,
        onTest = viewModel::testDraft,
        onSaveDraft = viewModel::saveDraft,
        onCancelDraft = viewModel::cancelDraft,
        onSetActive = viewModel::setActive,
        onDelete = viewModel::delete,
        modifier = modifier,
    )
}
