package com.manyi.pinknotepro

import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.design.WeilianMotion
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.gradientBg
import com.manyi.pinknotepro.ui.design.outlineButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.iconUi
import com.manyi.pinknotepro.ui.labelUi

/** 首次引导：4 页微涟卡片。最后一页完成后写入 tutorialDone。 */
class TutorialActivity : PinkBaseActivity() {

    private data class Page(val iconRes: Int, val title: String, val lines: List<String>)

    private val pages = listOf(
        Page(
            R.drawable.ic_note, "欢迎来到 PinkNote Pro",
            listOf(
                "一套微涟 M3 设计的、离线优先的私人小本子。",
                "所有内容只存在你的设备上：不注册、不登录、不联网上传。",
            ),
        ),
        Page(
            R.drawable.ic_edit, "写下来就好",
            listOf(
                "点右下角的 ＋ 新建笔记，停手一秒自动保存。",
                "正文用 Markdown 写：标题、副标题、表格、公式、代码块都有快捷工具；编辑与预览一键切换。",
            ),
        ),
        Page(
            R.drawable.ic_sticker, "加点心情进去",
            listOf(
                "表情、颜文字与原创微涟风贴纸，任你挑选。",
                "也可以把图片、PDF、文档等任何文件作为附件加进笔记。",
            ),
        ),
        Page(
            R.drawable.ic_export, "整理与带走",
            listOf(
                "文件夹分类、置顶、多选整理；删除的笔记先进回收站，30 天内可恢复。",
                "支持导出 .md 与 PDF、完整备份（含附件），以及同一 Wi-Fi 下用浏览器看笔记。",
            ),
        ),
    )

    private var index = 0
    private lateinit var cardHost: FrameLayout
    private lateinit var dotsRow: LinearLayout
    private lateinit var nextBtn: TextView
    private lateinit var skipBtn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        renderPage()
    }

    private fun buildUi() {
        val p = palette()
        val root = FrameLayout(this).apply { setBackgroundColor(p.background) }
        setContentView(root)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(18))
        }
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(labelUi("PinkNote Pro", 13f, p.onSurfaceVariant, true).apply { letterSpacing = 0.04f }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        skipBtn = labelUi("跳过", 13f, p.onSurfaceVariant, true).apply {
            setPadding(dp(8), dp(6), dp(4), dp(6))
            setOnClickListener { finishTutorial() }
        }
        top.addView(skipBtn)
        column.addView(top)

        cardHost = FrameLayout(this)
        column.addView(cardHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        dotsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
        }
        column.addView(dotsRow)

        nextBtn = primaryButton("下一步")
        nextBtn.setOnClickListener {
            if (index < pages.size - 1) {
                index++
                renderPage()
            } else {
                finishTutorial()
            }
        }
        column.addView(nextBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
        val back = outlineButton("上一步")
        back.setOnClickListener { if (index > 0) { index--; renderPage() } }
        column.addView(back, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun renderPage() {
        val p = palette()
        val page = pages[index]
        cardHost.removeAllViews()
        val (hs, he) = p.headerFor(settings())
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(26), dp(24), dp(26))
            background = gradientBg(28f, hs, he)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
                topMargin = dp(10); bottomMargin = dp(6)
            }
        }
        val iconWrap = FrameLayout(this).apply {
            background = roundedWhite(28f)
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72))
        }
        iconWrap.addView(iconUi(page.iconRes, 34, p.headerStart), FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
        card.addView(iconWrap)
        card.addView(labelUi(page.title, 24f, android.graphics.Color.WHITE, true).apply {
            setPadding(0, dp(22), 0, 0)
        })
        card.addView(labelUi("${index + 1} / ${pages.size}", 12f, 0xCCFFFFFF.toInt(), true).apply {
            setPadding(0, dp(6), 0, dp(6))
        })
        for (line in page.lines) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
            val dot = TextView(this).apply {
                text = "•"
                textSize = 14f
                setTextColor(android.graphics.Color.WHITE)
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(16), LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(labelUi(line, 14f, 0xF2FFFFFF.toInt()).apply {
                setLineSpacing(dp(4).toFloat(), 1f)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(row)
        }
        cardHost.addView(card)
        WeilianMotion.enterUp(card, 0)
        dotsRow.removeAllViews()
        for (i in pages.indices) {
            val dot = TextView(this).apply {
                text = ""
                background = roundedBg(if (i == index) p.primary else p.outlineVariant, 4f)
            }
            dotsRow.addView(dot, LinearLayout.LayoutParams(if (i == index) dp(20) else dp(8), dp(8)).apply { marginStart = dp(4); marginEnd = dp(4) })
        }
        nextBtn.text = if (index == pages.size - 1) "开始写吧" else "下一步"
    }

    private fun roundedWhite(radius: Float): android.graphics.drawable.GradientDrawable =
        roundedBg(0xE6FFFFFF.toInt(), radius)

    private fun finishTutorial() {
        repo().updateSettings { it.copy(tutorialDone = true) }
        finish()
    }
}
