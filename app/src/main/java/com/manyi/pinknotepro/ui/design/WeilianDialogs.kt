package com.manyi.pinknotepro.ui.design

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.manyi.pinknotepro.R

object WeilianDialogs {
    data class SheetItem(
        val title: String,
        val subtitle: String = "",
        val iconRes: Int = 0,
        val selected: Boolean = false,
        val danger: Boolean = false,
        val trailing: String = "",
        val onClick: () -> Unit,
    )

    fun showSheet(
        context: Context,
        title: String,
        subtitle: String = "",
        items: List<SheetItem>,
        cancelLabel: String = context.getString(R.string.cancel),
    ): Dialog {
        val dialog = Dialog(context, R.style.Theme_PinkNotePro_Transparent)
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = context.roundedTopBg(context.color(R.color.weilian_surface), 24f)
            setPadding(context.dp(18), context.dp(8), context.dp(18), context.dp(12))
        }
        panel.addView(View(context).apply {
            background = context.roundedBg(context.color(R.color.weilian_outline_variant), 3f)
            layoutParams = LinearLayout.LayoutParams(context.dp(38), context.dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = context.dp(14)
            }
        })
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(context.textView(title, 18f, R.color.weilian_on_surface, true))
            if (subtitle.isNotBlank()) {
                addView(context.textView(subtitle, 12f, R.color.weilian_on_surface_variant).apply {
                    setPadding(0, context.dp(4), 0, 0)
                })
            }
        }
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val close = context.iconButton(R.drawable.ic_close, R.color.weilian_on_surface_variant, background = false)
        close.setOnClickListener { dialog.dismiss() }
        header.addView(close)
        panel.addView(header)
        panel.addView(context.spacer(10))
        val scroll = ScrollView(context).apply {
            isFillViewport = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val itemBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        items.forEachIndexed { index, item ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(context.dp(4), context.dp(11), context.dp(4), context.dp(11))
                background = context.rippleBg(Color.TRANSPARENT, 14f, if (context.isNight()) 0x22FFFFFF else 0x12000000)
                isClickable = true
            }
            if (item.iconRes != 0) {
                val iconWrap = FrameLayout(context).apply {
                    background = context.roundedBg(
                        if (item.danger) context.color(R.color.weilian_error_container)
                        else context.color(R.color.weilian_surface_variant),
                        12f,
                    )
                    layoutParams = LinearLayout.LayoutParams(context.dp(38), context.dp(38))
                }
                val icon = context.image(
                    item.iconRes,
                    20,
                    if (item.danger) R.color.weilian_error else R.color.weilian_on_surface_variant,
                )
                iconWrap.addView(icon, FrameLayout.LayoutParams(context.dp(20), context.dp(20)).apply {
                    gravity = Gravity.CENTER
                })
                row.addView(iconWrap)
            }
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(context.dp(if (item.iconRes != 0) 12 else 2), 0, context.dp(8), 0)
                addView(context.textView(
                    item.title,
                    14.5f,
                    if (item.danger) R.color.weilian_error else R.color.weilian_on_surface,
                    item.selected,
                ))
                if (item.subtitle.isNotBlank()) {
                    addView(context.textView(item.subtitle, 11.5f, R.color.weilian_on_surface_variant).apply {
                        setPadding(0, context.dp(3), 0, 0)
                    })
                }
            }
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (item.trailing.isNotBlank()) {
                row.addView(context.textView(item.trailing, 11.5f, R.color.weilian_on_surface_variant))
            }
            if (item.selected) {
                val check = context.image(R.drawable.ic_check, 20, R.color.weilian_primary)
                row.addView(check, LinearLayout.LayoutParams(context.dp(20), context.dp(20)).apply {
                    marginStart = context.dp(6)
                })
            }
            row.setOnClickListener {
                dialog.dismiss()
                item.onClick()
            }
            itemBox.addView(row)
            if (index != items.lastIndex) {
                itemBox.addView(View(context).apply {
                    setBackgroundColor(context.color(R.color.weilian_outline))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(1)).apply {
                        marginStart = context.dp(if (item.iconRes != 0) 50 else 2)
                    }
                })
            }
        }
        scroll.addView(itemBox)
        panel.addView(scroll)
        if (items.isEmpty()) {
            panel.addView(context.caption("这里还没有内容").apply {
                gravity = Gravity.CENTER
                setPadding(0, context.dp(24), 0, context.dp(24))
            })
        }
        val cancel = context.outlineButton(cancelLabel)
        cancel.setOnClickListener { dialog.dismiss() }
        panel.addView(cancel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(10)
        })
        dialog.setContentView(panel)
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            window.setGravity(Gravity.BOTTOM)
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.36f)
        }
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        // 入场动画：底部弹层自下而上轻滑 + 淡入
        panel.translationY = context.dp(48).toFloat()
        panel.alpha = 0f
        panel.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(260)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f))
            .start()
        return dialog
    }

    fun confirm(
        activity: AppCompatActivity,
        title: String,
        message: String,
        positive: String = activity.getString(R.string.confirm),
        negative: String = activity.getString(R.string.cancel),
        danger: Boolean = false,
        onConfirm: () -> Unit,
    ) {
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(negative, null)
            .setPositiveButton(positive) { _, _ -> onConfirm() }
            .create()
        dialog.setOnShowListener {
            val color = activity.color(if (danger) R.color.weilian_error else R.color.weilian_primary)
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(color)
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(activity.color(R.color.weilian_on_surface_variant))
        }
        dialog.show()
    }

    fun prompt(
        activity: AppCompatActivity,
        title: String,
        hint: String,
        initial: String = "",
        positive: String = activity.getString(R.string.confirm),
        onResult: (String) -> Unit,
    ) {
        val field = activity.inputField(hint, initial).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
        }
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(22), activity.dp(8), activity.dp(22), 0)
            addView(field)
        }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setView(container)
            .setNegativeButton(activity.getString(R.string.cancel), null)
            .setPositiveButton(positive, null)
            .create()
        dialog.setOnShowListener {
            val button = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            button.setTextColor(activity.color(R.color.weilian_primary))
            button.setOnClickListener {
                val value = field.text?.toString()?.trim().orEmpty()
                if (value.isEmpty()) {
                    field.error = activity.getString(R.string.field_required)
                    return@setOnClickListener
                }
                dialog.dismiss()
                onResult(value)
            }
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)
                .setTextColor(activity.color(R.color.weilian_on_surface_variant))
            field.requestFocus()
            field.post {
                val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                imm?.showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
            field.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    button.performClick()
                    true
                } else false
            }
        }
        dialog.show()
    }

    fun message(
        activity: AppCompatActivity,
        title: String,
        message: String,
        positive: String = activity.getString(R.string.confirm),
    ) {
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(activity.color(R.color.weilian_primary))
        }
        dialog.show()
    }

    class ProgressHandle internal constructor(
        private val dialog: Dialog,
        private val label: android.widget.TextView,
    ) {
        fun setMessage(value: String) {
            label.text = value
        }

        fun dismiss() {
            runCatching { dialog.dismiss() }
        }
    }

    fun progress(activity: AppCompatActivity, message: String): ProgressHandle {
        val dialog = Dialog(activity, R.style.Theme_PinkNotePro_Transparent)
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = activity.roundedBg(activity.color(R.color.weilian_surface), 20f, activity.color(R.color.weilian_outline))
            setPadding(activity.dp(28), activity.dp(24), activity.dp(28), activity.dp(22))
        }
        val indicator = CircularProgressIndicator(activity).apply {
            isIndeterminate = true
            setIndicatorColor(activity.color(R.color.weilian_primary))
            setTrackColor(activity.color(R.color.weilian_primary_container))
            layoutParams = LinearLayout.LayoutParams(activity.dp(34), activity.dp(34))
        }
        val label = activity.textView(message, 13f, R.color.weilian_on_surface).apply {
            gravity = Gravity.CENTER
            setPadding(0, activity.dp(14), 0, 0)
        }
        panel.addView(indicator)
        panel.addView(label)
        dialog.setContentView(panel)
        dialog.setCancelable(false)
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.setLayout(activity.dp(250), ViewGroup.LayoutParams.WRAP_CONTENT)
            window.setGravity(Gravity.CENTER)
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.28f)
        }
        dialog.show()
        return ProgressHandle(dialog, label)
    }
}

fun Context.roundedTopBg(fill: Int, radius: Float): android.graphics.drawable.GradientDrawable =
    android.graphics.drawable.GradientDrawable().apply {
        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
        setColor(fill)
        cornerRadii = floatArrayOf(
            dp(radius).toFloat(), dp(radius).toFloat(),
            dp(radius).toFloat(), dp(radius).toFloat(),
            0f, 0f, 0f, 0f,
        )
    }
