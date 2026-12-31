package com.manyi.pinknotepro.ui.sheets

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import com.manyi.pinknotepro.R
import com.manyi.pinknotepro.data.Json
import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.chipUi
import com.manyi.pinknotepro.ui.design.WeilianMotion
import com.manyi.pinknotepro.ui.design.color
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.outlineButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.design.roundedTopBg
import com.manyi.pinknotepro.ui.design.textView
import com.manyi.pinknotepro.ui.iconUi
import com.manyi.pinknotepro.ui.labelUi

/** 微涟 M3 底部弹层容器（标题 + 关闭按钮 + 自定义内容）。 */
object Panels {
    fun show(
        activity: AppCompatActivity,
        title: String,
        subtitle: String = "",
        build: (panel: LinearLayout, dialog: Dialog) -> Unit,
    ): Dialog {
        val p = Palette.of(activity)
        val dialog = Dialog(activity, R.style.Theme_PinkNotePro_Transparent)
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = activity.roundedTopBg(p.surface, 24f)
            setPadding(activity.dp(18), activity.dp(8), activity.dp(18), activity.dp(14))
        }
        panel.addView(View(activity).apply {
            background = activity.roundedBg(p.outlineVariant, 3f)
            layoutParams = LinearLayout.LayoutParams(activity.dp(38), activity.dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = activity.dp(12)
            }
        })
        val head = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val titles = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(activity.textView(title, 18f, R.color.weilian_on_surface, true))
            if (subtitle.isNotBlank()) {
                addView(activity.textView(subtitle, 12f, R.color.weilian_on_surface_variant).apply {
                    setPadding(0, activity.dp(3), 0, 0)
                })
            }
        }
        head.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val close = activity.iconButton(R.drawable.ic_close, R.color.weilian_on_surface_variant, background = false)
        close.setOnClickListener { dialog.dismiss() }
        head.addView(close)
        panel.addView(head)
        // 可滚动内容区：内容超高时自动滚动，保证弹层永远不超出画面
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(activity).apply {
            isFillViewport = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = activity.dp(6)
        })
        build(body, dialog)
        dialog.setContentView(panel)
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.BOTTOM)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(0.36f)
        }
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        // 入场动画：自下而上轻滑 + 淡入
        panel.translationY = activity.dp(48).toFloat()
        panel.alpha = 0f
        panel.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(260)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f))
            .start()
        return dialog
    }

    fun hScroll(activity: AppCompatActivity, content: LinearLayout): HorizontalScrollView =
        HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(content)
        }

    /** 小号圆角文字按钮（工具条 / 步进器）。 */
    fun smallButton(activity: AppCompatActivity, label: String, palette: Palette, primary: Boolean = false, onClick: () -> Unit): TextView =
        activity.labelUi(label, 12.5f, if (primary) palette.onPrimary else palette.onSurface, true).apply {
            gravity = Gravity.CENTER
            // 不抢焦点：在编辑页选中文字后点工具按钮，EditText 的选区与焦点保持不变
            isFocusable = false
            isFocusableInTouchMode = false
            // 统一按键尺寸：高 40dp、最小宽 44dp、圆角 12dp、1dp 边框
            minHeight = activity.dp(40)
            minimumHeight = activity.dp(40)
            minWidth = activity.dp(44)
            minimumWidth = activity.dp(44)
            maxLines = 1
            includeFontPadding = false
            setPadding(activity.dp(12), 0, activity.dp(12), 0)
            background = if (primary) activity.roundedBg(palette.primary, 12f, palette.primary, 1)
            else activity.roundedBg(palette.surface, 12f, palette.outline, 1)
            WeilianMotion.pressBounce(this)
            setOnClickListener { onClick() }
        }

    fun field(activity: AppCompatActivity, hint: String, palette: Palette, mono: Boolean = false): AppCompatEditText =
        AppCompatEditText(activity).apply {
            this.hint = hint
            textSize = 14f
            setTextColor(palette.onSurface)
            setHintTextColor(palette.onSurfaceVariant)
            background = activity.roundedBg(palette.surfaceVariant, 14f, palette.outline, 1)
            setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10))
            includeFontPadding = false
            if (mono) typeface = Typeface.MONOSPACE
        }

    fun buttonsRow(activity: AppCompatActivity, onCancel: () -> Unit, primaryLabel: String, onPrimary: () -> Unit): LinearLayout {
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, activity.dp(12), 0, 0) }
        val cancel = activity.outlineButton("取消")
        cancel.setOnClickListener { onCancel() }
        row.addView(cancel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dp(8) })
        val ok = activity.primaryButton(primaryLabel)
        ok.setOnClickListener { onPrimary() }
        row.addView(ok, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }
}

