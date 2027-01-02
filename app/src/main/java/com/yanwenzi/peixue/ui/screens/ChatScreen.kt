package com.yanwenzi.peixue.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.Attachment
import com.yanwenzi.peixue.domain.model.Message
import com.yanwenzi.peixue.ui.components.BannerTone
import com.yanwenzi.peixue.ui.components.CapsuleTopBar
import com.yanwenzi.peixue.ui.components.ChatInputBar
import com.yanwenzi.peixue.ui.components.EmptyState
import com.yanwenzi.peixue.ui.components.InfoBanner
import com.yanwenzi.peixue.ui.components.MessageBubble
import com.yanwenzi.peixue.ui.components.ScreenStatus
import com.yanwenzi.peixue.ui.state.ChatUiState
import com.yanwenzi.peixue.ui.system.AttachmentFactory
import com.yanwenzi.peixue.ui.viewmodel.ChatViewModel
import kotlinx.coroutines.launch
import java.time.Duration

/**
 * 聊天页（ChatGPT 式）：左上胶囊 = 返回 + 头像；底部胶囊输入栏 +「+」附件浮动卡片 + 主色圆形按钮。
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
    attachmentMenuOpen: Boolean = false,
    onDismissAttachmentMenu: () -> Unit = {},
    onCamera: () -> Unit = {},
    onPhoto: () -> Unit = {},
    onFile: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val lastContent = state.messages.lastOrNull()?.content
    LaunchedEffect(state.messages.size, lastContent) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    var inputBarHeightPx by remember { mutableIntStateOf(0) }
    val inputBarHeightDp = with(LocalDensity.current) { inputBarHeightPx.toDp() }

    // 输入栏贴着键盘走：底部只吃「键盘与导航栏中较高的那个」，不再叠加导航栏或底栏的留白。
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        Column(Modifier.fillMaxSize()) {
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
                modifier = Modifier.onSizeChanged { inputBarHeightPx = it.height },
            )
        }

        // 全屏透明关闭层：点卡片以外的任意位置收起附件菜单。
        if (attachmentMenuOpen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "关闭附件菜单",
                        onClick = onDismissAttachmentMenu,
                    ),
            )
        }

        // 锚定在输入栏上方 8dp、左对齐输入栏的浮动卡片（底部 = 输入栏高度 + 8dp）。
        AnimatedVisibility(
            visible = attachmentMenuOpen,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = inputBarHeightDp + 8.dp),
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                transformOrigin = TransformOrigin(0f, 1f),
            ),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.96f, animationSpec = tween(120)),
        ) {
            AttachmentMenuCard(
                onCamera = onCamera,
                onPhoto = onPhoto,
                onFile = onFile,
            )
        }
    }
}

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

    BackHandler(enabled = menuOpen) { menuOpen = false }

    fun notifyIfVisionModelMissing() {
        if (!state.visionModelConfigured) {
            scope.launch {
                snackbarHostState.showSnackbar("还没有填写视觉模型，发图片可能被接口拒绝；可在设置 → 接口里补充。")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.addAttachment(AttachmentFactory.image(context, uri))
            notifyIfVisionModelMissing()
        }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.addAttachment(AttachmentFactory.image(context, uri))
            notifyIfVisionModelMissing()
        }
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
        attachmentMenuOpen = menuOpen,
        onDismissAttachmentMenu = { menuOpen = false },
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
        modifier = modifier,
    )
}

/** 附件浮动卡片：拍照 / 照片 / 文件，一行三枚圆形图标 + 文字（QQ 加号面板式），整体约 110dp 高。 */
@Composable
private fun AttachmentMenuCard(
    onCamera: () -> Unit,
    onPhoto: () -> Unit,
    onFile: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AttachmentMenuAction(
                icon = Icons.Filled.CameraAlt,
                label = "拍照",
                onClick = onCamera,
                modifier = Modifier.weight(1f),
            )
            AttachmentMenuAction(
                icon = Icons.Filled.Photo,
                label = "照片",
                onClick = onPhoto,
                modifier = Modifier.weight(1f),
            )
            AttachmentMenuAction(
                icon = Icons.Filled.Description,
                label = "文件",
                onClick = onFile,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AttachmentMenuAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
        )
    }
}
