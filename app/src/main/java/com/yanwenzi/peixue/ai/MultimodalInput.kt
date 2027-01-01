package com.yanwenzi.peixue.ai

import android.content.Context
import com.yanwenzi.peixue.domain.model.Attachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Base64

/** Reads attachment bytes/text from a content URI. Swappable so tests do not need Android. */
interface AttachmentLoader {
    suspend fun readBytes(uri: String, maxBytes: Long): ByteArray?
    suspend fun readText(uri: String, maxChars: Int): String?
}

class AndroidAttachmentLoader(private val context: Context) : AttachmentLoader {
    override suspend fun readBytes(uri: String, maxBytes: Long): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { input ->
                readLimited(input, maxBytes)
            }
        }.getOrNull()
    }

    override suspend fun readText(uri: String, maxChars: Int): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { input ->
                val bytes = readLimited(input, maxChars.toLong() * 4 + 16)
                String(bytes, Charsets.UTF_8).take(maxChars)
            }
        }.getOrNull()
    }

    private fun readLimited(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IllegalArgumentException("文件过大")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}

/**
 * B15 multimodal input: images become OpenAI `image_url` content parts (base64 data URL);
 * txt/md files are read into text; other types and unsupported vision produce clear errors.
 */
object MultimodalInput {
    const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    const val MAX_TEXT_CHARS = 32_000
    private val TEXT_EXTENSIONS = setOf("txt", "md", "markdown", "text")
    private val IMAGE_MIME_BY_EXTENSION = mapOf(
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "heic" to "image/heic",
    )

    fun isSupportedTextFile(name: String, mimeType: String?): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = mimeType.orEmpty().lowercase()
        return ext in TEXT_EXTENSIONS || mime == "text/plain" || mime == "text/markdown" || mime.startsWith("text/")
    }

    fun isImage(name: String, mimeType: String?): Boolean {
        val mime = mimeType.orEmpty().lowercase()
        if (mime.startsWith("image/")) return true
        return name.substringAfterLast('.', "").lowercase() in IMAGE_MIME_BY_EXTENSION
    }

    fun resolveImageMime(name: String, declared: String?): String {
        val mime = declared.orEmpty().lowercase()
        if (mime.startsWith("image/") && mime != "image/*") return mime
        return IMAGE_MIME_BY_EXTENSION[name.substringAfterLast('.', "").lowercase()] ?: "image/jpeg"
    }

    fun dataUrl(mimeType: String, bytes: ByteArray): String =
        "data:$mimeType;base64," + Base64.getEncoder().encodeToString(bytes)

    fun formatTextFileForPrompt(file: Attachment.TextFile): String =
        "【文件：${file.displayName}】\n${file.text.take(MAX_TEXT_CHARS + 32)}"

    /**
     * Converts attachments into model content parts.
     * @throws AiException with BAD_REQUEST for unsupported/oversized/unreadable files.
     */
    suspend fun buildContentParts(attachments: List<Attachment>, loader: AttachmentLoader): List<AiContentPart> {
        if (attachments.isEmpty()) return emptyList()
        val parts = ArrayList<AiContentPart>()
        for (attachment in attachments) {
            when (attachment) {
                is Attachment.Image -> {
                    if (!isImage(attachment.displayName, attachment.mimeType)) {
                        throw AiException(AiErrorKind.BAD_REQUEST, "不支持的图片：${attachment.displayName}")
                    }
                    val mime = resolveImageMime(attachment.displayName, attachment.mimeType)
                    val bytes = loader.readBytes(attachment.contentUri, MAX_IMAGE_BYTES)
                        ?: throw AiException(AiErrorKind.BAD_REQUEST, "无法读取图片：${attachment.displayName}")
                    if (bytes.isEmpty()) throw AiException(AiErrorKind.BAD_REQUEST, "图片为空：${attachment.displayName}")
                    if (bytes.size > MAX_IMAGE_BYTES) throw AiException(AiErrorKind.BAD_REQUEST, "图片太大（上限 8MB）：${attachment.displayName}")
                    parts += AiContentPart.ImageUrl(dataUrl(mime, bytes))
                }
                is Attachment.TextFile -> {
                    if (!isSupportedTextFile(attachment.displayName, attachment.mimeType)) {
                        throw AiException(AiErrorKind.BAD_REQUEST, "只支持 txt / md 文本文件：${attachment.displayName}")
                    }
                    val text = attachment.text.ifBlank { loader.readText(attachment.contentUri, MAX_TEXT_CHARS).orEmpty() }
                    if (text.isBlank()) throw AiException(AiErrorKind.BAD_REQUEST, "文件内容为空或无法读取：${attachment.displayName}")
                    val clipped = if (text.length > MAX_TEXT_CHARS) {
                        text.take(MAX_TEXT_CHARS) + "\n…（文件过长，已截断）"
                    } else {
                        text
                    }
                    parts += AiContentPart.Text(formatTextFileForPrompt(attachment.copy(text = clipped)))
                }
            }
        }
        return parts
    }

    /** Builds the user message content: the text turn first, then attachment parts. */
    suspend fun buildUserParts(
        text: String,
        attachments: List<Attachment>,
        loader: AttachmentLoader,
    ): List<AiContentPart> {
        val parts = ArrayList<AiContentPart>()
        if (text.isNotBlank()) parts += AiContentPart.Text(text)
        parts += buildContentParts(attachments, loader)
        if (parts.isEmpty()) parts += AiContentPart.Text("")
        return parts
    }
}
