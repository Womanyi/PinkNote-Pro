package com.manyi.pinknotepro

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.manyi.pinknotepro.preview.MarkdownPreviewView
import com.manyi.pinknotepro.preview.PreviewHtml
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.design.WeilianDialogs
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.outlineButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.labelUi

/** 用户协议与免责声明。首次启动必须同意；从设置进入时只读展示。 */
class AgreementActivity : PinkBaseActivity() {

    companion object {
        const val EXTRA_READONLY = "readonly"
    }

    private lateinit var preview: MarkdownPreviewView
    private var readonly = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readonly = intent.getBooleanExtra(EXTRA_READONLY, false) || repo().settings().agreementAccepted
        buildUi()
        loadDoc()
    }

    private fun readAsset(path: String): String =
        runCatching { assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrElse { "（文档读取失败：$path）" }

    private fun loadDoc() {
        val md = readAsset("docs/agreement.md") + "\n\n---\n\n" + readAsset("docs/disclaimer.md")
        val html = PreviewHtml.documentFromAsset(palette(), settings().fontScale, "用户协议与免责声明", md)
        preview.loadDocument(html)
    }

    private fun buildUi() {
        val p = palette()
        val root = FrameLayout(this).apply { setBackgroundColor(p.background) }
        setContentView(root)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(8), dp(4))
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface_variant, background = false)
        back.setOnClickListener { if (readonly) finish() else onBackPressed() }
        topBar.addView(back)
        topBar.addView(labelUi(if (readonly) "用户协议与免责声明" else "欢迎使用 PinkNote Pro", 18f, p.onSurface, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(topBar)
        column.addView(labelUi("请先阅读并同意以下条款 · 最后更新 2026 年 12 月", 12f, p.onSurfaceVariant).apply {
            setPadding(dp(18), 0, dp(18), dp(6))
        })
        preview = MarkdownPreviewView(this).apply { setBackgroundColor(p.background) }
        column.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(16))
        }
        if (readonly) {
            val close = outlineButton("返回")
            close.setOnClickListener { finish() }
            bar.addView(close, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            val disagree = outlineButton("不同意")
            disagree.setOnClickListener { confirmExit() }
            // 统一按键大小：两个按钮等宽等高
            bar.addView(disagree, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) })
            val agree = primaryButton("同意并继续")
            agree.setOnClickListener {
                repo().updateSettings { it.copy(agreementAccepted = true) }
                val i = Intent(this, MainActivity::class.java)
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(i)
                finish()
            }
            bar.addView(agree, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        column.addView(bar)
    }

    private fun confirmExit() {
        WeilianDialogs.confirm(
            this,
            "还没有同意哦",
            "不同意就没办法使用 PinkNote Pro 啦。PinkNote Pro 不收集任何数据，所有笔记、图片与附件只保存在你的设备上。",
            "退出",
            "我再看看",
            danger = true,
        ) {
            finishAffinity()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (readonly) finish() else confirmExit()
    }
}
