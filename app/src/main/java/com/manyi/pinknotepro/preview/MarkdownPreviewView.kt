package com.manyi.pinknotepro.preview

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.util.AttributeSet
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.manyi.pinknotepro.data.Json

/**
 * 离线 Markdown 预览 WebView：
 * - 只加载 loadDataWithBaseURL("https://pinknote.local/", ...)，所有资源走 PreviewAssets 本地拦截
 * - JS Bridge（PinkNote）：onReady / openLink / copyCode / openAttachment
 * - 不加载远程图片（blockNetworkImage + JS 侧占位）；外链与附件交给宿主 Activity 处理
 */
@SuppressLint("SetJavaScriptEnabled")
class MarkdownPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : WebView(context, attrs) {

    var onReady: (() -> Unit)? = null
    var onOpenAttachment: ((String) -> Unit)? = null
    var onExternalLink: ((String) -> Unit)? = null
    /** 查看模式下表格被编辑（单元格内容 / 增减行列 / 删表）后回写 Markdown：index 为文档中第几个表格（从 0 开始），空串表示删除 */
    var onUpdateTable: ((Int, String) -> Unit)? = null
    /** 查看模式下选中文字：line 为源码行号（0 起，-1 表示没有有效选区），text 为选中纯文本 */
    var onSelection: ((Int, String) -> Unit)? = null
    /** 所见即所得编辑：DOM 内容变化后回传最新 Markdown（仅笔记编辑页注册） */
    var onContentChange: ((String) -> Unit)? = null
    /** 点按公式块 / 代码块：kind = "code" | "math"，payload = 代码（首行语言）或 LaTeX，uid 为块标识 */
    var onEditAtomic: ((String, String, String) -> Unit)? = null
    /** 编辑提示（如：表格单元格里不能设置标题） */
    var onNotice: ((String) -> Unit)? = null
    private var readyNotified = false

    init {
        if (com.manyi.pinknotepro.BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = false
        settings.databaseEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.setTextZoom(100)
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.mediaPlaybackRequiresUserGesture = true
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.blockNetworkImage = true
        settings.loadsImagesAutomatically = true
        setBackgroundColor(Color.TRANSPARENT)
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                // loadDataWithBaseURL 的主文档是 data: URL，必须放行让 WebView 自己加载；只拦截 pinknote.local 的本地资源
                val scheme = request.url.scheme?.lowercase()
                if (scheme == "data" || scheme == "about" || scheme == "blob" || scheme == "javascript") return null
                return PreviewAssets.intercept(context, request.url.toString())
            }

            @Deprecated("Deprecated in Java")
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                android.util.Log.w("PinkNotePreview", "load error ${request?.url} :: ${error?.description}")
            }

            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                android.util.Log.w("PinkNotePreview", "http error ${errorResponse?.statusCode} ${request?.url}")
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                handleUri(request.url.toString())
                return true
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                handleUri(url)
                return true
            }
        }
        webChromeClient = WebChromeClient()
        addJavascriptInterface(Bridge(), "PinkNote")
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onReady() {
            post {
                readyNotified = true
                onReady?.invoke()
            }
        }

        @JavascriptInterface
        fun openLink(url: String) {
            post { handleUri(url) }
        }

        @JavascriptInterface
        fun copyCode(code: String) {
            post {
                runCatching {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("代码", code))
                    Toast.makeText(context, "已复制代码", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openAttachment(id: String) {
            post { onOpenAttachment?.invoke(id) }
        }

        @JavascriptInterface
        fun updateTable(index: Int, markdown: String) {
            post { onUpdateTable?.invoke(index, markdown) }
        }

        @JavascriptInterface
        fun onSelection(line: Int, text: String) {
            post { onSelection?.invoke(line, text) }
        }

        @JavascriptInterface
        fun onContentChange(markdown: String) {
            post { onContentChange?.invoke(markdown) }
        }

        @JavascriptInterface
        fun onEditAtomic(kind: String, payload: String, uid: String) {
            post { onEditAtomic?.invoke(kind, payload, uid) }
        }

        @JavascriptInterface
        fun onNotice(message: String) {
            post { onNotice?.invoke(message) }
        }
    }

    private fun handleUri(url: String) {
        if (url.isBlank() || url.startsWith("about:") || url.startsWith("https://pinknote.local")) return
        if (url.startsWith("attachment:")) {
            onOpenAttachment?.invoke(url.removePrefix("attachment:"))
            return
        }
        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) {
            val cb = onExternalLink
            if (cb != null) cb(url) else openExternal(url)
        }
    }

    private fun openExternal(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "没有可打开该链接的应用", Toast.LENGTH_SHORT).show()
        }
    }

    /** 加载完整 HTML 文档（PreviewHtml.document 生成）。 */
    fun loadDocument(html: String) {
        readyNotified = false
        loadDataWithBaseURL("https://pinknote.local/preview", html, "text/html", "utf-8", null)
    }

    /** 文档已加载后，仅更新 Markdown 源并重新渲染（不重新加载页面）。 */
    fun render(markdown: String) {
        evaluateJavascript(
            "(function(){ if (window.PinkNoteMD) { window.PinkNoteMD.render(" + Json.stringify(markdown) + "); window.PinkNoteMD.notifyReady(); } })();",
            null,
        )
    }

    /** 在编辑页调用所见即所得工具栏命令（heading / inline / block / link / insertText）。 */
    fun execCommand(action: String, arg: String = "") {
        evaluateJavascript(
            "(function(){ if (window.PinkNoteRich) window.PinkNoteRich.command(" + Json.stringify(action) + ", " + Json.stringify(arg) + "); })();",
            null,
        )
    }

    /** 在当前光标处插入内容：inline=true 为图片 / 贴纸 / 附件引用 / 行内公式，false 为表格 / 代码块 / 块级公式。 */
    fun insertMarkdown(markdown: String, inline: Boolean) {
        evaluateJavascript(
            "(function(){ if (window.PinkNoteRich) window.PinkNoteRich.insertMarkdown(" + Json.stringify(markdown) + ", " + (if (inline) "true" else "false") + "); })();",
            null,
        )
    }

    /** 插入纯文本（表情 / 颜文字），不经 Markdown 解析。 */
    fun insertText(text: String) {
        evaluateJavascript(
            "(function(){ if (window.PinkNoteRich) window.PinkNoteRich.insertText(" + Json.stringify(text) + "); })();",
            null,
        )
    }

    /** 用新的 Markdown 替换某个原子块（公式 / 代码块 / 表格），保持所在位置不变。 */
    fun replaceBlock(uid: String, markdown: String) {
        evaluateJavascript(
            "(function(){ if (window.PinkNoteRich) window.PinkNoteRich.replaceBlock(" + Json.stringify(uid) + ", " + Json.stringify(markdown) + "); })();",
            null,
        )
    }

    fun isPageReady(): Boolean = readyNotified

    fun destroyQuietly() {
        runCatching {
            stopLoading()
            loadUrl("about:blank")
            removeAllViews()
            destroy()
        }
    }
}
