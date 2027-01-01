package com.yanwenzi.peixue.ui.system

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.yanwenzi.peixue.domain.model.Attachment
import java.io.File
import java.util.UUID

/** 把系统选择器返回的 URI 转成契约里的 [Attachment]。 */
object AttachmentFactory {

    fun image(context: Context, uri: Uri): Attachment.Image {
        val mime = ContentUriReader.mimeType(context, uri)
        return Attachment.Image(
            id = UUID.randomUUID().toString(),
            displayName = ContentUriReader.displayName(context, uri),
            mimeType = if (mime.startsWith("image/")) mime else "image/*",
            contentUri = uri.toString(),
        )
    }

    /** txt/md 读成文本；不支持的类型或读取失败返回 null，由调用方提示用户。 */
    fun textFile(context: Context, uri: Uri): Attachment.TextFile? {
        val name = ContentUriReader.displayName(context, uri)
        val mime = ContentUriReader.mimeType(context, uri)
        if (!ContentUriReader.isSupportedText(name, mime)) return null
        val text = ContentUriReader.readText(context, uri) ?: return null
        if (text.isBlank()) return null
        return Attachment.TextFile(
            id = UUID.randomUUID().toString(),
            displayName = name,
            mimeType = if (mime == "application/octet-stream") "text/plain" else mime,
            contentUri = uri.toString(),
            text = text,
        )
    }

    /** 拍照输出位置：应用缓存目录，经 FileProvider 暴露给系统相机。 */
    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File(dir, "camera-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
