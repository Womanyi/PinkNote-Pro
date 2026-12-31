package com.manyi.pinknotepro

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.AppCompatEditText
import com.google.android.material.card.MaterialCardView
import com.manyi.pinknotepro.data.Folder
import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.data.Note
import com.manyi.pinknotepro.data.NoteBook
import com.manyi.pinknotepro.data.Settings
import com.manyi.pinknotepro.export.MarkdownExporter
import com.manyi.pinknotepro.export.PdfExporter
import com.manyi.pinknotepro.preview.PreviewHtml
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.UiKit
import com.manyi.pinknotepro.ui.cardUi
import com.manyi.pinknotepro.ui.chipUi
import com.manyi.pinknotepro.ui.design.WeilianDialogs
import com.manyi.pinknotepro.ui.design.WeilianMotion
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.ellipsizeSingle
import com.manyi.pinknotepro.ui.design.gradientBg
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.iconUi
import com.manyi.pinknotepro.ui.labelUi
import com.manyi.pinknotepro.ui.tagUi
import com.manyi.pinknotepro.util.Formats
import java.io.File

class MainActivity : PinkBaseActivity() {

    private lateinit var root: FrameLayout
    private lateinit var headerPanel: LinearLayout
    private lateinit var headerStats: TextView
    private lateinit var listContainer: LinearLayout
    private lateinit var emptyView: View
    private lateinit var fab: View
    private lateinit var chipsRow: LinearLayout
    private lateinit var sortButton: TextView
    private lateinit var multiButton: TextView
    private lateinit var multiBar: LinearLayout
    private lateinit var searchField: AppCompatEditText

    private var query: String = ""
    private var selectedFolderId: String? = null
    private var multiSelectMode = false
    private val selectedIds = LinkedHashSet<String>()
    private var tutorialLaunched = false
    private var handledIntent: Intent? = null
    private var bgAtBuild: String = ""
    private var pendingMdExport: String? = null
    private var pendingPdfNote: Note? = null

