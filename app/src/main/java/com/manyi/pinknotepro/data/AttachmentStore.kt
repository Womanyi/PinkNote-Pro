package com.manyi.pinknotepro.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 附件存储：系统文件选择器 URI → 复制到私有目录 filesDir/attachments/<id>.<ext>。
 * 单文件上限 100MB；不申请存储权限。
 */
object AttachmentStore {

    const val MAX_BYTES = 100L * 1024 * 1024

    sealed class Outcome {
        data class Added(val attachment: Attachment) : Outcome()
        data class TooLarge(val name: String, val limit: Long) : Outcome()
        data class Failed(val name: String, val reason: String) : Outcome()
    }

    fun displayName(context: Context, uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        }
        val fallback = uri.lastPathSegment?.substringAfterLast('/') ?: "附件"
        return (name ?: fallback).ifBlank { "附件" }.take(120)
    }

    fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    fun add(context: Context, repo: Repository, uri: Uri): Outcome {
        val name = displayName(context, uri)
        val resolver = context.contentResolver
        val mime = runCatching { resolver.getType(uri) }.getOrNull() ?: guessMime(name)
        val tmp = File(repo.attachmentsDir, "tmp_${UUID.randomUUID()}.part")
        var total = 0L
        var ok = false
        try {
            val input = resolver.openInputStream(uri) ?: return Outcome.Failed(name, "无法读取该文件")
            input.use { ins ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = ins.read(buf)
                        if (r < 0) break
                        total += r
                        if (total > MAX_BYTES) {
                            return Outcome.TooLarge(name, MAX_BYTES)
                        }
                        out.write(buf, 0, r)
                    }
                }
            }
            ok = true
        } catch (e: Exception) {
            return Outcome.Failed(name, e.message ?: "读取失败")
        } finally {
            if (!ok && tmp.exists()) runCatching { tmp.delete() }
        }
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        val rawExt = name.substringAfterLast('.', "")
        val ext = rawExt.lowercase().filter { it.isLetterOrDigit() }.take(8)
        val fileName = if (ext.isEmpty()) id else "$id.$ext"
        val target = File(repo.attachmentsDir, fileName)
        if (!tmp.renameTo(target)) {
            runCatching { tmp.copyTo(target, overwrite = true) }
            runCatching { tmp.delete() }
        }
        if (!target.exists()) return Outcome.Failed(name, "写入失败")
        val att = Attachment(id, name, fileName, mime, total, System.currentTimeMillis())
        return Outcome.Added(att)
    }

    fun delete(repo: Repository, att: Attachment) {
        runCatching { repo.attachmentFile(att).takeIf { it.exists() }?.delete() }
    }

    /** 根据 MIME / 扩展名给出文件类型分类（用于自绘图标与配色）。 */
    fun kindOf(mime: String, name: String): String {
        val m = mime.lowercase()
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            m == "application/pdf" || ext == "pdf" -> "pdf"
            ext in setOf("doc", "docx", "odt", "rtf", "pages") || m.startsWith("application/msword") || m.contains("wordprocessingml") -> "doc"
            ext in setOf("xls", "xlsx", "ods", "csv", "numbers") || m.contains("spreadsheetml") || m.contains("ms-excel") -> "sheet"
            ext in setOf("ppt", "pptx", "odp", "key") || m.contains("presentationml") || m.contains("ms-powerpoint") -> "slide"
            m.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "svg") -> "image"
            m.startsWith("audio/") || ext in setOf("mp3", "wav", "flac", "aac", "ogg", "m4a") -> "audio"
            m.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "3gp") -> "video"
            ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") -> "archive"
            ext in setOf("kt", "java", "py", "js", "ts", "json", "xml", "html", "css", "c", "cpp", "h", "go", "rs", "sh", "yaml", "yml") -> "code"
            m.startsWith("text/") || ext in setOf("txt", "md", "log") -> "text"
            else -> "generic"
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f MB", mb)
        return String.format("%.2f GB", mb / 1024.0)
    }
}
