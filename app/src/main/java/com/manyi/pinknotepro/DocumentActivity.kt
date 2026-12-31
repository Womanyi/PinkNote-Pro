package com.manyi.pinknotepro

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.manyi.pinknotepro.preview.MarkdownPreviewView
import com.manyi.pinknotepro.preview.PreviewHtml
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.labelUi

/** 通用文档阅读页（更新日志 / 开源许可等，来自 assets/docs）。 */
class DocumentActivity : PinkBaseActivity() {

    companion object {
        private const val EXTRA_ASSET = "asset"
        private const val EXTRA_TITLE = "title"

        fun intent(context: Context, asset: String, title: String): Intent =
            Intent(context, DocumentActivity::class.java).putExtra(EXTRA_ASSET, asset).putExtra(EXTRA_TITLE, title)
    }

    private lateinit var preview: MarkdownPreviewView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = palette()
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "文档"
        val assetPath = intent.getStringExtra(EXTRA_ASSET) ?: "docs/changelog.md"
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
        back.setOnClickListener { finish() }
        topBar.addView(back)
        topBar.addView(labelUi(title, 18f, p.onSurface, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(topBar)
        preview = MarkdownPreviewView(this).apply { setBackgroundColor(p.background) }
        column.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val md = runCatching { assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() } }
            .getOrElse { "（文档读取失败：$assetPath）" }
        val html = PreviewHtml.documentFromAsset(p, settings().fontScale, title, md)
        preview.loadDocument(html)
    }
}
