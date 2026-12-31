package com.manyi.pinknotepro.ui.sheets

import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import com.manyi.pinknotepro.data.MarkdownActions
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.chipUi
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.rippleBg
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.labelUi

/**
 * 表格编辑器（v1.1 增强）：
 * - 「快速插入」8×6 格子矩阵：点一下即可按所选 列×行 直接生成表格（不再是先选行列再翻菜单）
 * - 下方「自定义」：行列步进器、逐列对齐（左/中/右）、逐格填写单元格
 * - 传入 existing（光标位于已有 GFM 表格内时）可回填该表格，按钮变为「更新表格」
 */
object TableEditSheet {

    fun show(
        activity: AppCompatActivity,
        existing: MarkdownActions.TableData? = null,
        onInsert: (String) -> Unit,
    ) {
        val p = Palette.of(activity)
        var rows = existing?.rows ?: 3
        var cols = existing?.cols ?: 3
        val aligns = MutableList(8) { existing?.aligns?.getOrNull(it) ?: 0 } // 0 左 / 1 中 / 2 右
        val cells = MutableList(30) { r ->
            MutableList(8) { c -> existing?.cells?.getOrNull(r)?.getOrNull(c) ?: "" }
        }
        var cellViews: List<List<AppCompatEditText>> = emptyList()
        var gridBox: LinearLayout? = null
        var alignRow: LinearLayout? = null
        var rowLabel: TextView? = null
        var colLabel: TextView? = null
        var rebuildAlign: () -> Unit = {}

        fun syncCells() {
            cellViews.forEachIndexed { r, row -> row.forEachIndexed { c, et -> cells[r][c] = et.text?.toString().orEmpty() } }
        }

        fun rebuildGrid() {
            val box = gridBox ?: return
            box.removeAllViews()
            rowLabel?.text = rows.toString()
            colLabel?.text = cols.toString()
            cellViews = (0 until rows).map { r ->
                val rowBox = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                (0 until cols).map { c ->
                    val et = Panels.field(activity, if (r == 0) "表头 ${c + 1}" else "", p).apply {
                        setText(cells[r][c])
                        textSize = 13f
                        isSingleLine = true
                        inputType = InputType.TYPE_CLASS_TEXT
                        setPadding(activity.dp(9), activity.dp(9), activity.dp(9), activity.dp(9))
                    }
                    rowBox.addView(et, LinearLayout.LayoutParams(activity.dp(96), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = activity.dp(6)
                    })
                    et
                }.also {
                    box.addView(rowBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = activity.dp(6)
                    })
                }
            }
            rebuildAlign()
        }

