package com.manyi.pinknotepro

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import com.manyi.pinknotepro.data.StickerStore
import com.manyi.pinknotepro.export.MarkdownExporter
import com.manyi.pinknotepro.export.PdfExporter
import com.manyi.pinknotepro.preview.MarkdownPreviewView
import com.manyi.pinknotepro.preview.PreviewHtml
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.design.WeilianDialogs
import com.manyi.pinknotepro.ui.design.WeilianMotion
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.design.rippleBg
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.labelUi
import com.manyi.pinknotepro.ui.sheets.CodeBlockEditSheet
import com.manyi.pinknotepro.ui.sheets.FormulaEditSheet
import com.manyi.pinknotepro.ui.sheets.InsertPanel
import com.manyi.pinknotepro.ui.sheets.Panels
import com.manyi.pinknotepro.ui.sheets.TableEditSheet
import com.manyi.pinknotepro.util.FileOpener
import com.manyi.pinknotepro.util.Formats
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque
import java.util.UUID

/**
 * 笔记页（v1.1.0）：删除源码编辑模式，进入即「所见即所得预览」。
 * - 预览内直接编辑正文（段落 / 标题 / 列表 / 引用 / 任务列表 / 表格）；公式块、代码块点按弹层编辑
 * - 顶栏「预览 | 源码」一键切换：源码为只读等宽高亮，由当前富文本内容自动生成
 * - 自动保存 1 秒；保存提示徽标；标题栏独立，正文 H1 不再重复显示；标题为空时自动识别首个 H1 / 首行
 */
class EditorActivity : PinkBaseActivity() {

    companion object {
        const val EXTRA_NOTE_ID = "note_id"
        const val EXTRA_FOLDER_ID = "folder_id"
    }

    private lateinit var root: FrameLayout
    private lateinit var titleField: AppCompatEditText
    private lateinit var previewView: MarkdownPreviewView
    private lateinit var sourceContainer: LinearLayout
    private lateinit var sourceView: TextView
    private lateinit var toolbarHost: HorizontalScrollView
    private lateinit var toolbarArea: LinearLayout
    private lateinit var toolbarToggle: TextView
    private var toolbarCollapsed = false
    private lateinit var previewSelBar: HorizontalScrollView
    private lateinit var saveBadge: TextView
    private lateinit var attachmentsBox: LinearLayout
    private lateinit var statusLabel: TextView
    private lateinit var previewChip: TextView
    private lateinit var sourceChip: TextView
    private lateinit var saveBtn: MaterialButton

    private var noteId: String? = null
    private var lastSavedAt: Long = 0L
    private var folderId: String? = null
    private var current: Note = Note()
    private val attachments = mutableListOf<Attachment>()
    private var dirty = false
    private var sourceMode = false
    private var pageReady = false
    private var restoring = false
    private var lastRenderedMd = ""
    private var loadedMd = ""
    private var bodyText: String = ""

    private val handler = Handler(Looper.getMainLooper())
    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var undoBurstOpen = false
    private var pendingUndoText: String? = null
    private val undoCommit = Runnable {
        if (undoBurstOpen) {
            undoBurstOpen = false
            val t = pendingUndoText
            pendingUndoText = null
            if (t != null && t != bodyText) pushUndo(t)
        }
    }
    private val autoSave = Runnable { if (dirty && settings().autoSave) saveSilently(auto = true) }

    private var pendingMdExport: String? = null
    private var pendingPdfTitle: String? = null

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

