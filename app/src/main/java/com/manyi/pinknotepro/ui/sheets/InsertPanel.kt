package com.manyi.pinknotepro.ui.sheets

import android.graphics.BitmapFactory
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatImageView
import com.manyi.pinknotepro.R
import com.manyi.pinknotepro.data.BuiltinStickers
import com.manyi.pinknotepro.data.Kaomoji
import com.manyi.pinknotepro.data.Repository
import com.manyi.pinknotepro.data.StickerStore
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.chipUi
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.rippleBg
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.labelUi
import com.manyi.pinknotepro.ui.widget.StickerView

/**
 * 表情 / 颜文字 / 贴纸 三 tab 底部面板。
 * - 表情、颜文字：点击插入为文本
 * - 贴纸：点击插入为 ![名称](sticker:key)；用户贴图 key 为文件名（u_xxx.png）
 */
object InsertPanel {

    fun show(
        activity: AppCompatActivity,
        onText: (String) -> Unit,
        onSticker: (key: String, name: String) -> Unit,
        onImportSticker: () -> Unit,
    ) {
        val p = Palette.of(activity)
        var tab = 0
        var content: LinearLayout? = null
        var tabsRow: LinearLayout? = null
        lateinit var swapTab: (Int) -> Unit

        fun emojiGrid(box: LinearLayout) {
            var row: LinearLayout? = null
            Kaomoji.EMOJIS.forEachIndexed { i, emoji ->
                if (i % 8 == 0) {
                    row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    box.addView(row)
                }
                row?.addView(activity.labelUi(emoji, 21f, p.onSurface).apply {
                    gravity = Gravity.CENTER
                    setPadding(activity.dp(4), activity.dp(5), activity.dp(4), activity.dp(5))
                    setOnClickListener { onText(emoji) }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
        }

        fun kaomojiList(box: LinearLayout) {
            for ((group, items) in Kaomoji.GROUPS) {
                box.addView(activity.labelUi(group, 12.5f, p.primary, true).apply { setPadding(0, activity.dp(10), 0, activity.dp(6)) })
                var row: LinearLayout? = null
                var count = 0
                for (k in items) {
                    if (row == null || count >= 2) {
                        row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                        box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = activity.dp(4) })
                        count = 0
                    }
                    val cell = activity.labelUi(k, 12.5f, p.onSurface).apply {
                        gravity = Gravity.CENTER
                        setPadding(activity.dp(6), activity.dp(8), activity.dp(6), activity.dp(8))
                        background = rippleBg(p.surfaceVariant, 12f, if (p.isNight) 0x22FFFFFF else 0x12000000)
                        setOnClickListener { onText(k) }
                    }
                    row?.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = activity.dp(6)
                    })
                    count++
                }
            }
        }

        fun stickerList(box: LinearLayout) {
            // 导入按钮
            val imp = activity.labelUi("＋ 导入自己的贴图（相册选图，自动缩放保存）", 12.5f, p.primary, true).apply {
                gravity = Gravity.CENTER
                setPadding(activity.dp(10), activity.dp(10), activity.dp(10), activity.dp(10))
                background = roundedBg(p.primaryContainer, 12f)
                setOnClickListener { onImportSticker() }
            }
            box.addView(imp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(10) })

            val entries = mutableListOf<Triple<String, String, String?>>() // key, name, userFile
            BuiltinStickers.ALL.forEach { entries.add(Triple(it.key, it.name, null)) }
            val repo = Repository.get(activity)
            StickerStore.userStickers(repo).forEach { f -> entries.add(Triple(f.name, "我的贴图", f.absolutePath)) }

            var row: LinearLayout? = null
            entries.forEachIndexed { i, (key, name, path) ->
                if (i % 4 == 0) {
                    row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = activity.dp(4) })
                }
                val cell = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(0, activity.dp(6), 0, activity.dp(6))
                    background = rippleBg(p.surfaceVariant, 16f, if (p.isNight) 0x22FFFFFF else 0x12000000)
                    setOnClickListener { onSticker(key, name) }
                }
                val sticker = StickerView(activity).apply {
                    if (path != null) {
                        val bmp = BitmapFactory.decodeFile(path)
                        bitmap = bmp
                    } else {
                        stickerKey = key
                    }
                }
                cell.addView(sticker, LinearLayout.LayoutParams(activity.dp(58), activity.dp(58)).apply { gravity = Gravity.CENTER_HORIZONTAL })
                cell.addView(activity.labelUi(if (path != null) "我的贴图" else name, 10.5f, p.onSurfaceVariant).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, activity.dp(5), 0, 0)
                })
                row?.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = activity.dp(4); marginEnd = activity.dp(4)
                })
            }
            if (entries.size == 0) {
                box.addView(activity.labelUi("还没有贴纸", 12.5f, p.onSurfaceVariant).apply { gravity = Gravity.CENTER })
            }
        }

        fun contentFor(mode: Int, box: LinearLayout) {
            when (mode) {
                0 -> emojiGrid(box)
                1 -> kaomojiList(box)
                else -> stickerList(box)
            }
        }

        swapTab = { mode ->
            tab = mode
            val row = tabsRow
            row?.removeAllViews()
            listOf("表情", "颜文字", "贴纸").forEachIndexed { i, name ->
                val chip = activity.chipUi(name, i == tab, p) { swapTab(i) }
                row?.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = activity.dp(8)
                })
            }
            val box = content
            box?.removeAllViews()
            if (box != null) contentFor(tab, box)
        }

        Panels.show(activity, "表情 · 颜文字 · 贴纸", "点一下插入到光标位置") { panel, _ ->
            val tabRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            tabsRow = tabRow
            panel.addView(tabRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = activity.dp(4) })
            val scroll = ScrollView(activity).apply {
                isFillViewport = false
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, activity.dp(300)).apply { topMargin = activity.dp(8) }
            }
            val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, activity.dp(6)) }
            content = box
            scroll.addView(box)
            panel.addView(scroll)
            swapTab(0)
        }
    }
}
