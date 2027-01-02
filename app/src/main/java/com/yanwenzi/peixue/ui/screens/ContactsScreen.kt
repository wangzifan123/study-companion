package com.yanwenzi.peixue.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.ui.components.ConfirmDialog
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.MainScreenHeader
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.TagChip
import com.yanwenzi.peixue.ui.state.ContactsUiState
import com.yanwenzi.peixue.ui.util.displayName
import com.yanwenzi.peixue.ui.viewmodel.ContactsViewModel
import kotlinx.coroutines.launch

/**
 * 联系人：人格列表（3 预置 + 自定义），点进去是角色页的 4 个 tab。
 */
@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onActivate: (String) -> Unit = {},
    onOpenPersona: (String) -> Unit = {},
    onCreateCustom: () -> Unit = {},
    modifier: Modifier = Modifier,
    onEditCustom: (String) -> Unit = {},
    onDeleteCustom: (Persona) -> Unit = {},
    onPickAvatar: (Persona) -> Unit = {},
    onResetAvatar: (Persona) -> Unit = {},
) {
    var pendingDelete by remember { mutableStateOf<Persona?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MainScreenHeader("联系人", "同一套记忆，不同的相处方式") }
        item { ScreenStatus(state) }
        item {
            InfoBanner(
                "同一时间只启用一个人格。切换后聊天记录共用，关系进度各自独立。",
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        items(state.personas, key = { it.id }) { persona ->
            PersonaCard(
                persona = persona,
                active = persona.id == state.activePersonaId,
                milestone = state.personaStates[persona.id]?.relationship?.milestone?.displayName(),
                onOpen = { onOpenPersona(persona.id) },
                onActivate = { onActivate(persona.id) },
                onEdit = { onEditCustom(persona.id) },
                onDelete = { pendingDelete = persona },
                onPickAvatar = { onPickAvatar(persona) },
                onResetAvatar = { onResetAvatar(persona) },
            )
        }
        item {
            OutlinedButton(
                onClick = onCreateCustom,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) { Text("自定义人格（问卷 → 试演 → 对照）") }
        }
    }

    pendingDelete?.let { persona ->
        ConfirmDialog(
            title = "删除「${persona.name}」？",
            text = "只会删除这个自定义人格，聊天记录和记忆都保留。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                pendingDelete = null
                onDeleteCustom(persona)
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonaCard(
    persona: Persona,
    active: Boolean,
    milestone: String?,
    onOpen: () -> Unit,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPickAvatar: () -> Unit,
    onResetAvatar: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { onOpen() },
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 左侧：名称 + 副标题 + 标签 + 切换/更多菜单（动作另起一行，不挤在右侧）。
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(persona.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (active) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                "使用中",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (persona.tagline.isNotBlank()) {
                    Text(persona.tagline, style = MaterialTheme.typography.bodyMedium)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TagChip(if (persona.isPreset) "预置" else "自定义")
                    milestone?.let { TagChip(it) }
                    TagChip(if (persona.relationshipEnabled) "感情发展开" else "感情发展关")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onActivate, enabled = !active) {
                        Text(if (active) "已启用" else "切换")
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多操作：${persona.name}")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("更换头像") },
                                onClick = {
                                    menuOpen = false
                                    onPickAvatar()
                                },
                            )
                            if (!persona.avatarUri.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text("恢复默认头像") },
                                    onClick = {
                                        menuOpen = false
                                        onResetAvatar()
                                    },
                                )
                            }
                            if (!persona.isPreset) {
                                DropdownMenuItem(
                                    text = { Text("编辑") },
                                    onClick = {
                                        menuOpen = false
                                        onEdit()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("删除") },
                                    onClick = {
                                        menuOpen = false
                                        onDelete()
                                    },
                                )
                            }
                        }
                    }
                }
            }
            // 右侧：头像放卡片最右，点击头像也弹出同一个「更换头像 / 恢复默认头像」菜单。
            PersonaAvatar(
                persona = persona,
                size = 56.dp,
                onClick = { menuOpen = true },
            )
        }
    }
}

@Composable
fun ContactsRoute(
    viewModel: ContactsViewModel,
    onOpenPersona: (String) -> Unit,
    onCreateCustom: () -> Unit,
    onEditCustom: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var pendingAvatarPersona by remember { mutableStateOf<Persona?>(null) }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val persona = pendingAvatarPersona
        pendingAvatarPersona = null
        if (uri == null || persona == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        viewModel.updateAvatar(persona, uri.toString())
        scope.launch { snackbarHostState.showSnackbar("已更换「${persona.name}」的头像") }
    }

    ContactsScreen(
        state = state,
        onActivate = { id ->
            viewModel.activate(id)
            val name = state.personas.firstOrNull { it.id == id }?.name.orEmpty()
            scope.launch { snackbarHostState.showSnackbar("已切换到 $name，聊天记录保持不变") }
        },
        onOpenPersona = onOpenPersona,
        onCreateCustom = onCreateCustom,
        onEditCustom = onEditCustom,
        onDeleteCustom = { persona ->
            viewModel.deletePersona(persona)
            scope.launch { snackbarHostState.showSnackbar("已删除「${persona.name}」") }
        },
        onPickAvatar = { persona ->
            pendingAvatarPersona = persona
            avatarLauncher.launch(arrayOf("image/*"))
        },
        onResetAvatar = { persona ->
            viewModel.updateAvatar(persona, null)
            scope.launch { snackbarHostState.showSnackbar("已恢复默认头像") }
        },
        modifier = modifier,
    )
}
