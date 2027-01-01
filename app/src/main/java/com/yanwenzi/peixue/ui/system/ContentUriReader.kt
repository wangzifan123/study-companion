package com.yanwenzi.peixue.ui.system

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 输入边界的内容读取：图片只引用 content URI，txt/md 在这里读成文本。
 * 对应契约 07「图片以 content URI 引用，txt/md 在输入边界读取成文本」。
 */
object ContentUriReader {
    const val MAX_TEXT_CHARS = 40_000

    fun displayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
            }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "附件"
    }

    fun mimeType(context: Context, uri: Uri): String =
        runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "application/octet-stream"

    /** 读取纯文本；超过 [maxChars] 截断，读取失败返回 null。 */
    fun readText(context: Context, uri: Uri, maxChars: Int = MAX_TEXT_CHARS): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                val builder = StringBuilder()
                while (builder.length < maxChars) {
                    val line = reader.readLine() ?: break
                    builder.append(line).append('\n')
                }
                builder.toString().trim()
            }
        }
    }.getOrNull()

    fun isSupportedText(displayName: String, mimeType: String): Boolean =
        displayName.endsWith(".txt", ignoreCase = true) ||
            displayName.endsWith(".md", ignoreCase = true) ||
            mimeType.startsWith("text/")
}
