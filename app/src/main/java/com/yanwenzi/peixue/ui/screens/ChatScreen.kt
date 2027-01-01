package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.ui.components.*
import com.yanwenzi.peixue.ui.state.ChatUiState

@Composable
fun ChatScreen(
    state: ChatUiState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onAttachmentSelected: (String) -> Unit = {},
) {
    var attachmentMenuOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenStatus(state)
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PersonaAvatar(state.activePersona)
            Column {
                Text(state.activePersona?.name ?: "选择陪伴者", style = MaterialTheme.typography.titleMedium)
                Text("全局聊天记录 · 切换人格不会丢失上下文", style = MaterialTheme.typography.bodySmall)
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.messages, key = { it.id }) { message -> MessageBubble(message) }
            if (state.isSending && state.messages.none { it.content.isBlank() }) {
                item { Text("正在输入…", style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (state.unsupportedVision) {
            Text(
                "当前模型不支持视觉，请换用支持图片的模型。",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box {
                IconButton(onClick = { attachmentMenuOpen = true }) { Icon(Icons.Filled.Add, contentDescription = "添加附件") }
                DropdownMenu(expanded = attachmentMenuOpen, onDismissRequest = { attachmentMenuOpen = false }) {
                    listOf("拍照", "照片", "txt / md 文件").forEach { label ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            attachmentMenuOpen = false
                            onAttachmentSelected(label)
                        })
                    }
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("和 ${state.activePersona?.name ?: "AI"} 说点什么") },
                shape = RoundedCornerShape(28.dp),
                maxLines = 5,
            )
            FilledIconButton(
                onClick = onSend,
                enabled = draft.isNotBlank() && !state.isSending,
                modifier = Modifier.size(52.dp),
            ) {
                Icon(
                    if (draft.isBlank()) Icons.Filled.GraphicEq else Icons.AutoMirrored.Filled.Send,
                    contentDescription = if (draft.isBlank()) "声波" else "发送",
                )
            }
        }
    }
}
