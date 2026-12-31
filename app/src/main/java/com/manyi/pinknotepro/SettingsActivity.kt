package com.manyi.pinknotepro

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatTextView
import com.manyi.pinknotepro.data.Backgrounds
import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.data.Presets
import com.manyi.pinknotepro.data.Settings
import com.manyi.pinknotepro.export.MarkdownExporter
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.UiKit
import com.manyi.pinknotepro.ui.cardUi
import com.manyi.pinknotepro.ui.design.WeilianDialogs
import com.manyi.pinknotepro.ui.design.WeilianMotion
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.gradientBg
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.outlineButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.design.switchRow
import com.manyi.pinknotepro.ui.design.textButton
import com.manyi.pinknotepro.ui.design.textView
import com.manyi.pinknotepro.ui.labelUi
import com.manyi.pinknotepro.ui.rowUi
import com.manyi.pinknotepro.util.CrashGuard
import com.manyi.pinknotepro.util.FileOpener
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SettingsActivity : PinkBaseActivity() {

    private lateinit var column: LinearLayout
    private var progressHandle: WeilianDialogs.ProgressHandle? = null
    private var pendingBytes: ByteArray? = null
    private var pendingLabel: String = ""
    private val bg = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        writePending(uri)
    }
    private val createTxt = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        writePending(uri)
    }
    private val openImport = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) doImport(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        renderSections()
    }

    private fun writePending(uri: android.net.Uri?) {
        val data = pendingBytes
        val label = pendingLabel
        pendingBytes = null
        if (uri == null || data == null) return
        runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(data) }
            toast("已导出$label")
        }.onFailure { toast("导出失败：${it.message ?: "未知错误"}") }
    }

    private fun buildUi() {
        val p = palette()
        val root = FrameLayout(this).apply { setBackgroundColor(p.background) }
        setContentView(root)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(8), dp(4))
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface_variant, background = false)
        back.setOnClickListener { finish(); slideOut() }
        topBar.addView(back)
        topBar.addView(labelUi("设置", 18f, p.onSurface, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(topBar)
        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(36))
        }
        scroll.addView(column)
        col.addView(scroll)
    }

    private fun sectionTitle(text: String, p: Palette): TextView =
        labelUi(text, 13f, p.primary, true).apply {
            letterSpacing = 0.02f
            setPadding(dp(4), dp(16), 0, dp(8))
        }

    private fun newCard(p: Palette): LinearLayout {
        val card = cardUi(p, 20f)
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(4)) }
        card.addView(inner)
        column.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        return inner
    }

    private fun renderSections() {
        val p = palette()
        val s = settings()
        column.removeAllViews()

        // ---------------- 外观
        column.addView(sectionTitle("外观", p))
        val look = newCard(p)
        look.addView(rowUi("主题模式", "跟随系统 / 浅色 / 深色", p, trailing = Settings.THEME_NAMES[s.themeMode.coerceIn(0, 2)]) {
            val cur = settings().themeMode
            val items = Settings.THEME_NAMES.mapIndexed { i, name ->
                WeilianDialogs.SheetItem(title = name, selected = cur == i, onClick = {
                    repo().updateSettings { it.copy(themeMode = i) }
                    applyThemeMode(i)
                    recreate()
                })
            }
            WeilianDialogs.showSheet(this, "主题模式", "微涟 M3 浅色 / 暮色两套体系", items)
        })
        look.addView(sliderRow("字体大小", s.fontScale, Settings.MIN_FONT_SCALE, Settings.MAX_FONT_SCALE, 5, "%", p) { v ->
            repo().updateSettings { it.copy(fontScale = v, presetId = "custom") }
        })
        look.addView(sliderRow("界面大小", s.uiScale, Settings.MIN_UI_SCALE, Settings.MAX_UI_SCALE, 5, "%", p) { v ->
            repo().updateSettings { it.copy(uiScale = v, presetId = "custom") }
        })
        look.addView(labelUi("拖动松开后自动生效 · 界面 70%–150% · 字体 70%–180%", 11.5f, p.onSurfaceVariant).apply {
            setPadding(dp(14), dp(2), dp(14), dp(12))
        })

        // ---------------- 预设
        column.addView(sectionTitle("快捷预设", p))
        val hscroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (preset in Presets.ALL) {
            val active = preset.id == s.presetId
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), dp(11), dp(13), dp(11))
                background = if (active) roundedBg(p.primaryContainer, 16f, p.primary, 2) else roundedBg(p.surface, 16f, p.outline, 1)
                WeilianMotion.pressBounce(this)
                setOnClickListener {
                    repo().updateSettings { Presets.apply(it, preset) }
                    applyThemeMode(preset.themeMode)
                    val target = Presets.apply(settings(), preset)
                    repo().updateSettings { Presets.apply(it, preset) }
                    recreate()
                }
            }
            cell.addView(labelUi(preset.name, 13.5f, if (active) p.onPrimaryContainer else p.onSurface, true))
            cell.addView(labelUi(preset.desc, 11f, if (active) p.onPrimaryContainer else p.onSurfaceVariant).apply {
                setPadding(0, dp(4), 0, 0)
            })
            presetRow.addView(cell, LinearLayout.LayoutParams(dp(132), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(9) })
        }
        hscroll.addView(presetRow)
        column.addView(hscroll)

        // ---------------- 背景
        column.addView(sectionTitle("品牌区背景", p))
        val bgCard = newCard(p)
        val bgRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val book = repo().book()
        for (opt in Backgrounds.ALL) {
            val (st, en) = if (opt.id == "auto") {
                p.headerStart to p.headerEnd
            } else {
                Backgrounds.headerColors(opt.id, p.isNight, p.headerStart, p.headerEnd)
            }
            val active = s.backgroundId == opt.id
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, 0, 0, 0)
                WeilianMotion.pressBounce(this)
                setOnClickListener {
                    repo().updateSettings { it.copy(backgroundId = opt.id) }
                    recreate()
                }
            }
            val swatch = FrameLayout(this).apply {
                background = gradientBg(14f, st, en)
                layoutParams = LinearLayout.LayoutParams(dp(62), dp(42))
                if (active) foreground = roundedBg(Color.TRANSPARENT, 14f, p.onSurface, 2)
            }
            cell.addView(swatch)
            cell.addView(labelUi(opt.name, 11f, if (active) p.primary else p.onSurfaceVariant, active).apply {
                setPadding(0, dp(6), 0, 0)
                gravity = Gravity.CENTER
            })
            bgRow.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        bgCard.addView(bgRow)
        bgCard.addView(labelUi("渐变品牌头（主页顶部）配色；预览、导出与网页分享仍保持微涟 M3 主题色", 11.5f, p.onSurfaceVariant).apply {
            setPadding(dp(14), 0, dp(14), dp(12))
        })

        // ---------------- 输入
        column.addView(sectionTitle("输入", p))
        val inputCard = newCard(p)
        inputCard.addView(rowUi("回车键行为", "回车换行 / 收起键盘 / 保存并退出", p, trailing = Settings.ENTER_NAMES[s.enterKeyAction.coerceIn(0, 2)]) {
            val cur = settings().enterKeyAction
            val items = Settings.ENTER_NAMES.mapIndexed { i, name ->
                WeilianDialogs.SheetItem(title = name, selected = cur == i, onClick = {
                    repo().updateSettings { it.copy(enterKeyAction = i) }
                    renderSections()
                })
            }
            WeilianDialogs.showSheet(this, "回车键行为", "物理键盘 / 部分输入法生效", items)
        })
        val sw = switchRow("自动保存", "编辑停手一秒后自动写入本机", s.autoSave) { checked ->
            repo().updateSettings { it.copy(autoSave = checked) }
            toast(if (checked) "已开启自动保存" else "已关闭自动保存，记得手动点保存")
        }
        val swWrap = LinearLayout(this).apply { setPadding(dp(10), dp(2), dp(10), dp(8)) }
        swWrap.addView(sw, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        inputCard.addView(swWrap)

        // ---------------- 数据
        column.addView(sectionTitle("数据与分享", p))
        val dataCard = newCard(p)
        dataCard.addView(rowUi("备份全部笔记", "生成 .pinknote（含图片·贴纸·附件），可再导回", p, trailing = "导出") { doBackup() })
        dataCard.addView(rowUi("导入笔记", "支持 .pinknote 备份与 .txt / .md / .html", p, trailing = "导入") { openImport.launch(arrayOf("*/*")) })
        dataCard.addView(rowUi("导出全部 Markdown", "打包 .zip（每篇一个 .md + 附件）", p, trailing = "导出") { doExportAllMd() })
        dataCard.addView(rowUi("导出全部纯文本", "按排序整理好的 .txt", p, trailing = "导出") { doExportAllText() })
        dataCard.addView(rowUi("回收站", "已删除 ${book.trashed().size} 条 · 30 天内可恢复", p, trailing = "查看") {
            startActivity(Intent(this, TrashActivity::class.java)); slideIn()
        })
        dataCard.addView(rowUi("局域网分享", if (com.manyi.pinknotepro.net.LanShareManager.isRunning()) "正在分享 · 端口 ${com.manyi.pinknotepro.net.LanShareManager.port()}" else "同一 Wi-Fi 下用浏览器看笔记", p, trailing = "进入") {
            startActivity(Intent(this, LanShareActivity::class.java)); slideIn()
        })

        // ---------------- 关于
        column.addView(sectionTitle("关于", p))
        val aboutCard = newCard(p)
        aboutCard.addView(rowUi("用户协议与免责声明", "隐私说明与服务条款", p, trailing = "查看") {
            val i = Intent(this, AgreementActivity::class.java); i.putExtra(AgreementActivity.EXTRA_READONLY, true); startActivity(i); slideIn()
        })
        aboutCard.addView(rowUi("新手引导", "再看一遍怎么用", p, trailing = "查看") {
            startActivity(Intent(this, TutorialActivity::class.java)); slideIn()
        })
        aboutCard.addView(rowUi("更新日志", "每个版本的改动", p, trailing = "查看") {
            startActivity(DocumentActivity.intent(this, "docs/changelog.md", "更新日志")); slideIn()
        })
        aboutCard.addView(rowUi("开源许可", "Markwon · markdown-it · KaTeX · highlight.js 等", p, trailing = "查看") {
            startActivity(DocumentActivity.intent(this, "docs/licenses.md", "开源许可")); slideIn()
        })
        aboutCard.addView(rowUi("作者与联系", "ManYi（LuLu） · womanyi2023@outlook.com", p, trailing = "复制邮箱") {
            FileOpener.copyText(this, "邮箱", "womanyi2023@outlook.com")
        })
        aboutCard.addView(rowUi("版本", "PinkNote Pro 1.0.0 · GPL-3.0 · 离线优先，不收集任何数据", p))
        val crash = CrashGuard.latest(this)
        if (crash != null) {
            aboutCard.addView(rowUi("查看崩溃日志", "上次运行出过错 · 点这里复制日志内容", p, trailing = "查看") {
                val text = runCatching { crash.readText(Charsets.UTF_8) }.getOrElse { "（日志读取失败）" }
                WeilianDialogs.message(this, "崩溃日志", text.take(1500), "好")
            })
        }
        // 清空崩溃日志入口（仅存在时）
        if (crash != null) {
            val clear = textButton("清空本机崩溃日志", R.color.weilian_error)
            clear.setOnClickListener {
                CrashGuard.clear(this)
                toast("已清空崩溃日志")
                renderSections()
            }
            val wrap = LinearLayout(this).apply { setPadding(dp(8), 0, dp(8), dp(8)) }
            wrap.addView(clear)
            aboutCard.addView(wrap)
        }
    }

    private fun sliderRow(
        title: String,
        value: Int,
        min: Int,
        max: Int,
        step: Int,
        unit: String,
        p: Palette,
        onStopped: (Int) -> Unit,
    ): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(6)) }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(labelUi(title, 14.5f, p.onSurface), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val valueLabel = labelUi("$value$unit", 13f, p.primary, true)
        head.addView(valueLabel)
        row.addView(head)
        val bar = SeekBar(this).apply {
            this.max = (max - min) / step
            progress = ((value - min) / step).coerceIn(0, this.max)
            progressTintList = ColorStateList.valueOf(p.primary)
            thumbTintList = ColorStateList.valueOf(p.primary)
            progressBackgroundTintList = ColorStateList.valueOf(p.outlineVariant)
            setPadding(0, dp(8), 0, dp(8))
        }
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) valueLabel.text = "${min + progress * step}$unit"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val v = min + (seekBar?.progress ?: 0) * step
                onStopped(v)
                recreate()
            }
        })
        row.addView(bar)
        return row
    }

    // ------------------------------------------------------------ data actions

    private fun showProgress(msg: String) {
        progressHandle?.dismiss()
        progressHandle = WeilianDialogs.progress(this, msg)
    }

    private fun hideProgress() {
        progressHandle?.dismiss()
        progressHandle = null
    }

    private fun doBackup() {
        showProgress("正在打包备份…")
        bg.execute {
            val res = runCatching { repo().backupBytes() }
            main.post {
                hideProgress()
                res.onSuccess {
                    pendingBytes = it
                    pendingLabel = "备份"
                    createZip.launch(MarkdownExporter.backupFileName())
                }.onFailure { toast("备份失败：${it.message ?: "未知错误"}") }
            }
        }
    }

    private fun doExportAllMd() {
        showProgress("正在打包 Markdown…")
        bg.execute {
            val res = runCatching { MarkdownExporter.allMarkdownZip(repo().book(), repo()) }
            main.post {
                hideProgress()
                res.onSuccess {
                    pendingBytes = it
                    pendingLabel = "全部 Markdown"
                    createZip.launch(MarkdownExporter.allMarkdownZipName())
                }.onFailure { toast("导出失败：${it.message ?: "未知错误"}") }
            }
        }
    }

    private fun doExportAllText() {
        bg.execute {
            val res = runCatching { MarkdownExporter.allPlainText(repo().book()).toByteArray(Charsets.UTF_8) }
            main.post {
                res.onSuccess {
                    pendingBytes = it
                    pendingLabel = "全部纯文本"
                    createTxt.launch(MarkdownExporter.allTextName())
                }.onFailure { toast("导出失败：${it.message ?: "未知错误"}") }
            }
        }
    }

    private fun doImport(uri: android.net.Uri) {
        showProgress("正在导入…")
        bg.execute {
            val res = runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("无法读取所选文件")
                val parsed = repo().parseImport(bytes)
                val count = repo().mergeImport(parsed)
                count
            }
            main.post {
                hideProgress()
                res.onSuccess { count ->
                    toast("已导入 $count 条笔记")
                    renderSections()
                }.onFailure {
                    toast("导入失败：${it.message ?: "文件格式不正确"}")
                }
            }
        }
    }

    override fun onDestroy() {
        hideProgress()
        bg.shutdownNow()
        super.onDestroy()
    }
}
