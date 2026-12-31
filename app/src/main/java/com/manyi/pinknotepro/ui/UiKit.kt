package com.manyi.pinknotepro.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import com.manyi.pinknotepro.ui.design.WeilianMotion
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.rippleBg
import com.manyi.pinknotepro.ui.design.roundedBg

/** 动态颜色的文本 / 图标 / chip 构建辅助（所有颜色取自 Palette，随主题切换）。 */
object UiKit

fun Context.labelUi(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
    AppCompatTextView(this).apply {
        this.text = text
        textSize = sizeSp
        setTextColor(color)
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        includeFontPadding = false
        setLineSpacing(dp(3).toFloat(), 1f)
    }

fun Context.iconUi(res: Int, sizeDp: Int, color: Int): AppCompatImageView =
    AppCompatImageView(this).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(color)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

fun Context.vLine(color: Int, widthDp: Int = 1, heightDp: Int = 12): View = View(this).apply {
    layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(heightDp))
    setBackgroundColor(color)
}

/**
 * 微涟 M3 圆角 chip：选中 = primaryContainer 底 + onPrimaryContainer 字；未选 = surface 底 + outline 描边。
 * 可选左侧自绘图标或彩色圆点（文件夹颜色）。
 */
fun Context.chipUi(
    text: String,
    selected: Boolean,
    palette: Palette,
    iconRes: Int = 0,
    dotColor: Int? = null,
    onClick: (() -> Unit)? = null,
): LinearLayout {
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        // 统一 chip 尺寸与边框：高 38dp、圆角 12dp、1dp 描边（选中用主色描边）
        minimumHeight = dp(38)
        setPadding(dp(12), dp(9), dp(12), dp(9))
        background = if (selected) roundedBg(palette.primaryContainer, 12f, palette.primary, 1)
        else roundedBg(palette.surface, 12f, palette.outline, 1)
        isClickable = onClick != null
        if (onClick != null) {
            WeilianMotion.pressBounce(this)
            setOnClickListener { onClick.invoke() }
        }
    }
    if (dotColor != null) {
        val dot = View(this).apply {
            background = roundedBg(dotColor, 5f)
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(6) }
        }
        row.addView(dot)
    }
    if (iconRes != 0) {
        val icon = iconUi(iconRes, 16, if (selected) palette.onPrimaryContainer else palette.onSurfaceVariant)
        (icon.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5)
        row.addView(icon)
    }
    row.addView(
        labelUi(
            text,
            13f,
            if (selected) palette.onPrimaryContainer else palette.onSurface,
            selected,
        )
    )
    return row
}

/** 标签（小胶囊）。 */
fun Context.tagUi(text: String, bg: Int, fg: Int): TextView =
    AppCompatTextView(this).apply {
        this.text = text
        textSize = 10f
        setTextColor(fg)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        background = roundedBg(bg, 9f)
        setPadding(dp(7), dp(2), dp(7), dp(2))
        includeFontPadding = false
    }

fun Context.cardUi(palette: Palette, radiusDp: Float = 20f, fill: Int? = null): com.google.android.material.card.MaterialCardView =
    com.google.android.material.card.MaterialCardView(this).apply {
        radius = dp(radiusDp).toFloat()
        cardElevation = 0f
        strokeWidth = dp(1)
        strokeColor = palette.outline
        setCardBackgroundColor(fill ?: palette.surface)
        isClickable = false
        setContentPadding(0, 0, 0, 0)
    }

fun Context.softGradient(start: Int, end: Int, radiusDp: Float): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
        cornerRadius = dp(radiusDp).toFloat()
    }

fun Context.colorRes(id: Int): Int = ContextCompat.getColor(this, id)

/** 可点击的圆角列表行（设置项 / 附件行）。 */
fun Context.rowUi(
    title: String,
    subtitle: String,
    palette: Palette,
    trailing: String? = null,
    onClick: (() -> Unit)? = null,
): LinearLayout {
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = rippleBg(0x00000000, 14f, if (palette.isNight) 0x22FFFFFF else 0x12000000)
        isClickable = onClick != null
        if (onClick != null) setOnClickListener { onClick.invoke() }
    }
    val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    texts.addView(labelUi(title, 14.5f, palette.onSurface))
    if (subtitle.isNotBlank()) {
        texts.addView(labelUi(subtitle, 11.5f, palette.onSurfaceVariant).apply {
            setPadding(0, dp(3), 0, 0)
        })
    }
    row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    if (trailing != null) {
        row.addView(labelUi(trailing, 12.5f, palette.primary, true).apply {
            setPadding(dp(8), 0, 0, 0)
        })
    }
    return row
}
