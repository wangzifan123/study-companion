package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.ui.components.MainScreenHeader
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.state.ConversationItem
import com.yanwenzi.peixue.ui.state.ConversationUiState
import com.yanwenzi.peixue.ui.util.formatDayLabel
import com.yanwenzi.peixue.ui.util.formatTime
import com.yanwenzi.peixue.ui.viewmodel.ConversationListViewModel
import java.time.Instant
import java.time.LocalDate

/**
 * 消息列表（类 QQ）：每个人格一条会话，点进去才是聊天页。
 * 聊天记录全局只有一条，切换人格只换头像与语气。
 */
@Composable
fun ConversationListScreen(
    state: ConversationUiState,
    onOpenChat: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item { MainScreenHeader("消息", "点开一个人格开始聊天；聊天记录全局只有一条") }
        item { ScreenStatus(state) }
        items(state.conversations, key = { it.persona.id }) { item ->
            ConversationRow(item = item, onClick = { onOpenChat(item.persona.id) })
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(start = 84.dp),
            )
        }
        if (state.conversations.isEmpty() && !state.isLoading) {
            item {
                Text(
                    "还没有陪伴者，去「联系人」里添加一个吧。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun ConversationRow(item: ConversationItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonaAvatar(item.persona, size = 52.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    item.persona.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.isActive) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            "使用中",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                previewOf(item.lastMessage),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            item.lastMessage?.let { timeLabel(it.createdAt) }.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun previewOf(message: Message?): String = when {
    message == null -> "还没有聊过，点这里开始"
    message.content.isBlank() -> "[附件]"
    message.role == MessageRole.USER -> "我：${message.content}"
    else -> message.content
}

private fun timeLabel(at: Instant): String {
    val today = LocalDate.now()
    val date = at.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    return if (date == today) formatTime(at) else formatDayLabel(date, today)
}

@Composable
fun ConversationListRoute(
    viewModel: ConversationListViewModel,
    onOpenChat: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ConversationListScreen(
        state = state,
        onOpenChat = { personaId -> viewModel.open(personaId) { onOpenChat(personaId) } },
        modifier = modifier,
    )
}
