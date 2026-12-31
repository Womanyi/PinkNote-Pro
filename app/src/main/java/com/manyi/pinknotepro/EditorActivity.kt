package com.manyi.pinknotepro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.AppCompatEditText
import com.google.android.material.button.MaterialButton
import com.manyi.pinknotepro.data.Attachment
import com.manyi.pinknotepro.data.AttachmentStore
import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.data.Note
import com.manyi.pinknotepro.data.Settings
import com.manyi.pinknotepro.data.StickerStore
import com.manyi.pinknotepro.export.MarkdownExporter
import com.manyi.pinknotepro.export.PdfExporter
import com.manyi.pinknotepro.preview.MarkdownPreviewView
import com.manyi.pinknotepro.preview.PreviewHtml
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.UiKit
import com.manyi.pinknotepro.ui.design.WeilianDialogs
import com.manyi.pinknotepro.ui.design.WeilianMotion
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.gradientBg
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.design.rippleBg
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.design.textView
import com.manyi.pinknotepro.ui.iconUi
import com.manyi.pinknotepro.ui.labelUi
import com.manyi.pinknotepro.ui.sheets.CodeBlockEditSheet
import com.manyi.pinknotepro.ui.sheets.FormulaEditSheet
import com.manyi.pinknotepro.ui.sheets.InsertPanel
import com.manyi.pinknotepro.ui.sheets.Panels
import com.manyi.pinknotepro.ui.sheets.TableEditSheet
import com.manyi.pinknotepro.util.FileOpener
import com.manyi.pinknotepro.util.Formats
import io.noties.markwon.Markwon
import io.noties.markwon.editor.MarkwonEditor
import io.noties.markwon.editor.MarkwonEditorTextWatcher
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque
import java.util.UUID

class EditorActivity : PinkBaseActivity() {

    companion object {
        const val EXTRA_NOTE_ID = "note_id"
        const val EXTRA_FOLDER_ID = "folder_id"
    }

    private data class Snapshot(val text: String, val start: Int, val end: Int)

    private lateinit var root: FrameLayout
    private lateinit var titleField: AppCompatEditText
    private lateinit var bodyField: AppCompatEditText
    private lateinit var editScroll: ScrollView
    private lateinit var previewView: MarkdownPreviewView
    private lateinit var toolbarHost: HorizontalScrollView
    private lateinit var toolbarArea: LinearLayout
    private lateinit var toolbarToggle: TextView
    private var toolbarCollapsed = false
    private lateinit var previewBar: HorizontalScrollView
    private lateinit var previewSelBar: HorizontalScrollView
    private lateinit var saveBadge: TextView
    private lateinit var selHint: TextView
    private lateinit var attachmentsBox: LinearLayout
    private lateinit var richBanner: TextView
    private lateinit var statusLabel: TextView
    private lateinit var editChip: TextView
    private lateinit var previewChip: TextView
    private lateinit var saveBtn: MaterialButton

