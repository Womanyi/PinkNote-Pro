package com.manyi.pinknotepro.ui.design

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import com.manyi.pinknotepro.R

object WeilianTokens {
    const val PAGE_H = 18
    const val PAGE_TOP = 14
    const val CARD_RADIUS = 20f
    const val CARD_PAD = 16
    const val BUTTON_RADIUS = 14f
    const val FIELD_RADIUS = 14f

    val avatarColors = intArrayOf(
        0xFFFA709E.toInt(),
        0xFF7D69F6.toInt(),
        0xFF3EAE9B.toInt(),
        0xFFE09231.toInt(),
        0xFF518FCE.toInt(),
        0xFFB47CC5.toInt(),
    )
}

fun Context.dp(value: Number): Int = (value.toFloat() * resources.displayMetrics.density + 0.5f).toInt()
fun Context.color(id: Int): Int = ContextCompat.getColor(this, id)
fun Context.colorState(id: Int): ColorStateList = ColorStateList.valueOf(color(id))
fun Context.isNight(): Boolean =
    (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES

fun Context.roundedBg(
    fill: Int,
    radius: Float,
    stroke: Int? = null,
    strokeWidth: Int = 1,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dp(radius).toFloat()
    setColor(fill)
    if (stroke != null) setStroke(dp(strokeWidth), stroke)
}

fun Context.gradientBg(radius: Float, start: Int, end: Int): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
        cornerRadius = dp(radius).toFloat()
    }

fun Context.rippleBg(fill: Int, radius: Float, ripple: Int = 0x22FFFFFF): RippleDrawable {
    val mask = roundedBg(fill, radius)
    return RippleDrawable(ColorStateList.valueOf(ripple), mask, null)
}

fun Context.textView(
    value: String,
    size: Float = 14f,
    colorId: Int = R.color.weilian_on_surface,
    bold: Boolean = false,
): TextView = AppCompatTextView(this).apply {
    text = value
    textSize = size
    setTextColor(color(colorId))
    typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    includeFontPadding = false
    setLineSpacing(dp(3).toFloat(), 1f)
}

fun Context.title(value: String, size: Float = 25f): TextView =
    textView(value, size, R.color.weilian_on_background, true).apply { letterSpacing = 0.01f }

fun Context.section(value: String): TextView =
    textView(value, 17f, R.color.weilian_on_background, true)

fun Context.body(value: String): TextView =
    textView(value, 14f, R.color.weilian_on_surface_variant)

fun Context.caption(value: String): TextView =
    textView(value, 12f, R.color.weilian_on_surface_variant)

fun View.dp(value: Number): Int = context.dp(value)
fun View.color(id: Int): Int = context.color(id)
fun View.colorState(id: Int): ColorStateList = context.colorState(id)
fun View.textView(value: String, size: Float = 14f, colorId: Int = R.color.weilian_on_surface, bold: Boolean = false): TextView =
    context.textView(value, size, colorId, bold)

fun View.title(value: String, size: Float = 25f): TextView = context.title(value, size)
fun View.section(value: String): TextView = context.section(value)
fun View.body(value: String): TextView = context.body(value)
fun View.caption(value: String): TextView = context.caption(value)
fun View.roundedBg(fill: Int, radius: Float, stroke: Int? = null, strokeWidth: Int = 1): GradientDrawable =
    context.roundedBg(fill, radius, stroke, strokeWidth)
fun View.gradientBg(radius: Float, start: Int, end: Int): GradientDrawable =
    context.gradientBg(radius, start, end)
fun View.rippleBg(fill: Int, radius: Float, ripple: Int = 0x22FFFFFF): RippleDrawable =
    context.rippleBg(fill, radius, ripple)
fun View.card(radius: Float = WeilianTokens.CARD_RADIUS, fillId: Int = R.color.weilian_surface): MaterialCardView =
    context.card(radius, fillId)
fun View.spacer(height: Int): View = context.spacer(height)
fun View.image(iconRes: Int, sizeDp: Int = 24, tintId: Int = R.color.weilian_on_surface_variant): AppCompatImageView =
    context.image(iconRes, sizeDp, tintId)
fun View.iconButton(iconRes: Int, tintId: Int = R.color.weilian_on_surface_variant, background: Boolean = true): MaterialButton =
    context.iconButton(iconRes, tintId, background)
fun View.primaryButton(value: String, iconRes: Int? = null): MaterialButton =
    context.primaryButton(value, iconRes)
fun View.outlineButton(value: String, iconRes: Int? = null): MaterialButton =
    context.outlineButton(value, iconRes)
fun View.textButton(value: String, tintId: Int = R.color.weilian_primary): MaterialButton =
    context.textButton(value, tintId)
