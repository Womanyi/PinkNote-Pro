package com.manyi.pinknotepro.preview

import com.manyi.pinknotepro.data.Attachment
import com.manyi.pinknotepro.data.AttachmentStore
import com.manyi.pinknotepro.data.Json
import com.manyi.pinknotepro.ui.Palette

/**
 * 生成离线预览 / 打印用的 HTML 文档（供 MarkdownPreviewView 加载）。
 * CSS 变量全部来自微涟 M3 Palette；正文 Markdown 交由 assets/web/preview.js 渲染。
 */
object PreviewHtml {

    fun hex(color: Int): String = String.format("#%06X", 0xFFFFFF and color)

    fun esc(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")

    fun cssVariables(palette: Palette, fontScalePercent: Int): String {
        val night = palette.isNight
        val hlKeyword = if (night) "#FF9DBF" else "#C85C82"
        val hlString = if (night) "#7FD8BE" else "#1F9D80"
        val hlNumber = if (night) "#FFC27A" else "#E09231"
        val hlComment = if (night) "#998C93" else "#A29BB8"
        val hlTitle = if (night) "#C9B6F7" else "#7D69F6"
        val hlAttr = if (night) "#8EC5FF" else "#518FCE"
        val hlBuiltin = if (night) "#E5B3C2" else "#B47CC5"
        val hlMeta = if (night) "#D7BDE4" else "#8B72F7"
        val scale = (fontScalePercent.coerceIn(70, 180)) / 100.0
        return buildString {
            append(":root{")
            append("--primary:").append(hex(palette.primary)).append(';')
            append("--on-primary:").append(hex(palette.onPrimary)).append(';')
            append("--primary-container:").append(hex(palette.primaryContainer)).append(';')
            append("--on-primary-container:").append(hex(palette.onPrimaryContainer)).append(';')
            append("--secondary:").append(hex(palette.secondary)).append(';')
            append("--on-secondary:").append(hex(palette.onSecondary)).append(';')
            append("--secondary-container:").append(hex(palette.secondaryContainer)).append(';')
            append("--on-secondary-container:").append(hex(palette.onSecondaryContainer)).append(';')
            append("--tertiary:").append(hex(palette.tertiary)).append(';')
            append("--background:").append(hex(palette.background)).append(';')
            append("--on-surface:").append(hex(palette.onSurface)).append(';')
            append("--surface:").append(hex(palette.surface)).append(';')
            append("--surface-variant:").append(hex(palette.surfaceVariant)).append(';')
            append("--on-surface-variant:").append(hex(palette.onSurfaceVariant)).append(';')
            append("--surface-container:").append(hex(palette.container)).append(';')
            append("--surface-container-high:").append(hex(palette.containerHigh)).append(';')
            append("--outline:").append(hex(palette.outline)).append(';')
            append("--outline-variant:").append(hex(palette.outlineVariant)).append(';')
            append("--success:").append(hex(palette.success)).append(';')
            append("--warning:").append(hex(palette.warning)).append(';')
            append("--error:").append(hex(palette.error)).append(';')
            append("--error-container:").append(hex(palette.errorContainer)).append(';')
            append("--code-bg:").append(hex(palette.codeBg)).append(';')
            append("--header-start:").append(hex(palette.headerStart)).append(';')
            append("--header-end:").append(hex(palette.headerEnd)).append(';')
            append("--scrim:").append(hex(palette.scrim)).append(';')
            append("--icon-muted:").append(hex(palette.iconMuted)).append(';')
            append("--font-scale:").append(String.format(java.util.Locale.US, "%.3f", scale)).append(';')
            append("--hl-keyword:").append(hlKeyword).append(';')
            append("--hl-string:").append(hlString).append(';')
            append("--hl-number:").append(hlNumber).append(';')
            append("--hl-comment:").append(hlComment).append(';')
            append("--hl-title:").append(hlTitle).append(';')
            append("--hl-attr:").append(hlAttr).append(';')
            append("--hl-built_in:").append(hlBuiltin).append(';')
            append("--hl-meta:").append(hlMeta).append(';')
            append("}")
        }
    }

    /** 附件卡片 HTML（App 预览与打印共用；Web 端用 LanShareServer 自己生成链接版）。 */
    fun attachmentsHtml(attachments: List<Attachment>): String {
        if (attachments.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("<div class=\"attachments\" id=\"attachments\">")
        sb.append("<div class=\"attachments-title\">附件（").append(attachments.size).append("）</div>")
        for (a in attachments) {
            val kind = AttachmentStore.kindOf(a.mime, a.name)
            val label = when (kind) {
                "pdf" -> "PDF"; "doc" -> "DOC"; "sheet" -> "XLS"; "slide" -> "PPT"
                "image" -> "IMG"; "audio" -> "AUD"; "video" -> "VID"; "archive" -> "ZIP"
                "code" -> "CODE"; "text" -> "TXT"; else -> "FILE"
            }
            sb.append("<div class=\"att-card\" data-id=\"").append(esc(a.id)).append("\">")
            sb.append("<div class=\"att-icon ").append(kind).append("\">").append(label).append("</div>")
            sb.append("<div class=\"att-texts\"><div class=\"att-name\">").append(esc(a.name)).append("</div>")
            sb.append("<div class=\"att-meta\">").append(esc(AttachmentStore.formatSize(a.size))).append("</div></div></div>")
        }
        sb.append("</div>")
        return sb.toString()
    }

    data class HeaderMeta(val text: String, val badge: Boolean = false)

    fun headerJson(title: String, meta: List<HeaderMeta>): String {
        val arr = meta.map { Json.obj("text" to it.text, "badge" to it.badge) }
        return Json.stringify(Json.obj("title" to title, "meta" to arr))
    }

    /**
     * 生成完整文档 HTML。
     * @param mode "app"（应用内预览 / 打印）或 "print"（只影响可选行为；打印样式由 @media print 控制）
     */
    fun document(
        palette: Palette,
        fontScalePercent: Int,
        title: String,
        markdown: String,
        attachments: List<Attachment> = emptyList(),
        meta: List<HeaderMeta> = emptyList(),
        mode: String = "app",
        editable: Boolean = false,
    ): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\">")
        sb.append("<title>").append(esc(title)).append("</title>")
        sb.append("<link rel=\"stylesheet\" href=\"/assets/web/katex.min.css\">")
        sb.append("<style>").append(cssVariables(palette, fontScalePercent)).append("</style>")
        sb.append("<link rel=\"stylesheet\" href=\"/assets/web/weilian.css\">")
        sb.append("<style>html,body{background:transparent}</style>")
        sb.append("</head><body class=\"md-body\">")
        sb.append("<article class=\"md-preview\" id=\"content\"></article>")
        sb.append(attachmentsHtml(attachments))
        sb.append("<script>")
        sb.append("window.PINKNOTE_MODE=").append(Json.stringify(mode)).append(';')
        sb.append("window.PINKNOTE_EDITABLE=").append(if (editable) "true" else "false").append(';')
        sb.append("window.PINKNOTE_HEADER=").append(headerJson(title, meta)).append(';')
        sb.append("window.PINKNOTE_SOURCE=").append(Json.stringify(markdown)).append(';')
        sb.append("</script>")
        sb.append("<script src=\"/assets/web/markdown-it.min.js\"></script>")
        sb.append("<script src=\"/assets/web/katex.min.js\"></script>")
        sb.append("<script src=\"/assets/web/highlight.min.js\"></script>")
        sb.append("<script src=\"/assets/web/preview.js\"></script>")
        if (editable) sb.append("<script src=\"/assets/web/editor.js\"></script>")
        sb.append("</body></html>")
        return sb.toString()
    }

    /** 文档阅读用（协议 / 更新日志 / 开源许可）：标题来自文档本身，不显示额外 meta。 */
    fun documentFromAsset(
        palette: Palette,
        fontScalePercent: Int,
        title: String,
        markdown: String,
    ): String = document(palette, fontScalePercent, title, markdown, emptyList(), emptyList(), "app")
}