        rebuildAlign = rebuildAlign@{
            val row = alignRow ?: return@rebuildAlign
            row.removeAllViews()
            for (c in 0 until cols) {
                val tag = when (aligns[c]) { 1 -> "中"; 2 -> "右"; else -> "左" }
                val tv = Panels.smallButton(activity, "列${c + 1} $tag", p) {
                    syncCells()
                    aligns[c] = (aligns[c] + 1) % 3
                    rebuildAlign()
                }
                row.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = activity.dp(6)
                })
            }
        }

        Panels.show(
            activity,
            if (existing != null) "编辑表格" else "添加表格",
            if (existing != null) "修改单元格、行列或对齐后一键更新到正文" else "点格子快速插入，或在下方逐格自定义",
        ) { panel, dialog ->
            if (existing == null) {
                panel.addView(activity.labelUi("快速插入 · 点格子即可（行 × 列）", 12f, p.onSurfaceVariant, true).apply {
                    setPadding(0, activity.dp(6), 0, activity.dp(6))
                })
                val quickBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                for (r in 0 until 6) {
                    val rowBox = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    rowBox.addView(activity.labelUi("${r + 2}行", 10f, p.onSurfaceVariant).apply {
                        setPadding(0, 0, activity.dp(6), 0)
                    }, LinearLayout.LayoutParams(activity.dp(32), LinearLayout.LayoutParams.WRAP_CONTENT))
                    for (c in 0 until 8) {
                        val cell = TextView(activity).apply {
                            background = rippleBg(p.surfaceVariant, 6f, if (p.isNight) 0x22FFFFFF else 0x12000000)
                            setOnClickListener {
                                val rCount = r + 2
                                val cCount = c + 1
                                val md = MarkdownActions.buildTable(rCount, cCount, List(cCount) { 0 }, List(rCount) { List(cCount) { "" } })
                                dialog.dismiss()
                                onInsert(md)
                            }
                        }
                        rowBox.addView(cell, LinearLayout.LayoutParams(activity.dp(29), activity.dp(22)).apply {
                            marginEnd = activity.dp(4)
                            bottomMargin = activity.dp(3)
                        })
                    }
                    quickBox.addView(rowBox)
                }
                panel.addView(Panels.hScroll(activity, quickBox))
                panel.addView(activity.labelUi("或者继续自定义 ↓", 11.5f, p.onSurfaceVariant).apply {
                    setPadding(0, activity.dp(4), 0, activity.dp(2))
                })
            }

            val custom = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            val cLabel = activity.labelUi("$cols", 15f, p.onSurface, true).apply { gravity = Gravity.CENTER }
            colLabel = cLabel
            val colRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, activity.dp(4), 0, activity.dp(4)) }
            colRow.addView(activity.labelUi("列数（1–8）", 13f, p.onSurfaceVariant, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            colRow.addView(Panels.smallButton(activity, "−", p) {
                if (cols > 1) { syncCells(); cols--; rebuildGrid() }
            })
            colRow.addView(cLabel, LinearLayout.LayoutParams(activity.dp(38), LinearLayout.LayoutParams.WRAP_CONTENT))
            colRow.addView(Panels.smallButton(activity, "＋", p) {
                if (cols < 8) { syncCells(); cols++; rebuildGrid() }
            })
            val rLabel = activity.labelUi("$rows", 15f, p.onSurface, true).apply { gravity = Gravity.CENTER }
            rowLabel = rLabel
            val rowRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, activity.dp(4), 0, activity.dp(4)) }
            rowRow.addView(activity.labelUi("行数（2–30，含表头）", 13f, p.onSurfaceVariant, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            rowRow.addView(Panels.smallButton(activity, "−", p) {
                if (rows > 2) { syncCells(); rows--; rebuildGrid() }
            })
            rowRow.addView(rLabel, LinearLayout.LayoutParams(activity.dp(38), LinearLayout.LayoutParams.WRAP_CONTENT))
            rowRow.addView(Panels.smallButton(activity, "＋", p) {
                if (rows < 30) { syncCells(); rows++; rebuildGrid() }
            })
            custom.addView(colRow)
            custom.addView(rowRow)
            custom.addView(activity.labelUi("每列对齐（点击切换 左 / 中 / 右）", 12f, p.onSurfaceVariant, true).apply {
                setPadding(0, activity.dp(6), 0, activity.dp(6))
            })
            alignRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            custom.addView(Panels.hScroll(activity, alignRow!!))
            custom.addView(activity.labelUi("表格内容", 12f, p.onSurfaceVariant, true).apply {
                setPadding(0, activity.dp(8), 0, activity.dp(6))
            })
            gridBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            val gridScroll = HorizontalScrollView(activity).apply {
                isHorizontalScrollBarEnabled = false
                addView(gridBox)
            }
            custom.addView(gridScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val sv = ScrollView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    activity.dp(if (existing == null) 292 else 360),
                )
                addView(custom)
            }
            panel.addView(sv)

            panel.addView(Panels.buttonsRow(activity, { dialog.dismiss() }, if (existing != null) "更新表格" else "插入表格", {
                syncCells()
                val md = MarkdownActions.buildTable(rows, cols, aligns.take(cols), cells.map { it.take(cols) })
                dialog.dismiss()
                onInsert(md)
            }))
            rebuildGrid()
        }
    }
}