fun View.tag(value: String, bgId: Int = R.color.weilian_primary_container, fgId: Int = R.color.weilian_on_primary_container): TextView =
    context.tag(value, bgId, fgId)
fun View.inputField(hint: String, value: String = "", password: Boolean = false, keyboardType: Int = InputType.TYPE_CLASS_TEXT): AppCompatEditText =
    context.inputField(hint, value, password, keyboardType)
fun View.switchRow(label: String, hint: String?, checked: Boolean, onChanged: (Boolean) -> Unit): LinearLayout =
    context.switchRow(label, hint, checked, onChanged)

fun Context.primaryButton(value: String, iconRes: Int? = null): MaterialButton =
    MaterialButton(this).apply {
        text = value
        textSize = 14f
        isAllCaps = false
        maxLines = 1
        cornerRadius = dp(12)
        backgroundTintList = colorState(R.color.weilian_primary)
        strokeWidth = dp(1)
        strokeColor = colorState(R.color.weilian_primary)
        setTextColor(color(R.color.weilian_on_primary))
        insetTop = 0
        insetBottom = 0
        minHeight = dp(44)
        minimumHeight = dp(44)
        minimumWidth = dp(64)
        iconRes?.let {
            setIconResource(iconRes)
            iconTint = colorState(R.color.weilian_on_primary)
            iconSize = dp(18)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(6)
        }
        stateListAnimator = null
        WeilianMotion.pressBounce(this)
    }

fun Context.outlineButton(value: String, iconRes: Int? = null): MaterialButton =
    MaterialButton(this).apply {
        text = value
        textSize = 14f
        isAllCaps = false
        maxLines = 1
        cornerRadius = dp(12)
        backgroundTintList = colorState(R.color.weilian_surface)
        strokeWidth = dp(1)
        strokeColor = colorState(R.color.weilian_outline)
        setTextColor(color(R.color.weilian_on_surface))
        insetTop = 0
        insetBottom = 0
        minHeight = dp(44)
        minimumHeight = dp(44)
        minimumWidth = dp(64)
        iconRes?.let {
            setIconResource(iconRes)
            iconTint = colorState(R.color.weilian_on_surface_variant)
            iconSize = dp(18)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(6)
        }
        stateListAnimator = null
        WeilianMotion.pressBounce(this)
    }

fun Context.textButton(value: String, tintId: Int = R.color.weilian_primary): MaterialButton =
    MaterialButton(this).apply {
        text = value
        textSize = 12.5f
        isAllCaps = false
        maxLines = 1
        cornerRadius = dp(12)
        // 统一：文字按钮也使用描边样式（surface 底 + 1dp outline 边框），与主按钮 / 描边按钮同高 44dp 系列
        backgroundTintList = colorState(R.color.weilian_surface)
        strokeWidth = dp(1)
        strokeColor = colorState(R.color.weilian_outline)
        setTextColor(color(tintId))
        insetTop = 0
        insetBottom = 0
        minHeight = dp(40)
        minimumHeight = dp(40)
        minimumWidth = dp(56)
        setPadding(dp(12), 0, dp(12), 0)
        stateListAnimator = null
        WeilianMotion.pressBounce(this)
    }

fun Context.iconButton(
    iconRes: Int,
    tintId: Int = R.color.weilian_on_surface_variant,
    background: Boolean = true,
): MaterialButton =
    MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
        setIconResource(iconRes)
        iconTint = colorState(tintId)
        iconSize = dp(22)
        iconGravity = MaterialButton.ICON_GRAVITY_START
        insetTop = 0
        insetBottom = 0
        cornerRadius = dp(12)
        strokeWidth = dp(1)
        strokeColor = colorState(R.color.weilian_outline)
        backgroundTintList = if (background) colorState(R.color.weilian_surface_variant) else ColorStateList.valueOf(Color.TRANSPARENT)
        minWidth = dp(44)
        minHeight = dp(44)
        minimumWidth = dp(44)
        minimumHeight = dp(44)
        stateListAnimator = null
        WeilianMotion.pressBounce(this)
    }

fun Context.image(iconRes: Int, sizeDp: Int = 24, tintId: Int = R.color.weilian_on_surface_variant): AppCompatImageView =
    AppCompatImageView(this).apply {
        setImageResource(iconRes)
        imageTintList = colorState(tintId)
        layoutParams = ViewGroup.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

fun Context.card(radius: Float = WeilianTokens.CARD_RADIUS, fillId: Int = R.color.weilian_surface): MaterialCardView =
    MaterialCardView(this).apply {
        this.radius = dp(radius).toFloat()
        cardElevation = 0f
        strokeWidth = dp(1)
        strokeColor = color(R.color.weilian_outline)
        setCardBackgroundColor(color(fillId))
        isClickable = false
        setContentPadding(0, 0, 0, 0)
    }

fun Context.divider(): View = View(this).apply {
    setBackgroundColor(color(R.color.weilian_outline))
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
}

fun Context.spacer(height: Int): View = View(this).apply {
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(height))
}

