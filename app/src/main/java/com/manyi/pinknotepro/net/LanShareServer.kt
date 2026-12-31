package com.manyi.pinknotepro.net

import android.content.Context
import com.manyi.pinknotepro.data.BuiltinStickers
import com.manyi.pinknotepro.data.Json
import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.export.MarkdownExporter
import com.manyi.pinknotepro.data.Note
import com.manyi.pinknotepro.data.NoteBook
import com.manyi.pinknotepro.data.Repository
import com.manyi.pinknotepro.preview.PreviewHtml
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.util.Formats
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * 局域网分享（手写 ServerSocket HTTP/1.1，仅 GET/HEAD，只读非回收站笔记）。
 * 详情页复用 App 预览同一套 assets/web 渲染资源（markdown-it + KaTeX + highlight.js + 微涟 M3 CSS），
 * 图片 / 贴纸 / 附件通过本地路由提供；默认端口 8765，只在用户手动开启时监听。
 */
class LanShareServer(private val context: Context, val port: Int) {

    interface Listener {
        fun onRunning(port: Int) {}
        fun onError(message: String) {}
        fun onStopped() {}
    }

    @Volatile
    private var running = false
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private val repo: Repository get() = Repository.get(context)

    fun isRunning(): Boolean = running

    fun start(listener: Listener? = null) {
        if (running) return
        Thread({
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(port), 50)
                serverSocket = ss
                running = true
                listener?.onRunning(port)
                while (running) {
                    val client = try {
                        ss.accept()
                    } catch (e: Exception) {
                        break
                    }
                    pool.execute {
                        try {
                            handle(client)
                        } catch (_: Exception) {
                        } finally {
                            runCatching { client.close() }
                        }
                    }
                }
            } catch (e: Exception) {
                running = false
                listener?.onError(e.message ?: "无法在端口 $port 启动分享")
            } finally {
                if (!running) listener?.onStopped()
            }
        }, "PinkNote-LAN").start()
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { pool.shutdownNow() }
    }

    // ------------------------------------------------------------ request handling

    private fun handle(socket: Socket) {
        socket.soTimeout = 15000
        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
        val requestLine = reader.readLine() ?: return
        if (requestLine.length > 8192) {
            respondText(socket, 414, "URI 过长")
            return
        }
        val parts = requestLine.split(" ")
        if (parts.size < 3) {
            respondText(socket, 400, "请求格式不正确")
            return
        }
        val method = parts[0].uppercase()
        val target = parts[1]
        var headers = 0
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            if (++headers > 100) break
        }
        if (method != "GET" && method != "HEAD") {
            respondText(socket, 405, "仅支持 GET / HEAD 只读访问")
            return
        }
        val headOnly = method == "HEAD"
        val rawPath = target.substringBefore('?')
        val path = runCatching { URLDecoder.decode(rawPath.replace("+", "%2B"), "UTF-8") }.getOrDefault(rawPath)
        route(socket, path, headOnly)
    }

    private fun route(socket: Socket, path: String, headOnly: Boolean) {
        val p = Palette.of(context)
        val book = repo.book()
        when {
            path == "/" || path == "/index.html" -> {
                respondText(socket, 200, renderIndex(book, p), "text/html; charset=utf-8", headOnly)
            }
            path == "/api/notes" -> {
                respondText(socket, 200, renderApi(book), "application/json; charset=utf-8", headOnly)
            }
            path.startsWith("/note/") -> {
                val id = path.removePrefix("/note/")
                val note = book.note(id)
                if (note == null || note.deletedAt != null) respondText(socket, 404, "笔记不存在或已删除")
                else respondText(socket, 200, renderNote(note, book, p), "text/html; charset=utf-8", headOnly)
            }
            path.startsWith("/img/") -> {
                val f = repo.imageFile(path.removePrefix("/img/"))
                respondFile(socket, f, headOnly)
            }
            path.startsWith("/sticker/") -> {
                val raw = path.removePrefix("/sticker/").removeSuffix(".png")
                if (Repository.sanitizeName(raw) == null) {
                    respondText(socket, 404, "Not Found")
                } else {
                    val userFile = repo.stickerFile("$raw.png")
                    if (userFile != null && userFile.exists()) respondFile(socket, userFile, headOnly)
                    else {
                        val png = BuiltinStickers.renderPng(raw, 256)
                        if (png != null) respondBytes(socket, 200, "image/png", png, headOnly, "Cache-Control: max-age=3600\r\n")
                        else respondText(socket, 404, "Not Found")
                    }
                }
            }
            path.startsWith("/att/") -> {
                val id = path.removePrefix("/att/")
                val pair = repo.findAttachment(id)
                if (pair == null) respondText(socket, 404, "附件不存在")
                else {
                    val (att, file) = pair
                    val encoded = URLEncoder.encode(att.name, "UTF-8").replace("+", "%20")
                    respondFile(socket, file, headOnly, att.mime.ifBlank { "application/octet-stream" },
                        "Content-Disposition: attachment; filename*=UTF-8''$encoded\r\n")
                }
            }
            path.startsWith("/assets/web/") -> {
                val rel = path.removePrefix("/assets/web/")
                if (rel.isEmpty() || rel.contains("..") || rel.startsWith("/")) {
                    respondText(socket, 404, "Not Found")
                } else {
                    try {
                        val bytes = context.assets.open("web/$rel").use { it.readBytes() }
                        respondBytes(socket, 200, mimeOf(rel), bytes, headOnly, "Cache-Control: max-age=3600\r\n")
                    } catch (e: Exception) {
                        respondText(socket, 404, "Not Found")
                    }
                }
            }
            path == "/backup" -> {
                val bytes = repo.backupBytes()
                respondBytes(socket, 200, "application/zip", bytes, headOnly,
                    "Content-Disposition: attachment; filename=\"PinkNote-Pro-backup.pinknote\"\r\n")
            }
            path == "/favicon.ico" -> {
                respondBytes(socket, 200, "image/x-icon", ByteArray(0), headOnly)
            }
            else -> respondText(socket, 404, "页面不存在")
        }
    }

    // ------------------------------------------------------------ HTML

    private fun head(title: String, p: Palette, extraCss: String, withMath: Boolean): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
        sb.append("<title>").append(PreviewHtml.esc(title)).append("</title>")
        if (withMath) sb.append("<link rel=\"stylesheet\" href=\"/assets/web/katex.min.css\">")
        sb.append("<style>").append(PreviewHtml.cssVariables(p, 100))
            .append("html,body{background:var(--background)}</style>")
        sb.append("<link rel=\"stylesheet\" href=\"/assets/web/weilian.css\">")
        if (extraCss.isNotEmpty()) sb.append("<style>").append(extraCss).append("</style>")
        sb.append("</head><body class=\"md-body lan-page\">")
        return sb.toString()
    }

    private fun renderIndex(book: NoteBook, p: Palette): String {
        val sb = StringBuilder()
        sb.append(head("PinkNote Pro · 局域网分享", p, "", withMath = false))
        sb.append("<div class=\"lan-head\"><h1>PinkNote Pro</h1><p class=\"sub\">共 ${book.activeCount()} 条笔记 · ${book.folderCount()} 个文件夹 · 端口 $port</p></div>")
        sb.append("<div class=\"lan-body\">")
        sb.append("<input class=\"lan-search\" id=\"q\" placeholder=\"搜索笔记…\" autocomplete=\"off\">")
        sb.append("<div class=\"lan-count\" id=\"count\">共 ${book.activeCount()} 条笔记</div>")
        sb.append("<div id=\"list\" class=\"lan-list\">")
        val notes = book.sorted(book.active(), 0)
        if (notes.isEmpty()) {
            sb.append("<div class=\"lan-empty\">还没有笔记呢～</div>")
        } else {
            for (n in notes) {
                val preview = MarkdownActions.previewOf(n.body, 70)
                val dataText = PreviewHtml.esc(n.displayTitle() + " " + preview + " " + book.folderName(n.folderId))
                sb.append("<a class=\"lan-note\" data-text=\"").append(dataText).append("\" href=\"/note/")
                    .append(URLEncoder.encode(n.id, "UTF-8")).append("\">")
                sb.append("<div class=\"t\">").append(PreviewHtml.esc(n.displayTitle()))
                if (n.pinned) sb.append("<span class=\"tag\">置顶</span>")
                sb.append("</div>")
                sb.append("<div class=\"p\">").append(PreviewHtml.esc(preview.ifBlank { "（没有正文）" })).append("</div>")
                sb.append("<div class=\"m\"><span>").append(PreviewHtml.esc(book.folderName(n.folderId))).append("</span><span>·</span><span>")
                    .append(PreviewHtml.esc(Formats.relative(n.updatedAt))).append("</span>")
                if (n.attachments.isNotEmpty()) sb.append("<span>· 附件 ${n.attachments.size}</span>")
                sb.append("</div></a>")
            }
        }
        sb.append("</div>")
        sb.append("<div class=\"lan-actions\"><a class=\"lan-btn\" href=\"/backup\">下载完整备份</a></div>")
        sb.append("<div class=\"lan-foot\">PinkNote Pro · by ManYi（LuLu） · womanyi2023@outlook.com</div>")
        sb.append("</div>")
        sb.append("<script>")
        sb.append("(function(){var q=document.getElementById('q');var count=document.getElementById('count');var items=Array.prototype.slice.call(document.querySelectorAll('.lan-note'));")
        sb.append("var empty=document.createElement('div');empty.className='lan-empty';empty.textContent='没有找到匹配的笔记';empty.style.display='none';document.getElementById('list').appendChild(empty);")
        sb.append("q.addEventListener('input',function(){var v=q.value.trim().toLowerCase();var shown=0;items.forEach(function(el){var t=(el.getAttribute('data-text')||'').toLowerCase();var ok=!v||t.indexOf(v)>=0;el.style.display=ok?'':'none';if(ok)shown++;});count.textContent='共 '+shown+' 条笔记';empty.style.display=shown===0?'block':'none';});")
        sb.append("})();")
        sb.append("</script></body></html>")
        return sb.toString()
    }

    private fun renderApi(book: NoteBook): String {
        val arr = book.sorted(book.active(), 0).map { n ->
            Json.obj(
                "id" to n.id,
                "title" to n.displayTitle(),
                "preview" to MarkdownActions.previewOf(n.body, 70),
                "folder" to book.folderName(n.folderId),
                "updatedAt" to n.updatedAt,
                "pinned" to n.pinned,
                "attachments" to n.attachments.size,
                "format" to n.format,
            )
        }
        return Json.stringify(Json.obj("count" to arr.size, "notes" to arr))
    }

    private fun renderNote(note: Note, book: NoteBook, p: Palette): String {
        val sb = StringBuilder()
        sb.append(head(note.displayTitle(), p, "", withMath = true))
        sb.append("<div class=\"lan-head\"><h1>PinkNote Pro</h1><p class=\"sub\">笔记详情 · 同一 Wi-Fi 内只读分享</p></div>")
        sb.append("<a class=\"lan-back\" href=\"/\">← 返回列表</a>")
        sb.append("<div class=\"lan-note-head\"><h1>").append(PreviewHtml.esc(note.displayTitle())).append("</h1>")
        sb.append("<p class=\"sub\">").append(PreviewHtml.esc(book.folderName(note.folderId))).append(" · ")
            .append(PreviewHtml.esc(Formats.dateTime(note.updatedAt))).append("</p></div>")
        sb.append("<div class=\"lan-body\"><article id=\"content\" class=\"md-preview lan-article\"></article>")
        if (note.attachments.isNotEmpty()) {
            sb.append("<div class=\"attachments\"><div class=\"attachments-title\">附件（${note.attachments.size}）</div>")
            for (a in note.attachments) {
                val kind = com.manyi.pinknotepro.data.AttachmentStore.kindOf(a.mime, a.name)
                val label = when (kind) {
                    "pdf" -> "PDF"; "doc" -> "DOC"; "sheet" -> "XLS"; "slide" -> "PPT"
                    "image" -> "IMG"; "audio" -> "AUD"; "video" -> "VID"; "archive" -> "ZIP"
                    "code" -> "CODE"; "text" -> "TXT"; else -> "FILE"
                }
                sb.append("<a class=\"att-card\" href=\"/att/").append(URLEncoder.encode(a.id, "UTF-8")).append("\">")
                sb.append("<div class=\"att-icon ").append(kind).append("\">").append(label).append("</div>")
                sb.append("<div class=\"att-texts\"><div class=\"att-name\">").append(PreviewHtml.esc(a.name)).append("</div>")
                sb.append("<div class=\"att-meta\">").append(PreviewHtml.esc(com.manyi.pinknotepro.data.AttachmentStore.formatSize(a.size))).append(" · 点击下载</div></div></a>")
            }
            sb.append("</div>")
        }
        sb.append("</div>")
        sb.append("<div class=\"lan-actions\"><a class=\"lan-btn ghost\" href=\"/\">← 返回列表</a><a class=\"lan-btn\" href=\"/backup\">下载完整备份</a></div>")
        sb.append("<div class=\"lan-foot\">PinkNote Pro · by ManYi（LuLu） · womanyi2023@outlook.com</div>")
        sb.append("<script>window.PINKNOTE_MODE='web';window.PINKNOTE_SOURCE=")
            .append(Json.stringify(MarkdownExporter.markdownOf(note))).append(";</script>")
        sb.append("<script src=\"/assets/web/markdown-it.min.js\"></script>")
        sb.append("<script src=\"/assets/web/katex.min.js\"></script>")
        sb.append("<script src=\"/assets/web/highlight.min.js\"></script>")
        sb.append("<script src=\"/assets/web/preview.js\"></script>")
        sb.append("</body></html>")
        return sb.toString()
    }

    // ------------------------------------------------------------ responses

    private fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "css" -> "text/css; charset=utf-8"
            "js", "mjs" -> "application/javascript; charset=utf-8"
            "html", "htm" -> "text/html; charset=utf-8"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "woff2" -> "font/woff2"
            "woff" -> "font/woff"
            "ttf" -> "font/ttf"
            "json" -> "application/json; charset=utf-8"
            else -> "application/octet-stream"
        }
    }

    private fun respondText(socket: Socket, code: Int, text: String, mime: String = "text/plain; charset=utf-8", headOnly: Boolean = false) {
        respondBytes(socket, code, mime, text.toByteArray(Charsets.UTF_8), headOnly)
    }

    private fun respondBytes(socket: Socket, code: Int, mime: String, body: ByteArray, headOnly: Boolean, extra: String = "") {
        val out = socket.getOutputStream()
        val header = "HTTP/1.1 $code ${reason(code)}\r\nContent-Type: $mime\r\nContent-Length: ${body.size}\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n$extra\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        if (!headOnly) out.write(body)
        out.flush()
    }

    private fun respondFile(socket: Socket, file: File?, headOnly: Boolean, mimeOverride: String? = null, extra: String = "") {
        if (file == null || !file.exists() || !file.isFile) {
            respondText(socket, 404, "Not Found", headOnly = headOnly)
            return
        }
        val mime = mimeOverride ?: mimeOf(file.name)
        try {
            val len = file.length()
            val header = "HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Length: $len\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n$extra\r\n"
            val out = socket.getOutputStream()
            out.write(header.toByteArray(Charsets.UTF_8))
            if (!headOnly) {
                file.inputStream().use { ins ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = ins.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                    }
                }
            }
            out.flush()
        } catch (e: Exception) {
            runCatching { respondText(socket, 500, "读取失败") }
        }
    }

    private fun reason(code: Int): String = when (code) {
        200 -> "OK"; 204 -> "No Content"; 400 -> "Bad Request"; 404 -> "Not Found"; 405 -> "Method Not Allowed"
        414 -> "URI Too Long"; 500 -> "Internal Server Error"; else -> "OK"
    }
}

/** 进程级局域网分享管理（离开页面后继续运行，直到手动停止或应用退出）。 */
object LanShareManager {
    @Volatile
    private var server: LanShareServer? = null

    fun isRunning(): Boolean = server?.isRunning() == true

    fun port(): Int = server?.port ?: 8765

    fun start(context: Context, port: Int, listener: LanShareServer.Listener) {
        stop()
        val s = LanShareServer(context.applicationContext, port)
        server = s
        s.start(listener)
    }

    fun stop() {
        server?.stop()
        server = null
    }

    fun localIpv4(): String? {
        return try {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
            for (nic in ifaces) {
                if (!nic.isUp || nic.isLoopback) continue
                val addrs = nic.inetAddresses.toList()
                for (a in addrs) {
                    if (a is Inet4Address && a.isSiteLocalAddress) return a.hostAddress
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }
}
