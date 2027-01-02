package com.yanwenzi.peixue.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.ui.navigation.MainTab
import com.yanwenzi.peixue.ui.navigation.PersonaTab
import com.yanwenzi.peixue.ui.navigation.mainTabSelectionFraction
import com.yanwenzi.peixue.ui.state.ScreenUiState
import com.yanwenzi.peixue.ui.util.rememberUriImageBitmap

@Composable
fun MainScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        subtitle?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 主界面底栏浮岛尺寸：高 64dp、左右各留 16dp、离屏底 12dp、四角 24dp 大圆角。 */
val MAIN_BOTTOM_BAR_HEIGHT = 64.dp
val MAIN_BOTTOM_BAR_HORIZONTAL_MARGIN = 16.dp
val MAIN_BOTTOM_BAR_BOTTOM_MARGIN = 12.dp
val MAIN_BOTTOM_BAR_CORNER_RADIUS = 24.dp

/** 主界面列表内容在浮岛之上额外留出的余量，保证最后一项能完整滚出、不被浮岛挡住。 */
val MAIN_CONTENT_BOTTOM_GAP = 20.dp

/**
 * 主界面可滚动列表的底部留白：浮岛高度 + 离底边距 + 余量 + 系统导航栏高度。
 * 仅用于主界面（内容会延伸到浮岛下方）；子页面仍走 Scaffold 的 padding。
 */
fun mainContentBottomPadding(navigationBarHeight: Dp): Dp =
    MAIN_BOTTOM_BAR_HEIGHT + MAIN_BOTTOM_BAR_BOTTOM_MARGIN + MAIN_CONTENT_BOTTOM_GAP + navigationBarHeight

@Composable
fun rememberMainContentBottomPadding(): Dp =
    mainContentBottomPadding(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())

/**
 * 底部主 tab 浮岛：全宽悬浮、不与屏幕边缘接触，页面内容可以从它下方滚过。
 * 保留 Material 3 NavigationBar 的观感，但选中指示器改成
 * 跟着手指位置连续移动的圆角胶囊（直接用 pager 位置计算，不做点击后的二次动画），
 * 图标与文字颜色也按选中程度连续插值。
 *
 * [position] 用 lambda 传入：指示器在布局（placement）阶段读取 pager 位置，
 * 每个 tab 的着色只在各自的小作用域里重组，滑动时不会带动整条底栏重组。
 */
@Composable
fun MainBottomBar(position: () -> Float, onSelect: (Int) -> Unit) {
    val tabs = MainTab.entries
    val barHeight = MAIN_BOTTOM_BAR_HEIGHT
    val lastIndex = (tabs.size - 1).toFloat()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                start = MAIN_BOTTOM_BAR_HORIZONTAL_MARGIN,
                end = MAIN_BOTTOM_BAR_HORIZONTAL_MARGIN,
                bottom = MAIN_BOTTOM_BAR_BOTTOM_MARGIN,
            ),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(MAIN_BOTTOM_BAR_CORNER_RADIUS),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp,
            shadowElevation = 8.dp,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight),
            ) {
                val itemWidth = maxWidth / tabs.size
                val indicatorWidth = 64.dp.coerceAtMost(itemWidth - 8.dp)
                val indicatorHeight = 32.dp
                Box(
                    modifier = Modifier
                        .offset {
                            val clampedPosition = position().coerceIn(0f, lastIndex)
                            val indicatorOffset = itemWidth * clampedPosition + (itemWidth - indicatorWidth) / 2
                            IntOffset(indicatorOffset.roundToPx(), 8.dp.roundToPx())
                        }
                        .size(indicatorWidth, indicatorHeight)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                )
                Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    tabs.forEachIndexed { index, tab ->
                        MainBottomBarItem(
                            tab = tab,
                            index = index,
                            lastIndex = lastIndex,
                            indicatorWidth = indicatorWidth,
                            indicatorHeight = indicatorHeight,
                            position = position,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { onSelect(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainBottomBarItem(
    tab: MainTab,
    index: Int,
    lastIndex: Float,
    indicatorWidth: Dp,
    indicatorHeight: Dp,
    position: () -> Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val fraction = mainTabSelectionFraction(position().coerceIn(0f, lastIndex), index)
    val selected = fraction > 0.5f
    val tint = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSecondaryContainer,
        fraction,
    )
    Column(
        modifier = modifier.clickable(role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.width(indicatorWidth).height(indicatorHeight),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                tab.icon,
                contentDescription = tab.label,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            tab.label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 各屏统一的加载条与错误条；错误可带重试。 */
@Composable
fun ScreenStatus(state: ScreenUiState, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Column(modifier) {
        if (state.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        state.errorMessage?.let { error ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        error,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (onRetry != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "重试",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onRetry() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
}

@Composable
fun PersonaAvatar(
    persona: Persona?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    onClick: (() -> Unit)? = null,
) {
    val bitmap = rememberUriImageBitmap(persona?.avatarUri, maxDimension = 256)
    val clickable = if (onClick != null) {
        modifier
            .size(maxOf(size, 48.dp))
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        modifier.size(size)
    }
    Box(
        modifier = clickable
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .semantics {
                contentDescription = persona?.name?.let { "$it 的头像" } ?: "陪伴者头像"
            },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        } else {
            Text(
                persona?.name?.take(1) ?: "AI",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                style = if (size >= 40.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 人物详情顶部 4 个 tab（资料/记忆/日记/统计）。
 * [position] 是 HorizontalPager 的连续位置（0..3），下划线与文字颜色随左右滑动实时跟手，
 * 点 tab 由调用方用 animateScrollToPage 平滑切页。
 */
@Composable
fun PersonaTabRow(position: Float, onSelect: (PersonaTab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = PersonaTab.entries
    val clampedPosition = position.coerceIn(0f, (tabs.size - 1).toFloat())
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val itemWidth = maxWidth / tabs.size
            Row(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, tab ->
                    val fraction = mainTabSelectionFraction(clampedPosition, index)
                    val selected = fraction >= 0.5f
                    val tint = lerp(
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        MaterialTheme.colorScheme.primary,
                        fraction,
                    )
                    Tab(
                        selected = selected,
                        onClick = { onSelect(tab) },
                        modifier = Modifier.weight(1f),
                        selectedContentColor = tint,
                        unselectedContentColor = tint,
                        text = {
                            Text(
                                tab.label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = itemWidth * clampedPosition)
                    .width(itemWidth)
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        HorizontalDivider()
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    description: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun TagChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
        ),
        shape = RoundedCornerShape(percent = 50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
