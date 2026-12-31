package com.manyi.pinknotepro.preview

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import com.manyi.pinknotepro.data.BuiltinStickers
import com.manyi.pinknotepro.data.Repository
import java.io.ByteArrayInputStream
import java.io.File

/**
 * 离线资源拦截：WebView 只允许访问伪域名 https://pinknote.local 下的本地映射，
 * 其余一律 403 —— 预览不产生任何网络访问。
 *
 * 映射：
 *   /assets/web/<file>      → APK assets/web/
 *   /media/images/<name>    → filesDir/images/<name>
 *   /media/stickers/<name>  → filesDir/stickers/<name>
 *   /sticker/<key>.png      → 用户贴图（u_*.png）或 BuiltinStickers 现绘 PNG
 */
object PreviewAssets {

    private const val HOST = "pinknote.local"

    fun intercept(context: Context, url: String): WebResourceResponse {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return deny()
        if (uri.host != HOST) return deny()
        val path = uri.path ?: "/"
        return try {
            when {
                path == "/favicon.ico" -> WebResourceResponse("image/x-icon", null, ByteArrayInputStream(ByteArray(0)))
                path.startsWith("/assets/web/") -> fromAsset(context, Uri.decode(path.removePrefix("/assets/web/")))
                path.startsWith("/media/images/") -> {
                    val name = Uri.decode(path.removePrefix("/media/images/"))
                    fromFile(Repository.get(context).imageFile(name))
                }
                path.startsWith("/media/stickers/") -> {
                    val name = Uri.decode(path.removePrefix("/media/stickers/"))
                    fromFile(Repository.get(context).stickerFile(name))
                }
                path.startsWith("/sticker/") -> {
                    val raw = Uri.decode(path.removePrefix("/sticker/")).removeSuffix(".png")
                    val repo = Repository.get(context)
                    if (Repository.sanitizeName(raw) == null) deny()
                    else {
                        val userFile = repo.stickerFile("$raw.png")
                        if (userFile != null && userFile.exists()) fromFile(userFile)
                        else {
                            val png = BuiltinStickers.renderPng(raw, 256)
                            if (png != null) bytes("image/png", png) else notFound()
                        }
                    }
                }
                else -> notFound()
            }
        } catch (e: Exception) {
            notFound()
        }
    }

    private fun fromAsset(context: Context, rel: String): WebResourceResponse {
        if (rel.isEmpty() || rel.contains("..") || rel.startsWith("/")) return notFound()
        return try {
            val stream = context.assets.open("web/$rel")
            WebResourceResponse(mimeOf(rel), if (isTextMime(rel)) "utf-8" else null, stream)
        } catch (e: Exception) {
            notFound()
        }
    }

    private fun fromFile(file: File?): WebResourceResponse {
        if (file == null || !file.exists() || !file.isFile) return notFound()
        return try {
            WebResourceResponse(mimeOf(file.name), null, file.inputStream())
        } catch (e: Exception) {
            notFound()
        }
    }

    private fun bytes(mime: String, data: ByteArray): WebResourceResponse =
        WebResourceResponse(mime, null, ByteArrayInputStream(data))

    private fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "css" -> "text/css"
            "js", "mjs" -> "application/javascript"
            "html", "htm" -> "text/html"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "woff2" -> "font/woff2"
            "woff" -> "font/woff"
            "ttf" -> "font/ttf"
            "json" -> "application/json"
            else -> "application/octet-stream"
        }
    }

    private fun isTextMime(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("css", "js", "mjs", "html", "htm")
    }

    private fun deny(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private fun notFound(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
}
