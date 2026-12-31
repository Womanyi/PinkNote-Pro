package com.manyi.pinknotepro.export

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.Toast
import com.manyi.pinknotepro.preview.MarkdownPreviewView
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

/**
 * PDF 导出（纯公开 API，不依赖系统打印面板、不引入第三方 PDF 库）：
 * 1. 隐藏 WebView 加载离线打印样式 HTML（浅色微涟 M3 排版：标题层级 / 表格 / KaTeX 公式 / 代码高亮 / 附件清单）
 * 2. 读取渲染后的内容总高度，把 WebView 以整页高度完成布局（软件层绘制）
 * 3. 用 android.graphics.pdf.PdfDocument 按 A4（595×842 pt）逐页裁剪绘制，写出本地 PDF 文件
 * 4. 调用方再通过系统文件选择器（ACTION_CREATE_DOCUMENT）把文件保存到用户选定位置
 *
 * 备选 print() 保留系统打印面板路径。
 */
object PdfExporter {

    private const val TAG = "pinknote_pdf_exporter"
    private const val A4_W = 595
    private const val A4_H = 842
    private const val MAX_PAGES = 60

    private fun attachPreview(activity: Activity, container: FrameLayout, html: String, onReady: (MarkdownPreviewView) -> Unit): MarkdownPreviewView {
        container.findViewWithTag<View>(TAG)?.let { v ->
            (v as? MarkdownPreviewView)?.destroyQuietly()
            (v.parent as? ViewGroup)?.removeView(v)
        }
        val preview = MarkdownPreviewView(activity)
        preview.tag = TAG
        preview.alpha = 0f
        preview.isClickable = false
        preview.isFocusable = false
        preview.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1, Gravity.BOTTOM)
        container.addView(preview, lp)
        preview.onReady = {
            preview.postDelayed({ onReady(preview) }, 600)
        }
        preview.loadDocument(html)
        return preview
    }

    /**
     * 直接生成 PDF 到 outFile（可以是缓存临时文件）。
     * onDone 在主线程回调：ok / 错误信息。
     */
    fun exportToFile(activity: Activity, container: FrameLayout, html: String, title: String, outFile: File, onDone: (Boolean, String?) -> Unit) {
        attachPreview(activity, container, html) { preview ->
            try {
                preview.evaluateJavascript("(function(){try{return String(Math.max(document.documentElement.scrollHeight, document.body.scrollHeight));}catch(e){return '0';}})()") { raw ->
                    val cssHeight = raw?.trim()?.trim('"')?.toFloatOrNull() ?: 0f
                    if (cssHeight <= 0f) {
                        onDone(false, "无法测量页面高度")
                        return@evaluateJavascript
                    }
                    try {
                        renderPages(activity, preview, cssHeight, outFile, onDone)
                    } catch (e: Exception) {
                        onDone(false, e.message ?: "生成 PDF 失败")
                    }
                }
            } catch (e: Exception) {
                onDone(false, e.message ?: "PDF 导出异常")
            }
        }
    }

    private fun renderPages(activity: Activity, preview: MarkdownPreviewView, cssHeight: Float, outFile: File, onDone: (Boolean, String?) -> Unit) {
        val dm = activity.resources.displayMetrics
        val density = dm.density.takeIf { it > 0f } ?: 1f
        val widthPx = (containerWidth(preview) ?: preview.width).coerceAtLeast(320)
        val contentHeightPx = ceil(cssHeight * density).toInt().coerceAtLeast(1)

        // 让 WebView 以“整页高度”完成布局，然后用软件层把完整内容画进 PDF
        preview.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        preview.layoutParams = FrameLayout.LayoutParams(widthPx, contentHeightPx)
        preview.measure(MeasureSpec.makeMeasureSpec(widthPx, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(contentHeightPx, MeasureSpec.EXACTLY))
        preview.layout(0, 0, widthPx, contentHeightPx)

        val scale = A4_W.toFloat() / widthPx.toFloat()
        val pageContentHeightPx = (A4_H / scale)
        val pages = ceil(contentHeightPx / pageContentHeightPx).toInt().coerceIn(1, MAX_PAGES)

        outFile.parentFile?.mkdirs()
        val document = PdfDocument()
        try {
            val paint = android.graphics.Paint()
            for (i in 0 until pages) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, i + 1).create())
                val canvas: Canvas = page.canvas
                canvas.save()
                canvas.clipRect(0f, 0f, A4_W.toFloat(), A4_H.toFloat())
                canvas.scale(scale, scale)
                canvas.translate(0f, -i * pageContentHeightPx)
                preview.draw(canvas)
                canvas.restore()
                document.finishPage(page)
            }
            FileOutputStream(outFile).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        // 恢复到隐藏的 1px 载体状态
        runCatching {
            preview.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1, Gravity.BOTTOM)
            preview.requestLayout()
        }
        if (outFile.exists() && outFile.length() > 0) onDone(true, null) else onDone(false, "生成的 PDF 为空")
    }

    private fun containerWidth(preview: MarkdownPreviewView): Int? {
        val parent = preview.parent as? View
        val w = parent?.width ?: 0
        return if (w > 0) w else null
    }

    /** 备选：系统打印面板（PrintManager → 保存为 PDF / 打印机）。 */
    fun print(activity: Activity, container: FrameLayout, html: String, title: String): Boolean {
        val pm = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (pm == null) {
            Toast.makeText(activity, "此设备不支持系统打印服务", Toast.LENGTH_LONG).show()
            return false
        }
        attachPreview(activity, container, html) { preview ->
            runCatching {
                val jobName = (title.ifBlank { "PinkNote Pro" }).take(60)
                val adapter = preview.createPrintDocumentAdapter(jobName)
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .build()
                pm.print(jobName, adapter, attrs)
            }.onFailure {
                Toast.makeText(activity, "无法启动打印：${it.message ?: "未知错误"}", Toast.LENGTH_LONG).show()
            }
        }
        return true
    }
}