    private var noteId: String? = null
    private var lastSavedAt: Long = 0L
    private var folderId: String? = null
    private var current: Note = Note()
    private val attachments = mutableListOf<Attachment>()
    private var dirty = false
    private var previewMode = false
    private var selLine: Int = -1
    private var selText: String = ""
    private var restoring = false
    private val handler = Handler(Looper.getMainLooper())
    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var typingSnapshot: Runnable? = null
    private var pendingMdExport: String? = null
    private var pendingPdfTitle: String? = null
    private val autoSave = Runnable { if (dirty && settings().autoSave) saveSilently(auto = true) }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) handlePickedImage(uri)
    }
    private val pickSticker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) handlePickedSticker(uri)
    }
    private val openAttachments = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) addAttachments(uris)
    }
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
        val title = pendingPdfTitle
        pendingPdfTitle = null
        if (uri == null || title == null) return@registerForActivityResult
        val temp = File(cacheDir, "exports/pinknote_export.pdf")
        PdfExporter.exportToFile(this, root, buildHtml("print"), title, temp) { ok, err ->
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
        noteId = intent.getStringExtra(EXTRA_NOTE_ID)
        val existing = noteId?.let { repo().note(it) }
        if (existing != null) {
            current = existing
            folderId = existing.folderId
            attachments.clear()
            attachments.addAll(existing.attachments)
        } else {
            noteId = null
            folderId = intent.getStringExtra(EXTRA_FOLDER_ID)
            current = Note(folderId = folderId)
        }
        buildUi()
        populate()
    }

    // ------------------------------------------------------------ build

    private fun buildUi() {
        val p = palette()
        root = FrameLayout(this).apply { setBackgroundColor(p.background) }
        setContentView(root)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // 保存提示徽标（顶部居中浮动，淡入滑出）
        saveBadge = labelUi("已保存", 12f, p.onPrimaryContainer, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = roundedBg(p.primaryContainer, 18f, p.primary, 1)
            elevation = dp(4).toFloat()
            visibility = View.GONE
            alpha = 0f
        }
        root.addView(saveBadge, FrameLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(62)
        })

        // 顶栏
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(4))
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface_variant, background = false)
        back.setOnClickListener { handleBack() }
        topBar.addView(back)
        statusLabel = labelUi("已保存", 11.5f, p.onSurfaceVariant).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        topBar.addView(statusLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        editChip = segmentedLabel("编辑") { setPreview(false) }
        previewChip = segmentedLabel("预览") { setPreview(true) }
        topBar.addView(editChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) })
        topBar.addView(previewChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        saveBtn = primaryButton("保存")
        saveBtn.setOnClickListener { manualSave() }
        topBar.addView(saveBtn)
        val more = iconButton(R.drawable.ic_more, R.color.weilian_on_surface_variant, background = false)
        more.setOnClickListener { showMoreMenu() }
        topBar.addView(more)
        column.addView(topBar)

        // 标题
        titleField = AppCompatEditText(this).apply {
            hint = "标题（可留空）"
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(p.onSurface)
            setHintTextColor(p.onSurfaceVariant)
            setBackground(null)
            setPadding(dp(16), dp(6), dp(16), dp(4))
            maxLines = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            includeFontPadding = false
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { if (!restoring) markDirty() }
            })
        }
        column.addView(titleField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val divider = View(this).apply { setBackgroundColor(p.outline) }
        column.addView(divider, LinearLayout.LayoutParams(dp(36), dp(1)).apply {
            marginStart = dp(16)
            topMargin = dp(2)
            bottomMargin = dp(4)
        })

        // 内容区：编辑 ScrollView 与预览 WebView 叠放
        val contentFrame = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        editScroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val editColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        richBanner = labelUi("旧版富文本笔记 · 点此转换为 Markdown", 12f, p.onPrimaryContainer, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = roundedBg(p.primaryContainer, 12f)
            visibility = View.GONE
            setOnClickListener { convertRichToMarkdown() }
        }
        editColumn.addView(richBanner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = dp(14); rightMargin = dp(14); bottomMargin = dp(4)
        })

        bodyField = AppCompatEditText(this).apply {
            hint = "写点什么吧… 支持 Markdown"
            textSize = 15f
            typeface = Typeface.MONOSPACE
            setTextColor(p.onSurface)
            setHintTextColor(p.onSurfaceVariant)
            setBackground(null)
            setLineSpacing(dp(3).toFloat(), 1f)
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(14), dp(8), dp(14), dp(12))
            minHeight = dp(260)
            includeFontPadding = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setHorizontallyScrolling(false)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (restoring) return
                    markDirty()
                    scheduleTypingSnapshot()
                }
            })
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) handleEnterKey() else false
            }
        }
        editColumn.addView(bodyField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        attachmentsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(6), dp(14), dp(28))
        }
        editColumn.addView(attachmentsBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        editScroll.addView(editColumn, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        contentFrame.addView(editScroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        previewView = MarkdownPreviewView(this).apply {
            visibility = View.GONE
            onOpenAttachment = { id -> openAttachmentById(id) }
            onExternalLink = { url -> FileOpener.openUrl(this@EditorActivity, url) }
            onUpdateTable = { index, tableMd -> handlePreviewTableUpdate(index, tableMd) }
            onSelection = { line, text ->
                selLine = line
                selText = text
                if (::previewSelBar.isInitialized) {
                    showPreviewSelBar(previewMode && line >= 0 && text.isNotBlank())
                }
            }
        }
        contentFrame.addView(previewView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        column.addView(contentFrame)

        // 编辑模式：选中文字时显示的提示条
        selHint = labelUi("", 11.5f, p.onPrimaryContainer, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = roundedBg(p.primaryContainer, 10f)
            visibility = View.GONE
        }
        column.addView(selHint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = dp(10); rightMargin = dp(10); topMargin = dp(4)
        })

        // 查看模式：选中文字后出现的格式条（标题 / 正文 / 加粗 / 斜体 / 删除线），改完回写 Markdown
        previewSelBar = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(10), dp(4), dp(10), dp(4))
            visibility = View.GONE
        }
        val selRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        for ((label, act) in listOf(
            "H1 标题" to "h1", "H2 副标题" to "h2", "H3 小标题" to "h3", "正文" to "p",
            "加粗" to "bold", "斜体" to "italic", "删除线" to "strike",
        )) {
            val b = Panels.smallButton(this, label, p, primary = (act == "bold" || act == "h1")) { applyPreviewFormat(act) }
            selRow.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        previewSelBar.addView(selRow)
        column.addView(previewSelBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // 编辑工具栏区域：左侧固定「隐藏/展开工具」按钮，右侧横向滚动工具条
        buildToolbar(p)
        toolbarArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(6))
            setBackgroundColor(p.surface)
        }
        toolbarToggle = Panels.smallButton(this, "隐藏工具 ▾", p) { toggleToolbar() }
        toolbarArea.addView(toolbarToggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(6)
        })
        toolbarArea.addView(toolbarHost, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(toolbarArea)
        buildPreviewBar(p)
        column.addView(previewBar)
        updateSegments(p)
    }

    /** 查看（预览）模式下的快捷栏：可直接添加表格 / 公式 / 代码块；表格本身可点单元格编辑。 */
    private fun buildPreviewBar(p: Palette) {
        previewBar = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(10), dp(4), dp(10), dp(6))
            setBackgroundColor(p.surface)
            visibility = View.GONE
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val addTable = Panels.smallButton(this, "＋ 添加表格", p, primary = true) { addTableFromPreview() }
        val addFormula = Panels.smallButton(this, "＋ 公式", p) {
            FormulaEditSheet.show(this) { md -> appendBlockAtEnd(md) }
        }
        val addCode = Panels.smallButton(this, "＋ 代码块", p) {
            CodeBlockEditSheet.show(this, null) { md -> appendBlockAtEnd(md) }
        }
        row.addView(addTable, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        row.addView(addFormula, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        row.addView(addCode, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        row.addView(labelUi("表格可直接点单元格编辑 · 上方按钮加减行列", 11f, p.onSurfaceVariant))
        previewBar.addView(row)
    }

    private fun segmentedLabel(text: String, onClick: () -> Unit): TextView =
        labelUi(text, 12f, palette().onSurfaceVariant, true).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            isFocusable = false
            isFocusableInTouchMode = false
            minHeight = dp(38)
            minimumHeight = dp(38)
            minWidth = dp(52)
            minimumWidth = dp(52)
            setPadding(dp(10), 0, dp(10), 0)
            WeilianMotion.pressBounce(this)
            setOnClickListener { onClick() }
        }

    private fun updateSegments(p: Palette) {
        editChip.background = if (!previewMode) roundedBg(p.primary, 12f, p.primary, 1) else roundedBg(p.surface, 12f, p.outline, 1)
        editChip.setTextColor(if (!previewMode) p.onPrimary else p.onSurfaceVariant)
        previewChip.background = if (previewMode) roundedBg(p.primary, 12f, p.primary, 1) else roundedBg(p.surface, 12f, p.outline, 1)
        previewChip.setTextColor(if (previewMode) p.onPrimary else p.onSurfaceVariant)
    }

    private fun buildToolbar(p: Palette) {
        toolbarHost = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, 0, dp(8), 0)
            setBackgroundColor(Color.TRANSPARENT)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // 按功能分组，组间用细分隔线，顺序固定：标题 → 字形 → 段落 → 块级插入 → 媒体 → 历史
        val groups: List<List<Pair<String, () -> Unit>>> = listOf(
            listOf("H1 标题" to { heading(1) }, "H2 副标题" to { heading(2) }, "H3 小标题" to { heading(3) }),
            listOf("加粗" to { wrapSelection("bold") }, "斜体" to { wrapSelection("italic") }, "删除线" to { wrapSelection("strike") }, "行内代码" to { wrapSelection("code") }),
            listOf("引用" to { toggleLinePrefix("> ") }, "无序列表" to { toggleLinePrefix("- ") }, "有序列表" to { toggleLinePrefix("1. ") }, "任务列表" to { toggleLinePrefix("- [ ] ") }),
            listOf("代码块" to { openCodeSheet() }, "表格" to { openTableSheet() }, "公式" to { FormulaEditSheet.show(this) { md -> insertBlock(md) } }, "分割线" to { insertBlock("---") }),
            listOf("链接" to { insertLink() }, "图片" to { pickImage.launch("image/*") }, "附件" to { openAttachments.launch(arrayOf("*/*")) }, "表情贴纸" to { openInsertPanel() }),
            listOf("撤销" to { undo() }, "重做" to { redo() }),
        )
        groups.forEachIndexed { gi, group ->
            if (gi > 0) {
                row.addView(View(this).apply { setBackgroundColor(p.outline) }, LinearLayout.LayoutParams(dp(1), dp(20)).apply {
                    marginStart = dp(2)
                    marginEnd = dp(8)
                })
            }
            for ((label, action) in group) {
                val b = Panels.smallButton(this, label, p) { action() }
                row.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                })
            }
        }
        toolbarHost.addView(row)
    }

    /** 收起 / 展开编辑工具栏，让出更多书写空间（带动画与文字提示）。 */
    private fun toggleToolbar() {
        if (previewMode || !::toolbarHost.isInitialized) return
        toolbarCollapsed = !toolbarCollapsed
        toolbarToggle.text = if (toolbarCollapsed) "展开工具 ▸" else "隐藏工具 ▾"
        toolbarHost.animate().cancel()
        if (toolbarCollapsed) {
            toolbarHost.animate().alpha(0f).translationY(dp(10).toFloat()).setDuration(140).withEndAction {
                toolbarHost.visibility = View.GONE
                toolbarHost.alpha = 1f
                toolbarHost.translationY = 0f
            }.start()
        } else {
            toolbarHost.visibility = View.VISIBLE
            toolbarHost.alpha = 0f
            toolbarHost.translationY = dp(10).toFloat()
            toolbarHost.animate().alpha(1f).translationY(0f).setDuration(220)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
        }
    }

    private fun populate() {
        restoring = true
        titleField.setText(current.title)
        bodyField.setText(current.body)
        restoring = false
        richBanner.visibility = if (current.format == Note.FORMAT_RICH) View.VISIBLE else View.GONE
        installMarkdownHighlight()
        refreshAttachments()
        lastSavedAt = if (current.updatedAt > 0) current.updatedAt else 0L
        dirty = false
        updateStatus()
    }

    private fun installMarkdownHighlight() {
        runCatching {
            val markwon = Markwon.create(this)
            val editor = MarkwonEditor.create(markwon)
            bodyField.addTextChangedListener(MarkwonEditorTextWatcher.withProcess(editor))
        }
    }

    // ------------------------------------------------------------ text helpers

    private fun textNow(): String = bodyField.text?.toString().orEmpty()

    private fun cursorPos(): Int {
        val s = bodyField.selectionStart
        return if (s < 0) textNow().length else s.coerceIn(0, textNow().length)
    }

    private fun selection(): Pair<Int, Int> {
        val len = textNow().length
        val a = bodyField.selectionStart.coerceIn(0, len)
        val b = bodyField.selectionEnd.coerceIn(0, len)
        return if (a <= b) a to b else b to a
    }

    private fun applyOp(op: MarkdownActions.EditOp) {
        val cur = textNow()
        pushUndo(Snapshot(cur, cursorPos(), cursorPos()))
        restoring = true
        bodyField.setText(op.text)
        val len = op.text.length
        val a = op.selStart.coerceIn(0, len)
        val b = op.selEnd.coerceIn(0, len)
        bodyField.setSelection(a, b)
        restoring = false
        markDirty()
        updateStatus()
    }

    private fun insertTextAtCursor(s: String) {
        val cur = textNow()
        val (a, b) = selection()
        applyOp(MarkdownActions.replaceRange(cur, a, b, s))
    }

    private fun insertBlock(md: String) {
        val cur = textNow()
        val (a, b) = selection()
        val before = cur.substring(0, a)
        val after = cur.substring(b)
        // 块级内容前后必须留出空行：否则紧跟的公式/文字会被 GFM 解析成表格的下一行
        val prefix = when {
            before.isEmpty() -> ""
            before.endsWith("\n\n") || before.endsWith("\r\n\r\n") -> ""
            before.endsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val suffix = when {
            after.isEmpty() -> "\n"
            after.startsWith("\n\n") -> ""
            after.startsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val insert = prefix + md + suffix
        val newText = before + insert + after
        val pos = a + insert.length
        applyOp(MarkdownActions.EditOp(newText, pos, pos))
    }

    private fun heading(level: Int) {
        val cur = textNow()
        val (a, b) = selection()
        applyOp(MarkdownActions.toggleHeading(cur, a, b, level))
    }

    private fun wrapSelection(kind: String) {
        val cur = textNow()
        val (a, b) = selection()
        val op = when (kind) {
            "bold" -> MarkdownActions.wrapBold(cur, a, b)
            "italic" -> MarkdownActions.wrapItalic(cur, a, b)
            "strike" -> MarkdownActions.wrapStrike(cur, a, b)
            else -> MarkdownActions.wrapInlineCode(cur, a, b)
        }
        applyOp(op)
    }

    private fun toggleLinePrefix(prefix: String) {
        val cur = textNow()
        val pos = cursorPos()
        val st = MarkdownActions.lineStart(cur, pos)
        val en = MarkdownActions.lineEnd(cur, pos)
        val line = cur.substring(st, en)
        val op = if (line.startsWith(prefix)) {
            val newText = cur.substring(0, st) + line.substring(prefix.length) + cur.substring(en)
            val np = (pos - prefix.length).coerceAtLeast(st)
            MarkdownActions.EditOp(newText, np, np)
        } else {
            val newText = cur.substring(0, st) + prefix + line + cur.substring(en)
            val np = pos + prefix.length
            MarkdownActions.EditOp(newText, np, np)
        }
        applyOp(op)
    }

    private fun insertLink() {
        val cur = textNow()
        val (a, b) = selection()
        val label = if (b > a) cur.substring(a, b) else "链接文字"
        val url = "https://"
        val inserted = "[$label]($url)"
        val newText = cur.substring(0, a) + inserted + cur.substring(b)
        val urlStart = a + 1 + label.length + 2
        applyOp(MarkdownActions.EditOp(newText, urlStart, urlStart + url.length))
    }

    private fun openCodeSheet() {
        val cur = textNow()
        val fence = MarkdownActions.findCodeFenceAt(cur, cursorPos())
        val posAtOpen = cursorPos()
        CodeBlockEditSheet.show(this, fence) { replacement ->
            val nowText = textNow()
            val f = MarkdownActions.findCodeFenceAt(nowText, posAtOpen)
            if (f != null) {
                applyOp(MarkdownActions.replaceRange(nowText, f.fullStart, f.fullEnd, replacement))
            } else {
                insertBlock(replacement)
            }
        }
    }

    /** 工具栏「表格」：光标在已有 GFM 表格内 → 回填编辑并替换；否则插入新表。 */
    private fun openTableSheet() {
        val pos = cursorPos()
        val existing = MarkdownActions.findTableAt(textNow(), pos)
        TableEditSheet.show(this, existing) { md ->
            val now = textNow()
            if (existing != null) {
                val t = MarkdownActions.findTableAt(now, pos) ?: existing
                val updated = MarkdownActions.replaceTableRange(now, t, md)
                val cursor = (t.fullStart + md.length).coerceIn(0, updated.length)
                applyOp(MarkdownActions.EditOp(updated, cursor, cursor))
                toast("已更新表格")
            } else {
                insertBlock(md)
            }
        }
    }

    private fun addTableFromPreview() {
        TableEditSheet.show(this) { md -> appendBlockAtEnd(md) }
    }

    /** 把块级 Markdown（表格 / 公式 / 代码块）追加到正文末尾；预览模式下即时重新渲染。 */
    private fun appendBlockAtEnd(md: String) {
        val cur = textNow()
        val newText = if (cur.isBlank()) "$md\n" else cur.trimEnd() + "\n\n" + md + "\n"
        val pos = newText.length
        applyOp(MarkdownActions.EditOp(newText, pos, pos))
        saveSilently()
        if (previewMode) previewView.render(markdownForRender())
    }

    /**
     * 查看模式下表格被编辑：按序号把新的 GFM 表格回写到 Markdown 源（不重新加载 WebView，避免打断输入）。
     */
    private fun handlePreviewTableUpdate(index: Int, tableMd: String) {
        val cur = textNow()
        val updated = MarkdownActions.replaceNthTable(cur, index, tableMd) ?: return
        if (updated == cur) return
        val (a, b) = selection()
        pushUndo(Snapshot(cur, a, b))
        restoring = true
        bodyField.setText(updated)
        restoring = false
        markDirty()
        updateStatus()
    }

    private fun openInsertPanel() {
        InsertPanel.show(
            this,
            onText = { insertTextAtCursor(it) },
            onSticker = { key, name ->
                insertTextAtCursor(MarkdownActions.stickerMarkdown(key, name))
            },
            onImportSticker = { pickSticker.launch("image/*") },
        )
    }

    // ------------------------------------------------------------ undo / redo / snapshots

    private fun pushUndo(snap: Snapshot) {
        val last = undoStack.peekLast()
        if (last != null && last.text == snap.text) return
        undoStack.addLast(snap)
        if (undoStack.size > 80) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun scheduleTypingSnapshot() {
        typingSnapshot?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            val cur = textNow()
            val (a, b) = selection()
            pushUndo(Snapshot(cur, a, b))
        }
        typingSnapshot = r
        handler.postDelayed(r, 450)
    }

    private fun restoreSnapshot(snap: Snapshot) {
        restoring = true
        bodyField.setText(snap.text)
        val len = snap.text.length
        bodyField.setSelection(snap.start.coerceIn(0, len), snap.end.coerceIn(0, len))
        restoring = false
        markDirty()
        updateStatus()
    }

    private fun undo() {
        val prev = undoStack.pollLast()
        if (prev == null) {
            toast("没有可撤销的操作")
            return
        }
        redoStack.addLast(Snapshot(textNow(), selection().first, selection().second))
        restoreSnapshot(prev)
    }

    private fun redo() {
        val next = redoStack.pollLast()
        if (next == null) {
            toast("没有可重做的操作")
            return
        }
        undoStack.addLast(Snapshot(textNow(), selection().first, selection().second))
        restoreSnapshot(next)
    }

    // ------------------------------------------------------------ save

    private fun markDirty() {
        dirty = true
        updateStatus()
        handler.removeCallbacks(autoSave)
        if (settings().autoSave) handler.postDelayed(autoSave, 1000)
    }

    private fun updateStatus() {
        val body = textNow()
        val words = MarkdownActions.wordCount(body)
        statusLabel.text = when {
            dirty -> "未保存 · $words 字"
            lastSavedAt > 0 -> "已保存 ${Formats.timeHm(lastSavedAt)}"
            else -> "已保存"
        }
    }

    private fun sameContent(a: Note, b: Note): Boolean =
        a.title == b.title && a.body == b.body && a.folderId == b.folderId && a.attachments == b.attachments && a.format == b.format

    private fun saveSilently(auto: Boolean = false): Boolean {
        val title = titleField.text?.toString().orEmpty().trim()
        val body = textNow()
        val atts = attachments.toList()
        val hasContent = title.isNotEmpty() || body.isNotEmpty() || atts.isNotEmpty()
        if (noteId == null && !hasContent) {
            dirty = false
            handler.removeCallbacks(autoSave)
            updateStatus()
            return false
        }
        val now = System.currentTimeMillis()
        val base = current
        val candidate = base.copy(title = title, body = body, folderId = folderId, attachments = atts)
        val changed = !sameContent(base, candidate)
        val next = if (changed) candidate.copy(updatedAt = now) else candidate
        if (changed || noteId == null) {
            repo().upsertNote(next)
            current = next
            noteId = next.id
            lastSavedAt = now
        } else if (lastSavedAt == 0L) {
            lastSavedAt = now
        }
        dirty = false
        handler.removeCallbacks(autoSave)
        updateStatus()
        if (auto) showSaveBadge("已自动保存 ${Formats.timeHm(lastSavedAt)}", subtle = true)
        return true
    }

    private fun manualSave() {
        val ok = saveSilently()
        if (ok) {
            showSaveBadge("已保存 ${Formats.timeHm(lastSavedAt)}", subtle = false)
            WeilianMotion.pressBounce(saveBtn)
        } else {
            toast("还没有内容可以保存")
        }
    }

    private var badgeHide: Runnable? = null

    /** 顶部浮动保存提示：自动保存用轻量描边胶囊，手动保存用主色胶囊，滑入后自动淡出。 */
    private fun showSaveBadge(text: String, subtle: Boolean) {
        if (!::saveBadge.isInitialized) return
        val p = palette()
        badgeHide?.let { handler.removeCallbacks(it) }
        saveBadge.animate().cancel()
        saveBadge.text = text
        saveBadge.background = if (subtle) roundedBg(p.surface, 18f, p.outline, 1) else roundedBg(p.primaryContainer, 18f, p.primary, 1)
        saveBadge.setTextColor(if (subtle) p.onSurface else p.onPrimaryContainer)
        saveBadge.visibility = View.VISIBLE
        saveBadge.alpha = 0f
        saveBadge.translationY = -dp(10).toFloat()
        saveBadge.animate().alpha(1f).translationY(0f).setDuration(200)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
        val hide = Runnable {
            saveBadge.animate().alpha(0f).translationY(-dp(8).toFloat()).setDuration(260).withEndAction {
                saveBadge.visibility = View.GONE
                saveBadge.translationY = 0f
            }.start()
        }
        badgeHide = hide
        handler.postDelayed(hide, if (subtle) 1400 else 1700)
    }

    // ------------------------------------------------------------ preview / pdf

    private fun markdownForRender(): String {
        val body = textNow()
        return if (current.format == Note.FORMAT_RICH) {
            MarkdownActions.fromRichNote(current.copy(body = body, boldRanges = current.boldRanges, alignments = current.alignments))
        } else body
    }

    private fun metaForHtml(): List<PreviewHtml.HeaderMeta> {
        val book = repo().book()
        val list = mutableListOf<PreviewHtml.HeaderMeta>()
        list.add(PreviewHtml.HeaderMeta(book.folderName(folderId)))
        list.add(PreviewHtml.HeaderMeta(if (current.format == Note.FORMAT_RICH) "富文本" else "Markdown", true))
        list.add(PreviewHtml.HeaderMeta(Formats.dateTime(if (current.updatedAt > 0) current.updatedAt else System.currentTimeMillis())))
        if (attachments.isNotEmpty()) list.add(PreviewHtml.HeaderMeta("附件 ${attachments.size}"))
        return list
    }

    private fun buildHtml(mode: String = "app"): String {
        val title = titleField.text?.toString().orEmpty().trim()
        val displayTitle = if (title.isNotEmpty()) title else if (textNow().isNotBlank()) MarkdownActions.plainFirstLine(textNow()).ifBlank { "未命名笔记" } else "未命名笔记"
        return PreviewHtml.document(
            palette(), settings().fontScale, displayTitle, markdownForRender(), attachments.toList(), metaForHtml(), mode,
        )
    }

    private fun setPreview(on: Boolean) {
        if (previewMode == on) return
        previewMode = on
        val p = palette()
        selLine = -1
        selText = ""
        showPreviewSelBar(false)
        selHint.visibility = View.GONE
        editScroll.visibility = if (on) View.GONE else View.VISIBLE
        toolbarArea.visibility = if (on) View.GONE else View.VISIBLE
        previewBar.visibility = if (on) View.VISIBLE else View.GONE
        previewView.visibility = if (on) View.VISIBLE else View.GONE
        if (!on) {
            toolbarHost.animate().cancel()
            toolbarHost.visibility = if (toolbarCollapsed) View.GONE else View.VISIBLE
            toolbarHost.alpha = 1f
            toolbarHost.translationY = 0f
        }
        updateSegments(p)
        if (on) {
            if (dirty) saveSilently()
            previewView.loadDocument(buildHtml())
        }
    }

    private fun exportPdfNow() {
        if (dirty) saveSilently()
        pendingPdfTitle = current.displayTitle()
        createPdf.launch(MarkdownExporter.fileName(current.displayTitle(), "pdf"))
    }

    // ------------------------------------------------------------ 查看模式：选中文字 → 标题 / 加粗 / 斜体 / 删除线

    private val selPoll = object : Runnable {
        override fun run() {
            if (!previewMode && ::selHint.isInitialized) {
                val (a, b) = selection()
                val n = b - a
                if (n > 0) {
                    selHint.text = "已选中 $n 个字 · 点下方「H1 标题 / 加粗 / 斜体…」即可套用格式"
                    if (selHint.visibility != View.VISIBLE) {
                        selHint.visibility = View.VISIBLE
                        selHint.alpha = 0f
                        selHint.translationY = dp(8).toFloat()
                        selHint.animate().alpha(1f).translationY(0f).setDuration(180).start()
                    }
                } else if (selHint.visibility == View.VISIBLE) {
                    selHint.visibility = View.GONE
                    selHint.alpha = 1f
                }
            }
            handler.postDelayed(this, 350)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(selPoll)
        handler.postDelayed(selPoll, 350)
    }

    /** 一段源码块（段落）的结束行：从 start 起连续的非空、非块起始行。 */
    private fun blockEndLine(lines: List<String>, start: Int): Int {
        var end = start
        while (end + 1 < lines.size) {
            val next = lines[end + 1]
            if (next.isBlank()) break
            if (Regex("^\\s*(#{1,6}\\s|>|[-*+]\\s|\\d+\\.\\s|```|~~~|\\|)").containsMatchIn(next)) break
            end++
        }
        return end
    }

    /** 查看模式选区格式条的淡入 / 滑出动画。 */
    private fun showPreviewSelBar(show: Boolean) {
        if (!::previewSelBar.isInitialized) return
        previewSelBar.animate().cancel()
        if (show) {
            if (previewSelBar.visibility != View.VISIBLE) {
                previewSelBar.visibility = View.VISIBLE
                previewSelBar.alpha = 0f
                previewSelBar.translationY = dp(14).toFloat()
            }
            previewSelBar.animate().alpha(1f).translationY(0f).setDuration(180)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
        } else if (previewSelBar.visibility == View.VISIBLE) {
            previewSelBar.animate().alpha(0f).translationY(dp(10).toFloat()).setDuration(140).withEndAction {
                previewSelBar.visibility = View.GONE
                previewSelBar.alpha = 1f
                previewSelBar.translationY = 0f
            }.start()
        }
    }

    /**
     * 查看模式下对选中的文字套用格式：
     * - 标题：把选区所在段落的源码行设为 H1/H2/H3 或正文（level 0）
     * - 加粗/斜体/删除线：在源码中定位选中的纯文本并包裹标记
     * 修改后立即保存并重新渲染预览。
     */
    private fun applyPreviewFormat(action: String) {
        val cur = textNow()
        val lines = cur.split("\n")
        val line = selLine
        if (line !in lines.indices) {
            toast("请先选择一段文字")
            return
        }
        val updated: String? = when (action) {
            "h1" -> MarkdownActions.setHeadingAtLine(cur, line, 1)
            "h2" -> MarkdownActions.setHeadingAtLine(cur, line, 2)
            "h3" -> MarkdownActions.setHeadingAtLine(cur, line, 3)
            "p" -> MarkdownActions.setHeadingAtLine(cur, line, 0)
            "bold" -> MarkdownActions.wrapTextInLines(cur, line, blockEndLine(lines, line), selText, "**", "**")
            "italic" -> MarkdownActions.wrapTextInLines(cur, line, blockEndLine(lines, line), selText, "*", "*")
            "strike" -> MarkdownActions.wrapTextInLines(cur, line, blockEndLine(lines, line), selText, "~~", "~~")
            else -> null
        }
        if (updated == null) {
            toast("所选文字跨过了已有格式边界，已切到「编辑」模式，你可以直接手动调整")
            setPreview(false)
            return
        }
        val (a, b) = selection()
        pushUndo(Snapshot(cur, a, b))
        restoring = true
        bodyField.setText(updated)
        restoring = false
        selLine = -1
        selText = ""
        showPreviewSelBar(false)
        markDirty()
        saveSilently()
        previewView.render(markdownForRender())
        toast("已套用格式")
    }

    private fun exportMarkdownNow() {
        if (dirty) saveSilently()
        val md = if (current.format == Note.FORMAT_RICH) MarkdownActions.fromRichNote(current.copy(body = textNow())) else textNow()
        pendingMdExport = md
        createMd.launch(MarkdownExporter.fileName(current.displayTitle(), "md"))
    }

    // ------------------------------------------------------------ attachments

    private fun kindStyle(kind: String, p: Palette): Pair<Int, Int> = when (kind) {
        "pdf" -> 0xFFFDE8EA.toInt() to 0xFFC0394E.toInt()
        "doc" -> 0xFFE8EEFF.toInt() to 0xFF3F5FBF.toInt()
        "sheet" -> 0xFFE2F6EE.toInt() to 0xFF1F8E70.toInt()
        "slide" -> 0xFFFFEFE0.toInt() to 0xFFC2711C.toInt()
        "image" -> p.primaryContainer to p.primary
        "audio" -> 0xFFEFEBFF.toInt() to 0xFF6A57E0.toInt()
        "video" -> 0xFFE6F1FF.toInt() to 0xFF3D7BC4.toInt()
        "archive" -> 0xFFFFF6D9.toInt() to 0xFFA77A15.toInt()
        "code" -> 0xFFEFEBFF.toInt() to 0xFF6A57E0.toInt()
        "text" -> p.containerHigh to p.onSurfaceVariant
        else -> p.primaryContainer to p.onPrimaryContainer
    }

    private fun refreshAttachments() {
        if (!::attachmentsBox.isInitialized) return
        val p = palette()
        attachmentsBox.removeAllViews()
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(labelUi("附件", 12.5f, p.onSurfaceVariant, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(Panels.smallButton(this, "＋ 添加附件", p) { openAttachments.launch(arrayOf("*/*")) })
        attachmentsBox.addView(header)
        if (attachments.isEmpty()) {
            attachmentsBox.addView(labelUi("支持任意类型文件，单个不超过 100MB；附件随笔记备份、可分享", 11.5f, p.onSurfaceVariant).apply {
                setPadding(0, dp(8), 0, 0)
            })
            return
        }
        for (att in attachments) {
            val kind = AttachmentStore.kindOf(att.mime, att.name)
            val (bg, fg) = kindStyle(kind, p)
            val label = when (kind) {
                "pdf" -> "PDF"; "doc" -> "DOC"; "sheet" -> "XLS"; "slide" -> "PPT"
                "image" -> "IMG"; "audio" -> "AUD"; "video" -> "VID"; "archive" -> "ZIP"
                "code" -> "CODE"; "text" -> "TXT"; else -> "FILE"
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(9), dp(6), dp(9))
                background = rippleBg(p.surfaceVariant, 14f, if (p.isNight) 0x22FFFFFF else 0x12000000)
                isClickable = true
                setOnClickListener { FileOpener.openAttachment(this@EditorActivity, repo(), att) }
            }
            row.addView(labelUi(label, 10f, fg, true).apply {
                gravity = Gravity.CENTER
                background = roundedBg(bg, 10f)
            }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(10) })
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(labelUi(att.name, 13.5f, p.onSurface, true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            texts.addView(labelUi("${AttachmentStore.formatSize(att.size)} · ${Formats.timeHm(att.addedAt)}", 11f, p.onSurfaceVariant).apply {
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val more = iconUi(R.drawable.ic_more, 18, p.onSurfaceVariant).apply {
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setOnClickListener { showAttachmentMenu(att) }
            }
            row.addView(more, LinearLayout.LayoutParams(dp(36), dp(36)))
            attachmentsBox.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
        }
    }

    private fun addAttachments(uris: List<Uri>) {
        var added = 0
        val tooLarge = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (uri in uris) {
            when (val r = AttachmentStore.add(this, repo(), uri)) {
                is AttachmentStore.Outcome.Added -> {
                    attachments.add(r.attachment)
                    added++
                }
                is AttachmentStore.Outcome.TooLarge -> tooLarge.add(r.name)
                is AttachmentStore.Outcome.Failed -> failed.add(r.name)
            }
        }
        if (added > 0) {
            markDirty()
            refreshAttachments()
            saveSilently()
        }
        val sb = StringBuilder()
        if (added > 0) sb.append("已添加 $added 个附件")
        if (tooLarge.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append("；")
            sb.append(tooLarge.size).append(" 个超过 100MB 已跳过")
        }
        if (failed.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append("；")
            sb.append(failed.size).append(" 个读取失败")
        }
        if (sb.isNotEmpty()) toast(sb.toString())
    }

    private fun showAttachmentMenu(att: Attachment) {
        val items = listOf(
            WeilianDialogs.SheetItem(title = "打开", subtitle = AttachmentStore.formatSize(att.size), iconRes = R.drawable.ic_open_external, onClick = {
                FileOpener.openAttachment(this, repo(), att)
            }),
            WeilianDialogs.SheetItem(title = "插入附件引用到正文", subtitle = "[📎 ${att.name}](attachment:${att.id})", iconRes = R.drawable.ic_link, onClick = {
                insertTextAtCursor(MarkdownActions.attachmentLink(att.name, att.id) + " ")
            }),
            WeilianDialogs.SheetItem(title = "重命名", subtitle = "只改显示名称，不改文件名", iconRes = R.drawable.ic_edit, onClick = {
                WeilianDialogs.prompt(this, "重命名附件", "显示名称", att.name) { name ->
                    val index = attachments.indexOfFirst { it.id == att.id }
                    if (index >= 0) {
                        attachments[index] = att.copy(name = name.trim())
                        markDirty()
                        refreshAttachments()
                    }
                }
            }),
            WeilianDialogs.SheetItem(title = "分享", subtitle = "发送给其他应用", iconRes = R.drawable.ic_share, onClick = {
                FileOpener.shareAttachment(this, repo(), att)
            }),
            WeilianDialogs.SheetItem(title = "从笔记移除", subtitle = "同时删除本机保存的附件文件", iconRes = R.drawable.ic_trash, danger = true, onClick = {
                WeilianDialogs.confirm(this, "移除附件", "确定从这条笔记移除「${att.name}」吗？附件文件也会被删除。", "移除", danger = true) {
                    attachments.removeAll { it.id == att.id }
                    AttachmentStore.delete(repo(), att)
                    markDirty()
                    refreshAttachments()
                    saveSilently()
                }
            }),
        )
        WeilianDialogs.showSheet(this, att.name, "附件操作", items)
    }

    private fun openAttachmentById(id: String) {
        val att = attachments.firstOrNull { it.id == id } ?: repo().findAttachment(id)?.first ?: return
        FileOpener.openAttachment(this, repo(), att)
    }

    // ------------------------------------------------------------ image / sticker picking

    private fun decodeSampled(uri: Uri, maxEdge: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxEdge) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Exception) {
            null
        }
    }

    private fun handlePickedImage(uri: Uri) {
        val bmp = decodeSampled(uri, 1600)
        if (bmp == null) {
            toast("图片读取失败")
            return
        }
        val name = "img_${UUID.randomUUID().toString().replace("-", "").take(10)}.jpg"
        runCatching {
            FileOutputStream(File(repo().imagesDir, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        }.onFailure {
            bmp.recycle()
            toast("图片保存失败")
            return
        }
        bmp.recycle()
        insertBlock(MarkdownActions.imageMarkdown(name, "图片"))
        toast("已插入图片")
    }

    private fun handlePickedSticker(uri: Uri) {
        val bmp = decodeSampled(uri, 512)
        if (bmp == null) {
            toast("图片读取失败")
            return
        }
        val name = StickerStore.saveUserSticker(repo(), bmp)
        bmp.recycle()
        if (name != null) toast("已导入贴纸，重新打开贴纸面板即可使用") else toast("贴纸保存失败")
    }

    // ------------------------------------------------------------ enter key

    private fun handleEnterKey(): Boolean {
        return when (settings().enterKeyAction) {
            1 -> {
                hideKeyboard()
                true
            }
            2 -> {
                saveSilently()
                toast("已保存")
                finishWithSlide()
                true
            }
            else -> false
        }
    }

    private fun hideKeyboard() {
        runCatching {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(bodyField.windowToken, 0)
        }
    }

    // ------------------------------------------------------------ more menu

    private fun showMoreMenu() {
        val items = mutableListOf(
            WeilianDialogs.SheetItem(title = "选择文件夹", subtitle = "当前：${repo().book().folderName(folderId)}", iconRes = R.drawable.ic_folder, onClick = { chooseFolder() }),
            WeilianDialogs.SheetItem(title = "回车键行为", subtitle = Settings.ENTER_NAMES[settings().enterKeyAction.coerceIn(0, 2)], iconRes = R.drawable.ic_edit, onClick = { chooseEnterKey() }),
            WeilianDialogs.SheetItem(title = "字数统计", subtitle = "字数（不含空白）· 行数 · 图片 · 附件", iconRes = R.drawable.ic_note, onClick = { showStats() }),
            WeilianDialogs.SheetItem(title = "导出 Markdown", subtitle = ".md 文件（原文）", iconRes = R.drawable.ic_export, onClick = { exportMarkdownNow() }),
            WeilianDialogs.SheetItem(title = "导出 PDF", subtitle = "系统打印 → 保存为 PDF", iconRes = R.drawable.ic_export, onClick = { exportPdfNow() }),
        )
        if (current.format == Note.FORMAT_RICH) {
            items.add(WeilianDialogs.SheetItem(title = "转换为 Markdown", subtitle = "粗体区间 → **标记**（会先保存原稿）", iconRes = R.drawable.ic_code, onClick = { convertRichToMarkdown() }))
        }
        items.add(WeilianDialogs.SheetItem(title = "移到回收站", subtitle = "30 天内可以恢复", iconRes = R.drawable.ic_trash, danger = true, onClick = { confirmTrash() }))
        WeilianDialogs.showSheet(this, "更多", current.displayTitle(), items)
    }

    private fun chooseFolder() {
        val book = repo().book()
        val items = mutableListOf(
            WeilianDialogs.SheetItem(title = "未分类", selected = folderId == null, onClick = {
                folderId = null
                markDirty()
                saveSilently()
                toast("已移到「未分类」")
            }),
        )
        for (f in book.folders) {
            items.add(WeilianDialogs.SheetItem(title = f.name, selected = folderId == f.id, onClick = {
                folderId = f.id
                markDirty()
                saveSilently()
                toast("已移到「${f.name}」")
            }))
        }
        WeilianDialogs.showSheet(this, "选择文件夹", "这条笔记属于…", items)
    }

    private fun chooseEnterKey() {
        val cur = settings().enterKeyAction
        val subs = listOf("按回车直接换行，写 Markdown 最常用", "按回车收起软键盘", "按回车保存并返回列表")
        val items = Settings.ENTER_NAMES.mapIndexed { i, name ->
            WeilianDialogs.SheetItem(title = name, subtitle = subs[i], selected = cur == i, onClick = {
                repo().updateSettings { it.copy(enterKeyAction = i) }
                toast("回车键行为已更新")
            })
        }
        WeilianDialogs.showSheet(this, "回车键行为", "物理键盘 / 部分输入法生效", items)
    }

    private fun showStats() {
        val body = textNow()
        val created = if (current.createdAt > 0) Formats.dateTime(current.createdAt) else "还没保存"
        val updated = if (current.updatedAt > 0) Formats.dateTime(current.updatedAt) else "还没保存"
        val msg = "字数（不含空白）：${MarkdownActions.wordCount(body)} 字\n" +
            "行数：${MarkdownActions.lineCount(body)} 行\n" +
            "图片：${MarkdownActions.imageCount(body)} 张\n" +
            "附件：${attachments.size} 个\n" +
            "创建：$created\n更新：$updated"
        WeilianDialogs.message(this, "字数统计", msg, "好")
    }

    private fun convertRichToMarkdown() {
        if (current.format != Note.FORMAT_RICH) return
        WeilianDialogs.confirm(this, "转换为 Markdown", "旧版富文本的粗体区间会转为 **标记**；段落对齐与图片宽度设置会降级（图片仍保留）。转换前会先保存当前内容。", "转换", onConfirm = {
            saveSilently()
            val body = textNow()
            val md = MarkdownActions.fromRichNote(current.copy(body = body))
            restoring = true
            bodyField.setText(md)
            restoring = false
            current = current.copy(format = Note.FORMAT_MD, body = md, boldRanges = emptyList(), alignments = emptyMap())
            richBanner.visibility = View.GONE
            markDirty()
            saveSilently()
            toast("已转换为 Markdown")
        })
    }

    private fun confirmTrash() {
        WeilianDialogs.confirm(this, "移到回收站", "「${current.displayTitle()}」将移到回收站，30 天内可以恢复。", "移到回收站", danger = true, onConfirm = {
            saveSilently()
            val n = repo().note(noteId ?: "") ?: current
            repo().upsertNote(n.copy(deletedAt = System.currentTimeMillis()))
            dirty = false
            handler.removeCallbacks(autoSave)
            finishWithSlide()
        })
    }

    // ------------------------------------------------------------ lifecycle

    private fun handleBack() {
        if (previewMode) {
            setPreview(false)
            return
        }
        saveSilently()
        finishWithSlide()
    }

    private fun finishWithSlide() {
        finish()
        slideOut()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        handleBack()
    }

    override fun onPause() {
        handler.removeCallbacks(selPoll)
        saveSilently()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::previewView.isInitialized) previewView.destroyQuietly()
        super.onDestroy()
    }
}
