package com.yanwenzi.peixue.ui.util

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 轻量图片加载：只做缩略图/预览，避免为预览引入图片库依赖。
 * 读取失败（无权限、URI 失效）时返回 null，由调用方回退到占位图标。
 */
@Composable
fun rememberUriImageBitmap(uri: String?, maxDimension: Int = 512): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(initialValue = null, uri, maxDimension) {
        value = if (uri.isNullOrBlank()) null else withContext(Dispatchers.IO) { decodeScaled(context, uri, maxDimension) }
    }.value
}

private fun decodeScaled(context: Context, uri: String, maxDimension: Int): ImageBitmap? = runCatching {
    val parsed = Uri.parse(uri)
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
    }
    resolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
}.getOrNull()

private fun sampleSize(width: Int, height: Int, maxDimension: Int): Int {
    var sample = 1
    var longest = maxOf(width, height)
    while (longest / sample > maxDimension) sample *= 2
    return sample
}