fun Context.tag(
    value: String,
    bgId: Int = R.color.weilian_primary_container,
    fgId: Int = R.color.weilian_on_primary_container,
): TextView = textView(value, 10.5f, fgId, true).apply {
    background = roundedBg(color(bgId), 10f)
    setPadding(dp(8), dp(3), dp(8), dp(3))
    gravity = Gravity.CENTER
}

fun Context.inputField(
    hint: String,
    value: String = "",
    password: Boolean = false,
    keyboardType: Int = InputType.TYPE_CLASS_TEXT,
): AppCompatEditText = AppCompatEditText(this).apply {
    this.hint = hint
    setText(value)
    textSize = 15f
    setTextColor(color(R.color.weilian_on_surface))
    setHintTextColor(color(R.color.weilian_on_surface_variant))
    background = roundedBg(color(R.color.weilian_surface_variant), WeilianTokens.FIELD_RADIUS, color(R.color.weilian_outline))
    setPadding(dp(14), dp(12), dp(14), dp(12))
    minHeight = dp(50)
    isSingleLine = true
    inputType = if (password) {
        keyboardType or InputType.TYPE_TEXT_VARIATION_PASSWORD
    } else keyboardType
    if (password) {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        letterSpacing = 0.06f
    }
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}

fun Context.labeledInput(
    label: String,
    hint: String,
    value: String = "",
    password: Boolean = false,
    keyboardType: Int = InputType.TYPE_CLASS_TEXT,
): Pair<LinearLayout, AppCompatEditText> {
    val field = inputField(hint, value, password, keyboardType)
    val wrapper = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(textView(label, 12.5f, R.color.weilian_on_surface_variant, true).apply {
            setPadding(dp(2), 0, 0, dp(6))
        })
        addView(field)
    }
    return wrapper to field
}

fun Context.switchRow(
    label: String,
    hint: String?,
    checked: Boolean,
    onChanged: (Boolean) -> Unit,
): LinearLayout {
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6), 0, dp(6))
    }
    val texts = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(textView(label, 14.5f, R.color.weilian_on_surface))
        hint?.takeIf { it.isNotBlank() }?.let {
            addView(textView(it, 11.5f, R.color.weilian_on_surface_variant).apply {
                setPadding(0, dp(3), 0, 0)
            })
        }
    }
    row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val toggle = MaterialSwitch(this).apply {
        isChecked = checked
        setOnCheckedChangeListener { _, value -> onChanged(value) }
    }
    row.addView(toggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    return row
}

fun LinearLayout.addWithMargin(view: View, top: Int = 0, bottom: Int = 0, start: Int = 0, end: Int = 0) {
    val lp = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )
    lp.setMargins(context.dp(start), context.dp(top), context.dp(end), context.dp(bottom))
    addView(view, lp)
}

fun LinearLayout.addMatch(view: View, weight: Float = 1f) {
    addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight))
}

fun View.setMargins(top: Int = 0, bottom: Int = 0, start: Int = 0, end: Int = 0) {
    val lp = layoutParams ?: return
    if (lp is ViewGroup.MarginLayoutParams) {
        lp.setMargins(context.dp(start), context.dp(top), context.dp(end), context.dp(bottom))
        layoutParams = lp
    }
}

fun TextView.ellipsizeSingle() {
    maxLines = 1
    ellipsize = android.text.TextUtils.TruncateAt.END
}

fun View.visible(value: Boolean) {
    visibility = if (value) View.VISIBLE else View.GONE
}

object WeilianMotion {
    fun enterUp(view: View, delay: Long = 0) {
        view.alpha = 0f
        view.translationY = view.context.dp(10).toFloat()
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(delay)
            .setDuration(250)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    fun pressBounce(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start()
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                        .setInterpolator(OvershootInterpolator(1.6f)).start()
            }
            false
        }
    }
}

open class BaseActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        configureBars()
    }

    protected open fun configureBars() {
        window.statusBarColor = color(R.color.weilian_background)
        window.navigationBarColor = color(R.color.weilian_nav_bg)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isNight()
        controller.isAppearanceLightNavigationBars = !isNight()
        WindowCompat.setDecorFitsSystemWindows(window, true)
    }

    fun toast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }
}

fun FrameLayout.LayoutParams.full() {
    width = ViewGroup.LayoutParams.MATCH_PARENT
    height = ViewGroup.LayoutParams.MATCH_PARENT
}
