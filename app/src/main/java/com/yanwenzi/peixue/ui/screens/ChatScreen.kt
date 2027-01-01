package com.yanwenzi.peixue.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Attachment
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.ui.components.CapsuleTopBar
import com.yanwenzi.peixue.ui.components.ChatInputBar
import com.yanwenzi.peixue.ui.components.EmptyState
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.BannerTone
import com.yanwenzi.peixue.ui.components.MessageBubble
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.state.ChatUiState
import com.yanwenzi.peixue.ui.system.AttachmentFactory
import com.yanwenzi.peixue.ui.viewmodel.ChatViewModel
import kotlinx.coroutines.launch
import java.time.Duration

/**
 * 聊天页（ChatGPT 式）：左上胶囊 = 返回 + 头像；底部圆角输入框 +「+」+ 蓝色圆形按钮。
 * 全局一条聊天记录，切换人格只换头像与语气。
 */
@Composable
fun ChatScreen(
    state: ChatUiState,
    draft: String,
    onDraftChange: (String) -> Unit = {},
    onSend: () -> Unit = {},
    onOpenAttachmentMenu: () -> Unit = {},
    onRemoveAttachment: (String) -> Unit = {},
    onVoiceClick: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenPersona: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    onRetry: (Message) -> Unit = {},
    onDelete: (Message) -> Unit = {},
    onCopy: (Message) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val lastContent = state.messages.lastOrNull()?.content
    LaunchedEffect(state.messages.size, lastContent) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    // 输入栏贴着键盘走：底部只吃「键盘与导航栏中较高的那个」，不再叠加导航栏或底栏的留白。
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        CapsuleTopBar(
            persona = state.activePersona,
            subtitle = state.activePersona?.tagline?.takeIf { it.isNotBlank() } ?: "全局聊天记录 · 换人格不丢上下文",
            onBack = onBack,
            onAvatarClick = { state.activePersona?.let { onOpenPersona(it.id) } },
        )
        ScreenStatus(state)
        if (state.unsupportedVision) {
            InfoBanner(
                "当前模型不支持视觉，请到设置里换用支持图片的模型。",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                tone = BannerTone.WARNING,
            )
        }
        if (state.messages.isEmpty() && !state.isLoading) {
            EmptyState(
                icon = Icons.Filled.Forum,
                title = "还没有对话",
                description = "可以从「今天先做哪一件」开始，或者直接说说现在的心情。",
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(state.messages, key = { _, message -> message.id }) { index, message ->
                    val previous = state.messages.getOrNull(index - 1)
                    val showTime = previous == null ||
                        Duration.between(previous.createdAt, message.createdAt).toMinutes() >= 5
                    MessageBubble(
                        message = message,
                        showTime = showTime,
                        onRetry = { onRetry(message) },
                        onDelete = { onDelete(message) },
                        onCopy = { onCopy(message) },
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ChatInputBar(
            draft = draft,
            onDraftChange = onDraftChange,
            attachments = state.pendingAttachments,
            onRemoveAttachment = onRemoveAttachment,
            onSend = onSend,
            onOpenAttachmentMenu = onOpenAttachmentMenu,
            onVoiceClick = onVoiceClick,
            isSending = state.isSending,
            placeholder = "和 ${state.activePersona?.name ?: "AI"} 说点什么",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoute(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onOpenPersona: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var menuOpen by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.addAttachment(AttachmentFactory.image(context, uri))
        }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.addAttachment(AttachmentFactory.image(context, uri))
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val attachment = AttachmentFactory.textFile(context, uri)
        if (attachment == null) {
            scope.launch { snackbarHostState.showSnackbar("只支持 txt / md 文本文件，且内容不能为空") }
        } else {
            viewModel.addAttachment(attachment)
        }
    }

    ChatScreen(
        state = state,
        draft = draft,
        onDraftChange = viewModel::onDraftChange,
        onSend = viewModel::send,
        onOpenAttachmentMenu = { menuOpen = true },
        onRemoveAttachment = viewModel::removeAttachment,
        onVoiceClick = { scope.launch { snackbarHostState.showSnackbar("首版不做语音输入，先打字吧") } },
        onBack = onBack,
        onOpenPersona = onOpenPersona,
        onRetry = viewModel::retry,
        onDelete = { viewModel.deleteMessage(it.id) },
        onCopy = { clipboard.setText(AnnotatedString(it.content)) },
        modifier = modifier,
    )

    if (menuOpen) {
        AttachmentMenuSheet(
            visionModelConfigured = state.visionModelConfigured,
            onDismiss = { menuOpen = false },
            onCamera = {
                menuOpen = false
                val uri = AttachmentFactory.newCameraUri(context)
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            },
            onPhoto = {
                menuOpen = false
                photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onFile = {
                menuOpen = false
                fileLauncher.launch(arrayOf("text/*"))
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachmentMenuSheet(
    visionModelConfigured: Boolean,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onPhoto: () -> Unit,
    onFile: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                "发给 ${if (visionModelConfigured) "AI" else "AI（未配置视觉模型）"}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            ListItem(
                headlineContent = { Text("拍照") },
                supportingContent = { Text("拍下题目或笔记给 AI 看") },
                leadingContent = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onCamera),
            )
            ListItem(
                headlineContent = { Text("照片") },
                supportingContent = { Text("从相册选择图片") },
                leadingContent = { Icon(Icons.Filled.Photo, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onPhoto),
            )
            ListItem(
                headlineContent = { Text("文件") },
                supportingContent = { Text("txt / md 会读成文本一起发送") },
                leadingContent = { Icon(Icons.Filled.Description, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onFile),
            )
            if (!visionModelConfigured) {
                InfoBanner(
                    "还没有填写视觉模型，发图片可能被接口拒绝；可在设置 → 接口里补充。",
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    tone = BannerTone.WARNING,
                )
            }
        }
    }
}
