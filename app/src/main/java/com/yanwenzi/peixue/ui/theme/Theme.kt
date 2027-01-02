package com.yanwenzi.peixue.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yanwenzi.peixue.domain.model.AppearanceThemeIds

/** 品牌蓝：发送键、选中态、主按钮统一用它，也是默认配色主题。 */
val PeixueBlue = Color(0xFF3568D4)
val PeixueBlueDark = Color(0xFFB2C5FF)

private val PeixueTypography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

private val PeixueShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** 页面统一留白，避免各屏各写一套 dp。 */
data class PeixueSpacing(
    val pageHorizontal: Dp = 16.dp,
    val sectionGap: Dp = 12.dp,
    val itemGap: Dp = 8.dp,
    val cardPadding: Dp = 16.dp,
)

val LocalSpacing = staticCompositionLocalOf { PeixueSpacing() }

/**
 * 全局主题：是否深色由设置里的深色模式决定（调用方已解析），
 * 动态颜色仅在开启且 Android 12+ 生效，否则使用选中 themeId 对应的静态浅/深色板。
 */
@Composable
fun PeixueTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    themeId: String = AppearanceThemeIds.BLUE,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = shouldUseDynamicColor(dynamicColor, Build.VERSION.SDK_INT)
    val colorScheme = when {
        useDynamic && darkTheme -> dynamicDarkColorScheme(context)
        useDynamic -> dynamicLightColorScheme(context)
        else -> themeColorScheme(themeId, darkTheme)
    }
    CompositionLocalProvider(LocalSpacing provides PeixueSpacing()) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PeixueTypography,
            shapes = PeixueShapes,
            content = content,
        )
    }
}
