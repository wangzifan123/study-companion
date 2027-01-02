package com.yanwenzi.peixue.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.R

/**
 * 供应商预设 id → 本地矢量 Logo（离线可用，不依赖网络图片）。
 * 注意：这里只放有官方 Logo 的预设；自定义等没有 Logo 的返回 0，卡片会退回名称首字。
 */
private val PROVIDER_LOGO_RES: Map<String, Int> = mapOf(
    "deepseek" to R.drawable.ic_provider_deepseek,
    "siliconflow" to R.drawable.ic_provider_siliconflow,
    "dashscope" to R.drawable.ic_provider_qwen,
    "moonshot" to R.drawable.ic_provider_kimi,
    "zhipu" to R.drawable.ic_provider_zhipu,
    "openai" to R.drawable.ic_provider_openai,
    "openrouter" to R.drawable.ic_provider_openrouter,
    "ollama" to R.drawable.ic_provider_ollama,
)

/** 供应商预设 id → 本地矢量 Logo 资源 id；没有对应 Logo 时返回 0。 */
@DrawableRes
fun providerLogoRes(presetId: String?): Int = PROVIDER_LOGO_RES[presetId] ?: 0

/** 供应商预设 id → 品牌色（ARGB，不透明）；未知预设返回 null。 */
fun providerBrandColor(presetId: String?): Long? = PROVIDER_BRAND_COLORS[presetId]

private val PROVIDER_BRAND_COLORS: Map<String, Long> = mapOf(
    "deepseek" to 0xFF4D6BFE,
    "siliconflow" to 0xFF6E29F5,
    "dashscope" to 0xFF082DFF,
    "moonshot" to 0xFF000000,
    "zhipu" to 0xFF3859FF,
    "openai" to 0xFF10A37F,
    "openrouter" to 0xFF64748B,
    "ollama" to 0xFF000000,
)

/**
 * 预设卡片数据：不可变，字段都是基本类型/字符串，方便 Compose 跳过不必要的重组。
 * [logoRes] 为 0 时表示没有官方 Logo，卡片用名称首字兜底。
 */
@Immutable
data class ProviderPresetCardItem(
    val id: String?,
    val name: String,
    val baseUrl: String,
    @DrawableRes val logoRes: Int = providerLogoRes(id),
    val brandColorArgb: Long? = providerBrandColor(id),
)

/**
 * 供应商预设小卡片：左侧 40dp 圆形底 + 官方 Logo（缺 Logo 时用名称首字），
 * 右侧名字与 baseUrl，点击即套用预设。
 */
@Composable
fun ProviderPresetCard(
    item: ProviderPresetCardItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = if (selected) MaterialTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurface
    val hasLogo = item.logoRes != 0
    val brandColor = item.brandColorArgb?.let { Color(it) }
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            hasLogo -> brandColor ?: MaterialTheme.colorScheme.primary
                            selected -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.primaryContainer
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (hasLogo) {
                    Image(
                        painter = painterResource(item.logoRes),
                        contentDescription = "${item.name} Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(26.dp),
                    )
                } else {
                    Text(
                        text = item.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.baseUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 兼容旧调用的重载：只有名字和 baseUrl 时用首字兜底图标。
 * 新代码请传 [ProviderPresetCardItem]，这样能自动拿到官方 Logo 与品牌色。
 */
@Composable
fun ProviderPresetCard(
    name: String,
    baseUrl: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ProviderPresetCard(
        item = ProviderPresetCardItem(id = null, name = name, baseUrl = baseUrl, logoRes = 0, brandColorArgb = null),
        selected = selected,
        onClick = onClick,
        modifier = modifier,
    )
}

/** 一行两张预设卡片（奇数时最后一张占半行，保持左右等宽）；供网格与懒加载列表复用。 */
@Composable
fun ProviderPresetRow(
    rowItems: List<ProviderPresetCardItem>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rowItems.forEach { item ->
            val click = remember(item.id, onSelect) { { onSelect(item.id) } }
            ProviderPresetCard(
                item = item,
                selected = item.id != null && item.id == selectedId,
                onClick = click,
                modifier = Modifier.weight(1f),
            )
        }
        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
    }
}

/**
 * 把预设卡片按两列拆成 LazyColumn 的扁平 item，按行懒加载。
 * 直接加在已有的 LazyColumn 里即可，不要嵌套 LazyVerticalGrid。
 */
fun LazyListScope.providerPresetRows(
    presets: List<ProviderPresetCardItem>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    keyPrefix: String = "provider-preset-row",
) {
    presets.chunked(2).forEachIndexed { index, rowItems ->
        item(key = "$keyPrefix-$index") {
            ProviderPresetRow(
                rowItems = rowItems,
                selectedId = selectedId,
                onSelect = onSelect,
            )
        }
    }
}

/** 两列卡片网格（非懒加载，供引导页等本身不在 LazyColumn 里的小列表使用）。 */
@Composable
fun ProviderPresetGrid(
    items: List<ProviderPresetCardItem>,
    selectedId: String? = null,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { rowItems ->
            ProviderPresetRow(
                rowItems = rowItems,
                selectedId = selectedId,
                onSelect = onSelect,
            )
        }
    }
}
