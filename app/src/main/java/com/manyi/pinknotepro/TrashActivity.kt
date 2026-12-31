package com.manyi.pinknotepro

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.manyi.pinknotepro.data.Note
import com.manyi.pinknotepro.data.NoteBook
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.UiKit
import com.manyi.pinknotepro.ui.cardUi
import com.manyi.pinknotepro.ui.design.WeilianDialogs
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.textButton
import com.manyi.pinknotepro.ui.labelUi
import com.manyi.pinknotepro.util.Formats

class TrashActivity : PinkBaseActivity() {

    private lateinit var listBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        render()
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
        back.setOnClickListener { finish(); slideOut() }
        topBar.addView(back)
        topBar.addView(labelUi("回收站", 18f, p.onSurface, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(topBar)
        column.addView(labelUi("彻底删除后无法找回 · 删除满 ${NoteBook.TRASH_RETENTION_DAYS} 天后自动清理", 12f, p.onSurfaceVariant).apply {
            setPadding(dp(18), 0, dp(18), dp(8))
        })
        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(6), dp(18), dp(36))
        }
        scroll.addView(listBox)
        column.addView(scroll)
    }

    private fun render() {
        val p = palette()
        val book = repo().book()
        val trashed = book.trashed().sortedByDescending { it.deletedAt ?: 0L }
        listBox.removeAllViews()
        if (trashed.isEmpty()) {
            listBox.addView(labelUi("回收站是空的", 13f, p.onSurfaceVariant).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(56), 0, 0)
            })
            return
        }
        for (note in trashed) {
            val card = cardUi(p, 20f)
            val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(13), dp(16), dp(8)) }
            card.addView(inner)
            inner.addView(labelUi(note.displayTitle(), 15f, p.onSurface, true).apply { maxLines = 2 })
            val preview = com.manyi.pinknotepro.data.MarkdownActions.previewOf(note.body, 60)
            if (preview.isNotBlank()) {
                inner.addView(labelUi(preview, 12.5f, p.onSurfaceVariant).apply { setPadding(0, dp(4), 0, 0); maxLines = 2 })
            }
            val days = NoteBook.remainingDays(note)
            inner.addView(labelUi("删除于 ${Formats.dateTime(note.deletedAt ?: 0L)} · 剩余 $days 天", 11.5f, p.onSurfaceVariant).apply {
                setPadding(0, dp(6), 0, dp(2))
            })
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
            val restore = textButton("恢复", R.color.weilian_primary)
            restore.setOnClickListener {
                repo().upsertNote(note.copy(deletedAt = null, updatedAt = System.currentTimeMillis()))
                toast("已恢复「${note.displayTitle()}」")
                render()
            }
            actions.addView(restore, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
            val delete = textButton("彻底删除", R.color.weilian_error)
            delete.setOnClickListener {
                WeilianDialogs.confirm(this, "彻底删除", "「${note.displayTitle()}」及其附件将被永久删除，无法恢复。", "彻底删除", danger = true) {
                    repo().deleteForever(note.id)
                    toast("已彻底删除")
                    render()
                }
            }
            actions.addView(delete, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            inner.addView(actions)
            listBox.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
        val clear = textButton("清空回收站", R.color.weilian_error)
        clear.setOnClickListener {
            WeilianDialogs.confirm(this, "清空回收站", "回收站里的 ${trashed.size} 条笔记及其附件将被永久删除，无法恢复。", "清空", danger = true) {
                trashed.forEach { repo().deleteForever(it.id) }
                toast("回收站已清空")
                render()
            }
        }
        listBox.addView(clear, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }
}