    private val createMd = registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val text = pendingMdExport
        pendingMdExport = null
        if (uri == null || text == null) return@registerForActivityResult
        runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            toast("已导出 Markdown")
        }.onFailure { toast("导出失败：${it.message ?: "未知错误"}") }
    }
    private val createPdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val note = pendingPdfNote
        pendingPdfNote = null
        if (uri == null || note == null) return@registerForActivityResult
        val p = palette()
        val book = repo().book()
        val meta = mutableListOf(PreviewHtml.HeaderMeta(book.folderName(note.folderId)), PreviewHtml.HeaderMeta(if (note.isMarkdown) "MD" else "RT", true), PreviewHtml.HeaderMeta(Formats.dateTime(note.updatedAt)))
        if (note.attachments.isNotEmpty()) meta.add(PreviewHtml.HeaderMeta("附件 ${note.attachments.size}"))
        val html = PreviewHtml.document(p, settings().fontScale, note.displayTitle(), MarkdownExporter.markdownOf(note), note.attachments, meta, "print")
        val temp = File(cacheDir, "exports/pinknote_export.pdf")
        PdfExporter.exportToFile(this, root, html, note.displayTitle(), temp) { ok, err ->
            if (!ok) {
                toast("PDF 导出失败：${err ?: "未知错误"}")
                return@exportToFile
            }
            runCatching {
                contentResolver.openOutputStream(uri)?.use { out -> temp.inputStream().use { it.copyTo(out) } }
                toast("已导出 PDF")
            }.onFailure { toast("PDF 保存失败：${it.message ?: "未知错误"}") }
            runCatching { temp.delete() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!repo().settings().agreementAccepted) {
            startActivity(Intent(this, AgreementActivity::class.java))
            finish()
            return
        }
        bgAtBuild = repo().settings().backgroundId
        buildUi()
        handleIncoming(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncoming(intent)
    }

    override fun onResume() {
        super.onResume()
        val s = settings()
        if (!s.agreementAccepted) {
            startActivity(Intent(this, AgreementActivity::class.java))
            finish()
            return
        }
        if (s.backgroundId != bgAtBuild) {
            recreate()
            return
        }
        if (!s.tutorialDone && !tutorialLaunched) {
            tutorialLaunched = true
            startActivity(Intent(this, TutorialActivity::class.java))
            return
        }
        render()
    }

    // ------------------------------------------------------------ UI

    private fun buildUi() {
        val p = palette()
        val s = settings()
        root = FrameLayout(this).apply { setBackgroundColor(p.background) }
        setContentView(root)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // 渐变品牌头
        val (hs, he) = p.headerFor(s)
        headerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = gradientBg(28f, hs, he)
        }
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.addView(
            labelUi("PinkNote Pro", 25f, Color.WHITE, true).apply {
                letterSpacing = 0.01f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val settingsBtn = iconButton(R.drawable.ic_settings, R.color.weilian_white, background = false)
        settingsBtn.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
            slideIn()
        }
        brandRow.addView(settingsBtn)
        headerPanel.addView(brandRow)
        headerPanel.addView(labelUi(Formats.todayLine(), 12.5f, 0xCCFFFFFF.toInt()).apply { setPadding(0, dp(4), 0, 0) })
        headerPanel.addView(labelUi(Formats.greeting() + "，今天也要好好写字呀", 12.5f, 0xCCFFFFFF.toInt()).apply { setPadding(0, dp(3), 0, 0) })
        headerStats = labelUi("", 12f, 0xB3FFFFFF.toInt()).apply { setPadding(0, dp(7), 0, 0) }
        headerPanel.addView(headerStats)
        column.addView(headerPanel)

        val bodyTop = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), 0)
        }
        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(p.surfaceVariant, 14f, p.outline, 1)
            setPadding(dp(12), dp(1), dp(12), dp(1))
        }
        searchBox.addView(iconUi(R.drawable.ic_search, 18, p.onSurfaceVariant))
        searchField = AppCompatEditText(this).apply {
            hint = "搜索笔记…"
            setHintTextColor(p.onSurfaceVariant)
            setTextColor(p.onSurface)
            textSize = 14.5f
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(8), dp(10), 0, dp(10))
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString().orEmpty()
                    renderList()
                }
            })
        }
        searchBox.addView(searchField)
        bodyTop.addView(searchBox)

        val hscroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
        }
        chipsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hscroll.addView(chipsRow)
        bodyTop.addView(hscroll)

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(2))
        }
        sortButton = labelUi("", 12.5f, p.onSurfaceVariant, true).apply {
            setPadding(dp(4), dp(6), dp(4), dp(6))
            setOnClickListener { showSortSheet() }
        }
        tools.addView(sortButton)
        tools.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        multiButton = labelUi("多选", 12.5f, p.primary, true).apply {
            setPadding(dp(8), dp(6), dp(4), dp(6))
            setOnClickListener { toggleMulti() }
        }
        tools.addView(multiButton)
        bodyTop.addView(tools)
        column.addView(bodyTop)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(4), dp(18), dp(96))
        }
        scroll.addView(listContainer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        column.addView(scroll)

        buildEmptyView(p)
        buildFab(p)
        buildMultiBar(p)
    }

    private fun buildEmptyView(p: Palette) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val iconWrap = FrameLayout(this).apply {
            background = roundedBg(p.primaryContainer, 32f)
            layoutParams = LinearLayout.LayoutParams(dp(88), dp(88))
        }
        iconWrap.addView(iconUi(R.drawable.ic_note, 38, p.primary), FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER))
        box.addView(iconWrap)
        box.addView(labelUi("还没有笔记呢", 15f, p.onSurface, true).apply {
            setPadding(0, dp(14), 0, 0)
            gravity = Gravity.CENTER
        })
        box.addView(labelUi("点右下角的 ＋ 写下第一条，支持 Markdown", 12.5f, p.onSurfaceVariant).apply {
            setPadding(0, dp(6), 0, 0)
            gravity = Gravity.CENTER
        })
        val cta = primaryButton("写第一条")
        cta.setOnClickListener { openEditor(null) }
        box.addView(cta, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
            gravity = Gravity.CENTER_HORIZONTAL
        })
        emptyView = box
        root.addView(emptyView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    private fun buildFab(p: Palette) {
        val wrap = FrameLayout(this).apply {
            background = gradientBg(30f, p.primary, p.secondary).apply { setStroke(dp(1), p.primary) }
            elevation = dp(6).toFloat()
            isClickable = true
            contentDescription = "新建笔记"
            WeilianMotion.pressBounce(this)
            setOnClickListener { openEditor(null) }
        }
        wrap.addView(iconUi(R.drawable.ic_add, 26, Color.WHITE), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        fab = wrap
        root.addView(fab, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END).apply {
            rightMargin = dp(18)
            bottomMargin = dp(18)
        })
    }

    private fun multiAction(label: String, color: Int, bg: Int, onClick: () -> Unit): TextView {
        val p = palette()
        return labelUi(label, 13f, color, true).apply {
            gravity = Gravity.CENTER
            isFocusable = false
            isFocusableInTouchMode = false
            // 与其它按钮统一：40dp 高、12dp 圆角、1dp 边框
            minHeight = dp(40)
            minimumHeight = dp(40)
            setPadding(dp(6), 0, dp(6), 0)
            background = roundedBg(bg, 12f, if (bg == p.primary) p.primary else p.outline, 1)
            WeilianMotion.pressBounce(this)
            setOnClickListener { onClick() }
        }
    }

    private fun buildMultiBar(p: Palette) {
        multiBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedBg(p.surface, 20f, p.outline, 1)
            elevation = dp(4).toFloat()
            visibility = View.GONE
        }
        fun add(label: String, color: Int, bg: Int, onClick: () -> Unit) {
            val v = multiAction(label, color, bg, onClick)
            multiBar.addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
        add("置顶", p.onPrimary, p.primary) { multiPin() }
        add("移动", p.onSurface, p.surfaceVariant) { multiMove() }
        add("删除", p.error, p.errorContainer) { multiDelete() }
        add("取消", p.onSurfaceVariant, p.surfaceVariant) { exitMulti() }
        root.addView(multiBar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            leftMargin = dp(14); rightMargin = dp(14); bottomMargin = dp(14)
        })
    }

    // ------------------------------------------------------------ render

    private fun render() {
        val p = palette()
        val s = settings()
        val book = repo().book()
        headerStats.text = "${book.activeCount()} 条笔记 · ${book.folderCount()} 个文件夹"
        sortButton.text = "排序：${Settings.SORT_NAMES[s.sortBy.coerceIn(0, 2)]} ▾"
        multiButton.text = if (multiSelectMode) "完成" else "多选"
        renderChips(p)
        renderList()
        if (multiSelectMode) {
            if (multiBar.visibility != View.VISIBLE) {
                multiBar.visibility = View.VISIBLE
                multiBar.alpha = 0f
                multiBar.translationY = dp(24).toFloat()
                multiBar.animate().alpha(1f).translationY(0f).setDuration(220)
                    .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
            }
            fab.animate().cancel()
            fab.isClickable = false
            fab.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f).setDuration(160).withEndAction { fab.visibility = View.GONE }.start()
        } else {
            if (multiBar.visibility == View.VISIBLE) {
                multiBar.animate().cancel()
                multiBar.animate().alpha(0f).translationY(dp(20).toFloat()).setDuration(160).withEndAction {
                    multiBar.visibility = View.GONE
                    multiBar.translationY = 0f
                    multiBar.alpha = 1f
                }.start()
            }
            if (fab.visibility != View.VISIBLE || fab.alpha < 1f) {
                fab.animate().cancel()
                fab.visibility = View.VISIBLE
                fab.isClickable = true
                fab.alpha = 0f
                fab.scaleX = 0.7f
                fab.scaleY = 0.7f
                fab.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.6f)).start()
            }
        }
    }

    private fun renderChips(p: Palette) {
        val book = repo().book()
        if (selectedFolderId != null && book.folder(selectedFolderId) == null) selectedFolderId = null
        chipsRow.removeAllViews()
        fun add(v: View) {
            chipsRow.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            })
        }
        add(chipUi("全部", selectedFolderId == null, p, iconRes = R.drawable.ic_folder) {
            selectedFolderId = null
            render()
        })
        for (f in book.folders) {
            val chip = chipUi(f.name.ifBlank { "未分类" }, selectedFolderId == f.id, p, dotColor = Palette.accentFor(f.colorKey)) {
                selectedFolderId = f.id
                render()
            }
            chip.setOnLongClickListener {
                showFolderActions(f)
                true
            }
            add(chip)
        }
        add(chipUi("＋ 新建", false, p, iconRes = R.drawable.ic_folder_plus) { promptNewFolder() })
        add(chipUi("回收站", false, p, iconRes = R.drawable.ic_trash) {
            startActivity(Intent(this, TrashActivity::class.java))
            slideIn()
        })
    }

    private fun renderList() {
        val p = palette()
        val s = settings()
        val book = repo().book()
        val list = book.query(query, selectedFolderId, s.sortBy)
        listContainer.removeAllViews()
        val hasAny = book.activeCount() > 0
        emptyView.visibility = if (!hasAny) View.VISIBLE else View.GONE
        if (!hasAny) return
        if (list.isEmpty()) {
            val msg = if (query.isBlank()) "这个文件夹还是空的呀" else "没找到「$query」"
            listContainer.addView(labelUi(msg, 13f, p.onSurfaceVariant).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(48), 0, 0)
            })
            return
        }
        list.forEachIndexed { i, note ->
            val card = noteCard(note, book, p)
            listContainer.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
            if (i < 8 && !multiSelectMode) WeilianMotion.enterUp(card, (i * 28).toLong())
        }
    }

    private fun noteCard(note: Note, book: NoteBook, p: Palette): MaterialCardView {
        val selected = multiSelectMode && note.id in selectedIds
        val card = cardUi(p, 20f, if (selected) p.primaryContainer else p.surface).apply {
            strokeColor = if (selected) p.primary else p.outline
            isClickable = true
            isLongClickable = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
        }
        card.addView(col)

        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (multiSelectMode) {
            val box = TextView(this).apply {
                text = if (selected) "✓" else ""
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(p.onPrimary)
                includeFontPadding = false
                background = if (selected) roundedBg(p.primary, 9f) else roundedBg(Color.TRANSPARENT, 9f, p.outlineVariant, 2)
            }
            r1.addView(box, LinearLayout.LayoutParams(dp(19), dp(19)).apply { marginEnd = dp(8) })
        }
        if (note.pinned) {
            val pin = iconUi(R.drawable.ic_pin, 14, p.primary)
            (pin.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5)
            r1.addView(pin)
        }
        r1.addView(
            labelUi(note.displayTitle(), 15f, p.onSurface, true).apply { ellipsizeSingle() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        if (note.attachments.isNotEmpty()) {
            val att = iconUi(R.drawable.ic_attachment, 13, p.onSurfaceVariant)
            (att.layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
            r1.addView(att)
            r1.addView(labelUi("${note.attachments.size}", 11f, p.onSurfaceVariant).apply { setPadding(dp(2), 0, 0, 0) })
        }
        val badge = tagUi(if (note.isMarkdown) "MD" else "RT", p.primaryContainer, p.onPrimaryContainer)
        r1.addView(badge, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) })
        col.addView(r1)

        val preview = MarkdownActions.previewOf(if (note.isMarkdown) note.body else MarkdownActions.fromRichNote(note), 72)
        if (preview.isNotBlank()) {
            col.addView(labelUi(preview, 13f, p.onSurfaceVariant).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(5), 0, 0)
            })
        }
        val meta = StringBuilder(book.folderName(note.folderId)).append(" · ").append(Formats.relative(note.updatedAt))
        val imgCount = MarkdownActions.imageCount(note.body)
        if (imgCount > 0) meta.append(" · 图片 ").append(imgCount)
        col.addView(labelUi(meta.toString(), 11.5f, p.onSurfaceVariant).apply { setPadding(0, dp(8), 0, 0) })

        card.setOnClickListener {
            if (multiSelectMode) toggleSelect(note.id) else openEditor(note.id)
        }
        card.setOnLongClickListener {
            if (!multiSelectMode) {
                multiSelectMode = true
                selectedIds.clear()
                selectedIds.add(note.id)
                render()
            }
            true
        }
        return card
    }

    // ------------------------------------------------------------ actions

    private fun openEditor(noteId: String?) {
        val intent = Intent(this, EditorActivity::class.java)
        if (noteId != null) intent.putExtra(EditorActivity.EXTRA_NOTE_ID, noteId)
        else intent.putExtra(EditorActivity.EXTRA_FOLDER_ID, selectedFolderId)
        startActivity(intent)
        slideIn()
    }

    private fun showSortSheet() {
        val cur = settings().sortBy
        val items = Settings.SORT_NAMES.mapIndexed { i, name ->
            WeilianDialogs.SheetItem(
                title = name,
                subtitle = when (i) {
                    0 -> "最近修改的排在前面"
                    1 -> "按创建时间倒序"
                    else -> "按标题拼音 / 字母排序"
                },
                selected = cur == i,
                onClick = {
                    repo().updateSettings { it.copy(sortBy = i) }
                    render()
                },
            )
        }
        WeilianDialogs.showSheet(this, "排序方式", "选择笔记列表的排序规则", items)
    }

    private fun promptNewFolder() {
        WeilianDialogs.prompt(this, "新建文件夹", "文件夹名称", "") { name ->
            val f = Folder(name = name.trim())
            repo().replaceBook(repo().book().upsertFolder(f))
            toast("已新建文件夹「${f.name}」")
            render()
        }
    }

    private fun showFolderActions(f: Folder) {
        val items = listOf(
            WeilianDialogs.SheetItem(title = "重命名", subtitle = "当前：${f.name}", iconRes = R.drawable.ic_edit, onClick = {
                WeilianDialogs.prompt(this, "重命名文件夹", "文件夹名称", f.name) { name ->
                    val next = repo().book().let { b -> b.upsertFolder(f.copy(name = name.trim())) }
                    repo().replaceBook(next)
                    render()
                }
            }),
            WeilianDialogs.SheetItem(title = "选择颜色", subtitle = Folder.colorLabel(f.colorKey), iconRes = R.drawable.ic_palette, onClick = {
                val colors = Folder.COLORS.map { key ->
                    WeilianDialogs.SheetItem(title = Folder.colorLabel(key), selected = key == f.colorKey, onClick = {
                        repo().replaceBook(repo().book().upsertFolder(f.copy(colorKey = key)))
                        render()
                    })
                }
                WeilianDialogs.showSheet(this, "文件夹颜色", f.name, colors)
            }),
            WeilianDialogs.SheetItem(title = "选择图标", subtitle = Folder.iconLabel(f.iconKey), iconRes = R.drawable.ic_sticker, onClick = {
                val icons = Folder.ICONS.map { key ->
                    WeilianDialogs.SheetItem(title = Folder.iconLabel(key), selected = key == f.iconKey, onClick = {
                        repo().replaceBook(repo().book().upsertFolder(f.copy(iconKey = key)))
                        render()
                    })
                }
                WeilianDialogs.showSheet(this, "文件夹图标", f.name, icons)
            }),
            WeilianDialogs.SheetItem(title = "删除文件夹", subtitle = "文件夹内的笔记会回到「未分类」", iconRes = R.drawable.ic_trash, danger = true, onClick = {
                WeilianDialogs.confirm(this, "删除文件夹", "确定删除「${f.name}」吗？文件夹内的笔记不会被删除，会回到「未分类」。", "删除", danger = true) {
                    repo().replaceBook(repo().book().removeFolder(f.id))
                    if (selectedFolderId == f.id) selectedFolderId = null
                    render()
                }
            }),
        )
        WeilianDialogs.showSheet(this, "文件夹", f.name, items)
    }

    private fun showNoteMenu(note: Note) {
        val items = listOf(
            WeilianDialogs.SheetItem(
                title = if (note.pinned) "取消置顶" else "置顶",
                subtitle = if (note.pinned) "回到普通排序" else "置顶到列表最前",
                iconRes = R.drawable.ic_pin,
                onClick = {
                    repo().upsertNote(note.copy(pinned = !note.pinned, updatedAt = System.currentTimeMillis()))
                    render()
                },
            ),
            WeilianDialogs.SheetItem(title = "移动到文件夹", subtitle = "当前：${repo().book().folderName(note.folderId)}", iconRes = R.drawable.ic_folder) {
                showMoveFolder(note)
            },
            WeilianDialogs.SheetItem(title = "复制为新笔记", subtitle = "复制正文（不含附件）", iconRes = R.drawable.ic_copy) {
                val copy = note.copy(
                    id = Note.newId(),
                    title = if (note.title.isBlank()) "" else note.title + " 副本",
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    pinned = false,
                    deletedAt = null,
                    attachments = emptyList(),
                )
                repo().upsertNote(copy)
                toast("已复制为新笔记")
                render()
            },
            WeilianDialogs.SheetItem(title = "导出 Markdown", subtitle = ".md 文件", iconRes = R.drawable.ic_export) {
                pendingMdExport = MarkdownExporter.markdownOf(note)
                createMd.launch(MarkdownExporter.fileName(note.displayTitle(), "md"))
            },
            WeilianDialogs.SheetItem(title = "导出 PDF", subtitle = "系统打印 → 保存为 PDF", iconRes = R.drawable.ic_export) {
                exportPdf(note)
            },
            WeilianDialogs.SheetItem(title = "移到回收站", subtitle = "30 天内可以恢复", iconRes = R.drawable.ic_trash, danger = true) {
                repo().upsertNote(note.copy(deletedAt = System.currentTimeMillis()))
                toast("已移到回收站")
                render()
            },
        )
        WeilianDialogs.showSheet(this, note.displayTitle(), "长按菜单", items)
    }

    private fun showMoveFolder(note: Note) {
        val book = repo().book()
        val items = mutableListOf<WeilianDialogs.SheetItem>()
        items.add(WeilianDialogs.SheetItem(title = "未分类", selected = note.folderId == null, onClick = {
            repo().upsertNote(note.copy(folderId = null))
            toast("已移到「未分类」")
            render()
        }))
        for (f in book.folders) {
            items.add(WeilianDialogs.SheetItem(
                title = f.name,
                selected = note.folderId == f.id,
                onClick = {
                    repo().upsertNote(note.copy(folderId = f.id))
                    toast("已移到「${f.name}」")
                    render()
                },
            ))
        }
        WeilianDialogs.showSheet(this, "移动到文件夹", note.displayTitle(), items)
    }

    private fun exportPdf(note: Note) {
        pendingPdfNote = note
        createPdf.launch(MarkdownExporter.fileName(note.displayTitle(), "pdf"))
    }

    private fun toggleMulti() {
        multiSelectMode = !multiSelectMode
        selectedIds.clear()
        render()
    }

    private fun exitMulti() {
        multiSelectMode = false
        selectedIds.clear()
        render()
    }

    private fun toggleSelect(id: String) {
        if (!selectedIds.add(id)) selectedIds.remove(id)
        render()
    }

    private fun selectedNotes(): List<Note> {
        val book = repo().book()
        return selectedIds.mapNotNull { book.note(it) }
    }

    private fun multiPin() {
        val notes = selectedNotes()
        if (notes.isEmpty()) return
        var b = repo().book()
        notes.forEach { n -> b = b.upsert(n.copy(pinned = true)) }
        repo().replaceBook(b)
        toast("已置顶 ${notes.size} 条")
        exitMulti()
    }

    private fun multiMove() {
        val notes = selectedNotes()
        if (notes.isEmpty()) return
        val book = repo().book()
        val items = mutableListOf<WeilianDialogs.SheetItem>()
        items.add(WeilianDialogs.SheetItem(title = "未分类", onClick = {
            var b = repo().book()
            notes.forEach { n -> b = b.upsert(n.copy(folderId = null)) }
            repo().replaceBook(b)
            toast("已移动 ${notes.size} 条到「未分类」")
            exitMulti()
        }))
        for (f in book.folders) {
            items.add(WeilianDialogs.SheetItem(title = f.name, onClick = {
                var b = repo().book()
                notes.forEach { n -> b = b.upsert(n.copy(folderId = f.id)) }
                repo().replaceBook(b)
                toast("已移动 ${notes.size} 条到「${f.name}」")
                exitMulti()
            }))
        }
        WeilianDialogs.showSheet(this, "移动 ${notes.size} 条笔记到", "批量移动", items)
    }

    private fun multiDelete() {
        val notes = selectedNotes()
        if (notes.isEmpty()) return
        WeilianDialogs.confirm(this, "移到回收站", "选中的 ${notes.size} 条笔记将移到回收站，30 天内可以恢复。", "移到回收站", danger = true) {
            val now = System.currentTimeMillis()
            var b = repo().book()
            notes.forEach { n -> b = b.upsert(n.copy(deletedAt = now)) }
            repo().replaceBook(b)
            toast("已移到回收站")
            exitMulti()
        }
    }

    private fun handleIncoming(int: Intent?) {
        if (int == null || int === handledIntent) return
        val text: String? = when (int.action) {
            Intent.ACTION_SEND -> int.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            Intent.ACTION_VIEW -> int.data?.let { uri ->
                runCatching { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }
            else -> null
        }
        if (text.isNullOrBlank()) return
        handledIntent = int
        val note = Note(body = text.trim())
        repo().upsertNote(note)
        toast("已收进新笔记")
        openEditor(note.id)
    }
}
