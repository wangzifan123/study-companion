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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.domain.model.MessageRole
import com.yanwenzi.peixue.ui.components.AiMessageRow
import com.yanwenzi.peixue.ui.components.EmptyState
import com.yanwenzi.peixue.ui.components.MainScreenHeader
import com.yanwenzi.peixue.ui.components.PersonaAvatar
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.components.rememberMainContentBottomPadding
import com.yanwenzi.peixue.ui.state.ConversationItem
import com.yanwenzi.peixue.ui.state.ConversationUiState
import com.yanwenzi.peixue.ui.util.formatDayLabel
import com.yanwenzi.peixue.ui.util.formatTime
import com.yanwenzi.peixue.ui.viewmodel.ConversationListViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 消息页：顶部只保留当前启用联系人的一条会话（点击进入聊天），
 * 下面整块是「AI 的消息」时间线（按日期分组，点击消息打开聊天）。
 */
@Composable
fun ConversationListScreen(
    state: ConversationUiState,
    onOpenChat: (String) -> Unit = {},
    onMessageClick: (Message) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val bottomPadding = rememberMainContentBottomPadding()
    val activeConversation = state.conversations.firstOrNull { it.isActive }
    val grouped = remember(state.aiMessages) {
        state.aiMessages.groupBy { it.createdAt.atZone(ZoneId.systemDefault()).toLocalDate() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding),
    ) {
        item { MainScreenHeader("消息") }
        item { ScreenStatus(state) }
        if (activeConversation != null) {
            item(key = "active-conversation") {
                ConversationRow(item = activeConversation, onClick = { onOpenChat(activeConversation.persona.id) })
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(start = 84.dp),
                )
            }
        } else if (!state.isLoading) {
            item {
                Text(
                    "还没有启用中的联系人，去「联系人」里选一个吧",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                )
            }
        }
        item {
            Text(
                "AI 的消息",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        if (state.aiMessages.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.NotificationsNone,
                    title = "今天 AI 还没主动找你",
                    description = "开始学习后，探班和复盘提醒会出现在这里。",
                )
            }
        } else {
            grouped.entries.sortedByDescending { it.key }.forEach { (date, messages) ->
                item(key = "day-$date") {
                    Text(
                        formatDayLabel(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
                items(messages, key = { it.id }) { message ->
                    AiMessageRow(message = message, onClick = { onMessageClick(message) })
                }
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
    val date = at.atZone(ZoneId.systemDefault()).toLocalDate()
    return if (date == today) formatTime(at) else formatDayLabel(date, today)
}

@Composable
fun ConversationListRoute(
    viewModel: ConversationListViewModel,
    onOpenChat: (String) -> Unit,
    onMessageClick: (Message) -> Unit = {},
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ConversationListScreen(
        state = state,
        onOpenChat = { personaId -> viewModel.open(personaId) { onOpenChat(personaId) } },
        onMessageClick = onMessageClick,
        modifier = modifier,
    )
}