/** 公式编辑器：行内 $…$ / 块级 $$…$$，符号 chips + 模板 + KaTeX 实时小预览。 */
object FormulaEditSheet {

    private val SYMBOLS = listOf(
        "\\frac{a}{b}" to "分式", "\\sqrt{x}" to "根号", "x^{2}" to "上标", "x_{i}" to "下标",
        "\\sum_{i=1}^{n}" to "求和", "\\int_{a}^{b}" to "积分", "\\lim_{x \\to 0}" to "极限",
        "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}" to "矩阵", "\\alpha" to "α", "\\beta" to "β",
        "\\theta" to "θ", "\\pi" to "π", "\\infty" to "∞", "\\le" to "≤", "\\ge" to "≥", "\\cdot" to "·",
    )

    private val TEMPLATES = listOf(
        "求根公式" to "x=\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}",
        "欧拉公式" to "e^{i\\pi}+1=0",
        "积分" to "\\int_0^1 x^2\\,dx=\\frac{1}{3}",
        "求和" to "\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}",
        "矩阵" to "\\begin{pmatrix} 1 & 0 \\\\ 0 & 1 \\end{pmatrix}",
    )

    fun show(
        activity: AppCompatActivity,
        initialTex: String = "",
        initialBlock: Boolean = false,
        editing: Boolean = false,
        onInsert: (String) -> Unit,
    ) {
        val p = Palette.of(activity)
        var block = initialBlock
        var pageReady = false
        var previewWeb: WebView? = null
        var inputRef: AppCompatEditText? = null
        val handler = Handler(Looper.getMainLooper())
        var renderTask: Runnable? = null
        var renderNow: () -> Unit = {}
        var scheduleRender: () -> Unit = {}

        val dialog = Panels.show(activity, if (editing) "编辑公式" else "插入公式", "支持常用 LaTeX 子集 · 离线 KaTeX 渲染") { panel, dialog ->
            // 行内 / 块级切换
            val modeRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            var inlineChip: LinearLayout? = null
            var blockChip: LinearLayout? = null
            fun refreshMode() {
                modeRow.removeAllViews()
                val a = activity.chipUi("行内 \$…\$", !block, p) { block = false; refreshMode(); scheduleRender() }
                val b = activity.chipUi("块级 \$\$…\$\$", block, p) { block = true; refreshMode(); scheduleRender() }
                inlineChip = a; blockChip = b
                modeRow.addView(a, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = activity.dp(8) })
                modeRow.addView(b)
            }
            panel.addView(modeRow)

            val input = Panels.field(activity, "输入 LaTeX，如 \\frac{a}{b}", p, mono = true).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                minLines = 2
                maxLines = 4
                gravity = Gravity.TOP or Gravity.START
                setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10))
                if (initialTex.isNotEmpty()) {
                    setText(initialTex)
                    setSelection(initialTex.length)
                }
            }
            inputRef = input
            panel.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = activity.dp(8) })

            // 符号 chips
            val symRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            for ((tex, label) in SYMBOLS) {
                val b = Panels.smallButton(activity, label, p) { insertAtCursor(input, tex) }
                symRow.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = activity.dp(6) })
            }
            panel.addView(activity.labelUi("常用符号", 11.5f, p.onSurfaceVariant, true).apply { setPadding(0, activity.dp(10), 0, activity.dp(6)) })
            panel.addView(Panels.hScroll(activity, symRow))

            // 模板 chips
            val tplRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            for ((name, tex) in TEMPLATES) {
                val b = Panels.smallButton(activity, name, p) {
                    input.setText(tex)
                    input.setSelection(tex.length)
                    scheduleRender()
                }
                tplRow.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = activity.dp(6) })
            }
            panel.addView(activity.labelUi("公式模板", 11.5f, p.onSurfaceVariant, true).apply { setPadding(0, activity.dp(10), 0, activity.dp(6)) })
            panel.addView(Panels.hScroll(activity, tplRow))

            // 实时小预览
            panel.addView(activity.labelUi("实时预览", 11.5f, p.onSurfaceVariant, true).apply { setPadding(0, activity.dp(10), 0, activity.dp(6)) })
            val previewWrap = FrameLayout(activity).apply {
                background = activity.roundedBg(p.surfaceVariant, 14f, p.outline, 1)
                clipToOutline = true
            }
            val web = WebView(activity).apply {
                setBackgroundColor(Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                settings.domStorageEnabled = false
                settings.textZoom = 100
                isVerticalScrollBarEnabled = false
            }
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    pageReady = true
                    view.evaluateJavascript("setFormulaTheme('${PreviewColors.fg(p)}','${PreviewColors.error(p)}')", null)
                    renderNow()
                }
            }
            previewWeb = web
            previewWrap.addView(web, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, activity.dp(88)))
            panel.addView(previewWrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            web.loadUrl("file:///android_asset/web/formula.html")

            renderNow = renderNow@{
                val v = previewWeb ?: return@renderNow
                if (!pageReady) return@renderNow
                val tex = input.text?.toString().orEmpty()
                v.evaluateJavascript("setFormula(${Json.stringify(tex)}, $block)", null)
                v.requestLayout()
            }

            input.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    renderTask?.let { handler.removeCallbacks(it) }
                    val r = Runnable { renderNow() }
                    renderTask = r
                    handler.postDelayed(r, 180)
                }
            })

            panel.addView(Panels.buttonsRow(activity, { dialog.dismiss() }, if (editing) "更新公式" else "插入公式", {
                val tex = input.text?.toString().orEmpty().trim()
                if (tex.isEmpty()) {
                    input.error = "请输入 LaTeX 公式"
                } else {
                    dialog.dismiss()
                    onInsert(MarkdownActions.wrapFormula(tex, block))
                }
            }))

            scheduleRender = {
                renderTask?.let { handler.removeCallbacks(it) }
                val r = Runnable { renderNow() }
                renderTask = r
                handler.postDelayed(r, 60)
            }
            refreshMode()
        }
        dialog.setOnDismissListener {
            handler.removeCallbacksAndMessages(null)
            previewWeb?.let { w ->
                runCatching { w.stopLoading(); w.loadUrl("about:blank"); w.destroy() }
            }
            previewWeb = null
        }
    }

    private fun insertAtCursor(input: EditText, text: String) {
        val s = input.selectionStart.coerceAtLeast(0)
        val e = input.selectionEnd.coerceAtLeast(0)
        val a = minOf(s, e).coerceAtMost(input.text?.length ?: 0)
        val b = maxOf(s, e).coerceAtMost(input.text?.length ?: 0)
        input.text?.replace(a, b, text)
        input.setSelection((a + text.length).coerceAtMost(input.text?.length ?: 0))
    }
}