        // 顶栏：返回｜状态｜预览/源码｜保存｜更多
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
            setPadding(dp(2), 0, 0, 0)
        }
        topBar.addView(statusLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        previewChip = segmentedLabel("预览") { setSourceMode(false) }
        sourceChip = segmentedLabel("源码") { setSourceMode(true) }
        topBar.addView(previewChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) })
        topBar.addView(sourceChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        saveBtn = primaryButton("保存")
        saveBtn.setOnClickListener { manualSave() }
        topBar.addView(saveBtn)
        val more = iconButton(R.drawable.ic_more, R.color.weilian_on_surface_variant, background = false)
        more.setOnClickListener { showMoreMenu() }
        topBar.addView(more)
        column.addView(topBar)

        // 标题（独立于正文；为空的初始状态自动识别首个 H1 / 首行）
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
                override fun afterTextChanged(s: Editable?) {
                    if (restoring) return
                    markDirty()
                    updateTitleHint()
                }
            })
        }
        column.addView(titleField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val divider = View(this).apply { setBackgroundColor(p.outline) }
        column.addView(divider, LinearLayout.LayoutParams(dp(36), dp(1)).apply {
            marginStart = dp(16)
            topMargin = dp(2)
            bottomMargin = dp(4)
        })

        // 内容区：可直接编辑的预览 WebView + 只读源码视图
        val contentFrame = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        previewView = MarkdownPreviewView(this).apply {
            setBackgroundColor(p.background)
            onOpenAttachment = { id -> openAttachmentById(id) }
            onExternalLink = { url -> FileOpener.openUrl(this@EditorActivity, url) }
            onSelection = { _, text ->
                if (!sourceMode) showPreviewSelBar(text.isNotBlank())
            }
            onContentChange = { md -> handleContentChange(md) }
            onEditAtomic = { kind, payload, uid -> handleEditAtomic(kind, payload, uid) }
            onNotice = { msg -> toast(msg) }
            onReady = {
                pageReady = true
                if (loadedMd != bodyText) {
                    loadedMd = bodyText
                    previewView.render(bodyText)
                }
                lastRenderedMd = bodyText
                if (sourceMode) previewView.visibility = View.GONE
            }
        }
        contentFrame.addView(previewView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        sourceContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.surface)
            visibility = View.GONE
        }
        val sourceHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(10), dp(6))
        }
        sourceHead.addView(labelUi("自动识别的 Markdown 源码 · 只读", 11.5f, p.onSurfaceVariant).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        sourceHead.addView(Panels.smallButton(this, "复制源码", p) { copySource() })
        sourceContainer.addView(sourceHead)
        val sourceScroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        sourceView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 13.5f
            setTextColor(p.onSurface)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(dp(14), dp(10), dp(14), dp(28))
            setTextIsSelectable(true)
            includeFontPadding = false
            setHorizontallyScrolling(false)
        }
        sourceScroll.addView(sourceView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        sourceContainer.addView(sourceScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        contentFrame.addView(sourceContainer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        column.addView(contentFrame)

        // 预览内选中文字后浮现的格式条
        previewSelBar = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(10), dp(4), dp(10), dp(4))
            visibility = View.GONE
        }
        val selRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        for ((label, kind, arg) in listOf(
            Triple("H1 标题", "heading", "1"), Triple("H2 副标题", "heading", "2"), Triple("H3 小标题", "heading", "3"),
            Triple("正文", "heading", "0"), Triple("加粗", "inline", "bold"), Triple("斜体", "inline", "italic"),
            Triple("删除线", "inline", "strike"), Triple("行内代码", "inline", "code"),
        )) {
            val b = Panels.smallButton(this, label, p, primary = (arg == "bold" || arg == "1")) {
                showPreviewSelBar(false)
                runCommand(kind, arg)
            }
            selRow.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        previewSelBar.addView(selRow)
        column.addView(previewSelBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // 统一编辑工具条：左侧固定「隐藏/展开工具」按钮，右侧横向滚动
        buildToolbar(p)
        toolbarArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(6))
            setBackgroundColor(p.surface)
        }
        toolbarToggle = Panels.smallButton(this, "隐藏工具 ▾", p) { toggleToolbar() }
        toolbarArea.addView(toolbarToggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        toolbarArea.addView(toolbarHost, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(toolbarArea)
        updateSegments(p)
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
        previewChip.background = if (!sourceMode) roundedBg(p.primary, 12f, p.primary, 1) else roundedBg(p.surface, 12f, p.outline, 1)
        previewChip.setTextColor(if (!sourceMode) p.onPrimary else p.onSurfaceVariant)
        sourceChip.background = if (sourceMode) roundedBg(p.primary, 12f, p.primary, 1) else roundedBg(p.surface, 12f, p.outline, 1)
        sourceChip.setTextColor(if (sourceMode) p.onPrimary else p.onSurfaceVariant)
    }

    private fun buildToolbar(p: Palette) {
        toolbarHost = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, 0, dp(8), 0)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // 固定顺序六组：标题 → 字形 → 段落 → 块级 → 媒体 → 历史，全部直接作用于预览当前块 / 选区
        val groups: List<List<Pair<String, () -> Unit>>> = listOf(
            listOf("H1 标题" to { runCommand("heading", "1") }, "H2 副标题" to { runCommand("heading", "2") }, "H3 小标题" to { runCommand("heading", "3") }, "正文" to { runCommand("heading", "0") }),
            listOf("加粗" to { runCommand("inline", "bold") }, "斜体" to { runCommand("inline", "italic") }, "删除线" to { runCommand("inline", "strike") }, "行内代码" to { runCommand("inline", "code") }),
            listOf("引用" to { runCommand("block", "quote") }, "无序列表" to { runCommand("block", "ul") }, "有序列表" to { runCommand("block", "ol") }, "任务列表" to { runCommand("block", "task") }, "分割线" to { runCommand("block", "hr") }),
            listOf("代码块" to { openCodeSheetForInsert() }, "表格" to { openTableSheetForInsert() }, "公式" to { openFormulaSheetForInsert() }),
            listOf("链接" to { promptLink() }, "图片" to { pickImage.launch("image/*") }, "附件" to { openAttachments.launch(arrayOf("*/*")) }, "表情贴纸" to { openInsertPanel() }),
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
                row.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            }
        }
        toolbarHost.addView(row)
    }

    /** 收起 / 展开工具条，让出更多书写空间（带动画）。 */
    private fun toggleToolbar() {
        if (sourceMode || !::toolbarHost.isInitialized) return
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
        val wasRich = current.format == Note.FORMAT_RICH
        bodyText = if (wasRich) MarkdownActions.fromRichNote(current.copy(body = current.body)) else current.body
        if (wasRich) {
            // 旧版富文本笔记在打开时自动转换并保存为 Markdown，后续直接所见即所得编辑
            current = current.copy(format = Note.FORMAT_MD, body = bodyText, boldRanges = emptyList(), alignments = emptyMap())
        }
        attachments.clear()
        attachments.addAll(current.attachments)
        titleField.setText(current.title)
        restoring = false
        lastSavedAt = if (current.updatedAt > 0) current.updatedAt else 0L
        dirty = wasRich
        updateTitleHint()
        updateStatus()
        updateSourceIfVisible()
        pageReady = false
        loadedMd = bodyText
        lastRenderedMd = bodyText
        previewView.loadDocument(buildHtml())
        if (wasRich) scheduleAutoSave()
    }

    // ------------------------------------------------------------ title logic

    private fun currentTitle(): String {
        val t = titleField.text?.toString().orEmpty().trim()
        if (t.isNotEmpty()) return t
        return MarkdownActions.autoTitle(bodyText).ifBlank { "未命名笔记" }
    }

    private fun updateTitleHint() {
        if (!::titleField.isInitialized) return
        // 固定单行提示，避免自动识别文案过长把标题输入框撑成两行导致布局跳动
        titleField.hint = "标题（可留空）"
    }

    /** 标题栏为空时：正文出现 H1 就自动回填标题栏（只回填一次，已有标题/用户手填标题不会覆盖）。 */
    private fun maybeAutoFillTitle() {
        if (restoring) return
        val cur = titleField.text?.toString().orEmpty().trim()
        if (cur.isEmpty()) {
            val h1 = MarkdownActions.firstHeading(bodyText, 1)
            if (!h1.isNullOrBlank()) {
                restoring = true
                titleField.setText(h1)
                titleField.setSelection(h1.length)
                restoring = false
                dirty = true
            }
        }
        updateTitleHint()
    }

    // ------------------------------------------------------------ command bridge

    private fun runCommand(action: String, arg: String = "") {
        commitUndoBurst()
        pushUndo(bodyText)
        if (!pageReady) {
            toast("编辑器正在加载，请稍候")
            return
        }
        previewView.execCommand(action, arg)
    }

    private fun insertMarkdownAtCaret(md: String, inline: Boolean) {
        commitUndoBurst()
        pushUndo(bodyText)
        if (pageReady) {
            previewView.insertMarkdown(md, inline)
        } else {
            val newMd = when {
                inline && bodyText.isBlank() -> "$md\n"
                inline -> bodyText.trimEnd() + " $md\n"
                bodyText.isBlank() -> "$md\n"
                else -> bodyText.trimEnd() + "\n\n" + md + "\n"
            }
            applyBody(newMd, rerender = false)
        }
    }

    private fun handleContentChange(md: String) {
        if (restoring || sourceMode) return
        if (md == bodyText) return
        scheduleUndoBurst(bodyText)
        bodyText = md
        lastRenderedMd = md
        dirty = true
        updateStatus()
        updateSourceIfVisible()
        maybeAutoFillTitle()
        scheduleAutoSave()
    }

    private fun scheduleAutoSave() {
        handler.removeCallbacks(autoSave)
        if (settings().autoSave) handler.postDelayed(autoSave, 1000)
    }

    private fun applyBody(newMd: String, rerender: Boolean) {
        bodyText = newMd
        dirty = true
        updateStatus()
        updateSourceIfVisible()
        maybeAutoFillTitle()
        if (rerender && pageReady) {
            lastRenderedMd = newMd
            previewView.render(newMd)
        } else {
            lastRenderedMd = newMd
        }
        scheduleAutoSave()
    }

    private fun handleEditAtomic(kind: String, payload: String, uid: String) {
        if (uid.isBlank()) return
        if (kind == "code") {
            val idx = payload.indexOf('\n')
            val lang = if (idx >= 0) payload.substring(0, idx) else ""
            val code = if (idx >= 0) payload.substring(idx + 1) else ""
            CodeBlockEditSheet.show(this, MarkdownActions.CodeFence(lang, code, 0, 0)) { md -> replaceAtomic(uid, md) }
        } else if (kind == "math") {
            FormulaEditSheet.show(this, initialTex = payload.trim(), initialBlock = true, editing = true) { md -> replaceAtomic(uid, md) }
        }
    }

    private fun replaceAtomic(uid: String, md: String) {
        commitUndoBurst()
        pushUndo(bodyText)
        if (pageReady) previewView.replaceBlock(uid, md) else toast("编辑器正在加载，请稍候")
    }

    // ------------------------------------------------------------ toolbar sheets / link / insert

    private fun openCodeSheetForInsert() {
        CodeBlockEditSheet.show(this, null) { md -> insertMarkdownAtCaret(md, inline = false) }
    }

    private fun openTableSheetForInsert() {
        TableEditSheet.show(this) { md -> insertMarkdownAtCaret(md, inline = false) }
    }

    private fun openFormulaSheetForInsert() {
        FormulaEditSheet.show(this) { md -> insertMarkdownAtCaret(md, inline = !md.startsWith("$$\n")) }
    }

    private fun promptLink() {
        WeilianDialogs.prompt(this, "插入链接", "链接地址（https://… / mailto:…）", "https://") { input ->
            val url = input.trim()
            if (url.isEmpty()) {
                toast("链接地址不能为空")
            } else if (!url.startsWith("https://") && !url.startsWith("http://") && !url.startsWith("mailto:")) {
                toast("链接需要以 https://、http:// 或 mailto: 开头")
            } else {
                runCommand("link", url)
            }
        }
    }

    private fun openInsertPanel() {
        InsertPanel.show(
            this,
            onText = { runCommand("insertText", it) },
            onSticker = { key, name ->
                insertMarkdownAtCaret(MarkdownActions.stickerMarkdown(key, name), inline = true)
            },
            onImportSticker = { pickSticker.launch("image/*") },
        )
    }

    // ------------------------------------------------------------ undo / redo

    private fun scheduleUndoBurst(prev: String) {
        if (!undoBurstOpen) {
            pendingUndoText = prev
            undoBurstOpen = true
        }
        handler.removeCallbacks(undoCommit)
        handler.postDelayed(undoCommit, 600)
    }

    private fun commitUndoBurst() {
        handler.removeCallbacks(undoCommit)
        if (undoBurstOpen) {
            undoBurstOpen = false
            val t = pendingUndoText
            pendingUndoText = null
            if (t != null && t != bodyText) pushUndo(t)
        }
    }

    private fun pushUndo(text: String) {
        if (undoStack.peekLast() == text) return
        undoStack.addLast(text)
        if (undoStack.size > 80) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun undo() {
        commitUndoBurst()
        var prev = undoStack.pollLast()
        while (prev != null && prev == bodyText) prev = undoStack.pollLast()
        if (prev == null) {
            toast("没有可撤销的操作")
            return
        }
        redoStack.addLast(bodyText)
        bodyText = prev
        dirty = true
        updateStatus()
        updateTitleHint()
        maybeAutoFillTitle()
        showPreviewSelBar(false)
        lastRenderedMd = bodyText
        if (pageReady) previewView.render(bodyText) else loadedMd = ""
        scheduleAutoSave()
    }

    private fun redo() {
        commitUndoBurst()
        var next = redoStack.pollLast()
        while (next != null && next == bodyText) next = redoStack.pollLast()
        if (next == null) {
            toast("没有可重做的操作")
            return
        }
        undoStack.addLast(bodyText)
        bodyText = next
        dirty = true
        updateStatus()
        updateTitleHint()
        maybeAutoFillTitle()
        showPreviewSelBar(false)
        lastRenderedMd = bodyText
        if (pageReady) previewView.render(bodyText) else loadedMd = ""
        scheduleAutoSave()
    }

    // ------------------------------------------------------------ save / badge / status

    private fun markDirty() {
        dirty = true
        updateStatus()
        scheduleAutoSave()
    }

    private fun updateStatus() {
        val words = MarkdownActions.wordCount(bodyText)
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
        val body = bodyText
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
        commitUndoBurst()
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

    // ------------------------------------------------------------ source view

    private fun updateSourceView() {
        if (!::sourceView.isInitialized) return
        if (bodyText.isBlank()) {
            sourceView.text = "（还没有内容，切回预览开始书写吧…）"
            return
        }
        // 原样显示自动生成的 Markdown 源码（不经过 Markdown 渲染，保留 #、**、```、$ 等全部字符），仅做行级着色
        val p = palette()
        val src = bodyText
        val sp = SpannableString(src)
        var pos = 0
        for (line in src.split("\n")) {
            val t = line.trimStart()
            val color = when {
                t.startsWith("#") -> p.primary
                t.startsWith("```") || t.startsWith("~~~") || t.startsWith("$$") || t.startsWith("|") -> p.secondary
                t.startsWith(">") || t.startsWith("- ") || t.startsWith("* ") || t.startsWith("+ ") -> p.onSurfaceVariant
                else -> p.onSurface
            }
            val end = (pos + line.length).coerceAtMost(src.length)
            if (color != p.onSurface && end > pos) {
                sp.setSpan(ForegroundColorSpan(color), pos, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            pos += line.length + 1
        }
        sourceView.text = sp
        sourceView.setTextIsSelectable(true)
    }

    private fun updateSourceIfVisible() {
        if (sourceMode) updateSourceView()
    }

    private fun copySource() {
        runCatching {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Markdown 源码", bodyText))
            toast("已复制 Markdown 源码")
        }.onFailure { toast("复制失败") }
    }

    private fun setSourceMode(on: Boolean) {
        if (sourceMode == on) return
        sourceMode = on
        val p = palette()
        showPreviewSelBar(false)
        if (on) {
            hideKeyboard()
            updateSourceView()
            previewView.visibility = View.GONE
            sourceContainer.visibility = View.VISIBLE
            toolbarArea.visibility = View.GONE
        } else {
            sourceContainer.visibility = View.GONE
            previewView.visibility = View.VISIBLE
            toolbarArea.visibility = View.VISIBLE
            toolbarHost.animate().cancel()
            toolbarHost.visibility = if (toolbarCollapsed) View.GONE else View.VISIBLE
            toolbarHost.alpha = 1f
            toolbarHost.translationY = 0f
            if (pageReady && lastRenderedMd != bodyText) {
                lastRenderedMd = bodyText
                previewView.render(bodyText)
            }
        }
        updateSegments(p)
    }

    private fun hideKeyboard() {
        runCatching {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            val token = if (::previewView.isInitialized) previewView.windowToken else titleField.windowToken
            imm.hideSoftInputFromWindow(token, 0)
        }
    }

    // ------------------------------------------------------------ html for preview / pdf

    private fun metaForHtml(): List<PreviewHtml.HeaderMeta> {
        val book = repo().book()
        val list = mutableListOf<PreviewHtml.HeaderMeta>()
        list.add(PreviewHtml.HeaderMeta(book.folderName(folderId)))
        list.add(PreviewHtml.HeaderMeta("Markdown", true))
        list.add(PreviewHtml.HeaderMeta(Formats.dateTime(if (current.updatedAt > 0) current.updatedAt else System.currentTimeMillis())))
        if (attachments.isNotEmpty()) list.add(PreviewHtml.HeaderMeta("附件 ${attachments.size}"))
        return list
    }

    private fun buildHtml(mode: String = "app"): String {
        val editable = mode == "app"
        // 笔记页标题独立显示在顶部输入框里，预览头部不再重复渲染标题；PDF / 打印保留标题
        val headerTitle = if (editable) "" else currentTitle()
        return PreviewHtml.document(
            palette(), settings().fontScale, headerTitle, bodyText, attachments.toList(), metaForHtml(), mode, editable,
        )
    }

    private fun exportPdfNow() {
        commitUndoBurst()
        if (dirty) saveSilently()
        pendingPdfTitle = currentTitle()
        createPdf.launch(MarkdownExporter.fileName(currentTitle(), "pdf"))
    }

    private fun exportMarkdownNow() {
        commitUndoBurst()
        if (dirty) saveSilently()
        pendingMdExport = bodyText
        createMd.launch(MarkdownExporter.fileName(currentTitle(), "md"))
    }

    // ------------------------------------------------------------ selection format bar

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
        header.addView(labelUi("附件（${attachments.size}）", 12.5f, p.onSurfaceVariant, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(Panels.smallButton(this, "＋ 添加附件", p) { openAttachments.launch(arrayOf("*/*")) })
        attachmentsBox.addView(header)
        if (attachments.isEmpty()) {
            attachmentsBox.addView(labelUi("支持任意类型文件，单个不超过 100MB；附件随笔记备份、可分享。点工具栏「附件」添加，或在附件卡片菜单里插入引用到正文。", 11.5f, p.onSurfaceVariant).apply {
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
            val moreBtn = labelUi("⋯", 18f, p.onSurfaceVariant, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                isFocusable = false
                setOnClickListener { showAttachmentMenu(att) }
            }
            row.addView(moreBtn, LinearLayout.LayoutParams(dp(36), dp(36)))
            attachmentsBox.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
        }
    }

    private fun showAttachmentsPanel() {
        Panels.show(this, "附件", "点卡片打开；点 ⋯ 可插入引用、重命名、分享或移除") { body, _ ->
            attachmentsBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(2), dp(4), dp(2), dp(20))
            }
            body.addView(attachmentsBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            refreshAttachments()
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
                insertMarkdownAtCaret(MarkdownActions.attachmentLink(att.name, att.id) + " ", inline = true)
            }),
            WeilianDialogs.SheetItem(title = "重命名", subtitle = "只改显示名称，不改文件名", iconRes = R.drawable.ic_edit, onClick = {
                WeilianDialogs.prompt(this, "重命名附件", "显示名称", att.name) { name ->
                    val index = attachments.indexOfFirst { it.id == att.id }
                    if (index >= 0 && name.trim().isNotEmpty()) {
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
        insertMarkdownAtCaret(MarkdownActions.imageMarkdown(name, "图片"), inline = true)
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

    // ------------------------------------------------------------ more menu

    private fun showMoreMenu() {
        val items = mutableListOf(
            WeilianDialogs.SheetItem(title = "附件管理（${attachments.size}）", subtitle = "查看、添加、插入引用或移除附件", iconRes = R.drawable.ic_folder, onClick = { showAttachmentsPanel() }),
            WeilianDialogs.SheetItem(title = "选择文件夹", subtitle = "当前：${repo().book().folderName(folderId)}", iconRes = R.drawable.ic_folder, onClick = { chooseFolder() }),
            WeilianDialogs.SheetItem(title = "字数统计", subtitle = "字数（不含空白）· 行数 · 图片 · 附件", iconRes = R.drawable.ic_note, onClick = { showStats() }),
            WeilianDialogs.SheetItem(title = "导出 Markdown", subtitle = ".md 文件（最新源码）", iconRes = R.drawable.ic_export, onClick = { exportMarkdownNow() }),
            WeilianDialogs.SheetItem(title = "导出 PDF", subtitle = "A4 分页 · 浅色微涟打印样式", iconRes = R.drawable.ic_export, onClick = { exportPdfNow() }),
        )
        items.add(WeilianDialogs.SheetItem(title = "移到回收站", subtitle = "30 天内可以恢复", iconRes = R.drawable.ic_trash, danger = true, onClick = { confirmTrash() }))
        WeilianDialogs.showSheet(this, "更多", currentTitle(), items)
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

    private fun showStats() {
        val created = if (current.createdAt > 0) Formats.dateTime(current.createdAt) else "还没保存"
        val updated = if (current.updatedAt > 0) Formats.dateTime(current.updatedAt) else "还没保存"
        val msg = "字数（不含空白）：${MarkdownActions.wordCount(bodyText)} 字\n" +
            "行数：${MarkdownActions.lineCount(bodyText)} 行\n" +
            "图片：${MarkdownActions.imageCount(bodyText)} 张\n" +
            "附件：${attachments.size} 个\n" +
            "创建：$created\n更新：$updated"
        WeilianDialogs.message(this, "字数统计", msg, "好")
    }

    private fun confirmTrash() {
        WeilianDialogs.confirm(this, "移到回收站", "「${currentTitle()}」将移到回收站，30 天内可以恢复。", "移到回收站", danger = true, onConfirm = {
            commitUndoBurst()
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
        commitUndoBurst()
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
        commitUndoBurst()
        if (::titleField.isInitialized) saveSilently()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::previewView.isInitialized) previewView.destroyQuietly()
        super.onDestroy()
    }
}