/** 取色辅助（给 WebView 的 formula.html 注入主题色）。 */
object PreviewColors {
    fun fg(p: Palette): String = hex(p.onSurface)
    fun error(p: Palette): String = hex(p.error)
    private fun hex(c: Int): String = String.format("#%06X", 0xFFFFFF and c)
}

/** 代码块编辑器：语言 chips + 多行等宽输入 → 围栏代码块。 */
object CodeBlockEditSheet {

    val LANGUAGES = listOf("plaintext", "kotlin", "java", "python", "javascript", "typescript", "json", "xml", "html", "css", "sql", "bash", "c", "cpp", "go", "rust", "yaml")

    fun show(activity: AppCompatActivity, existing: MarkdownActions.CodeFence?, onInsert: (String) -> Unit) {
        val p = Palette.of(activity)
        var lang = existing?.lang?.lowercase()?.ifBlank { "plaintext" } ?: "plaintext"
        if (lang == "text") lang = "plaintext"
        Panels.show(activity, if (existing != null) "编辑代码块" else "插入代码块", "支持高亮显示的语言 · 点击语言切换") { panel, dialog ->
            val langRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            fun refreshLang() {
                langRow.removeAllViews()
                for (l in LANGUAGES) {
                    val chip = activity.chipUi(l, l == lang, p) {
                        lang = l
                        refreshLang()
                    }
                    langRow.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = activity.dp(6) })
                }
            }
            refreshLang()
            panel.addView(Panels.hScroll(activity, langRow))

            val input = Panels.field(activity, "粘贴或输入代码…", p, mono = true).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                minLines = 6
                maxLines = 12
                gravity = Gravity.TOP or Gravity.START
                setText(existing?.code.orEmpty())
                setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10))
            }
            panel.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = activity.dp(10) })

            panel.addView(Panels.buttonsRow(activity, { dialog.dismiss() }, if (existing != null) "更新代码块" else "插入代码块", {
                val code = input.text?.toString().orEmpty()
                if (code.isBlank()) {
                    input.error = "请输入代码内容"
                } else {
                    dialog.dismiss()
                    onInsert(MarkdownActions.buildCodeBlock(lang, code))
                }
            }))
        }
    }
}
