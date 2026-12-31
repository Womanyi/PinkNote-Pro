package com.manyi.pinknotepro.ui

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import com.manyi.pinknotepro.R
import com.manyi.pinknotepro.data.Backgrounds
import com.manyi.pinknotepro.data.Settings

/** 从微涟 M3 资源解析出的调色板（随系统夜间模式自动取 values / values-night 的值）。 */
data class Palette(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val onSecondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val background: Int,
    val onBackground: Int,
    val surface: Int,
    val onSurface: Int,
    val surfaceVariant: Int,
    val onSurfaceVariant: Int,
    val container: Int,
    val containerHigh: Int,
    val outline: Int,
    val outlineVariant: Int,
    val success: Int,
    val warning: Int,
    val error: Int,
    val onError: Int,
    val errorContainer: Int,
    val scrim: Int,
    val navBg: Int,
    val navSelected: Int,
    val iconMuted: Int,
    val codeBg: Int,
    val headerStart: Int,
    val headerEnd: Int,
    val white: Int,
    val black: Int,
    val isNight: Boolean,
) {
    /** 品牌渐变头两色：受「背景」设置影响。 */
    fun headerFor(settings: Settings): Pair<Int, Int> =
        Backgrounds.headerColors(settings.backgroundId, isNight, headerStart, headerEnd)

    companion object {
        fun of(context: Context): Palette {
            fun c(id: Int): Int = ContextCompat.getColor(context, id)
            val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return Palette(
                primary = c(R.color.weilian_primary),
                onPrimary = c(R.color.weilian_on_primary),
                primaryContainer = c(R.color.weilian_primary_container),
                onPrimaryContainer = c(R.color.weilian_on_primary_container),
                secondary = c(R.color.weilian_secondary),
                onSecondary = c(R.color.weilian_on_secondary),
                secondaryContainer = c(R.color.weilian_secondary_container),
                onSecondaryContainer = c(R.color.weilian_on_secondary_container),
                tertiary = c(R.color.weilian_tertiary),
                background = c(R.color.weilian_background),
                onBackground = c(R.color.weilian_on_background),
                surface = c(R.color.weilian_surface),
                onSurface = c(R.color.weilian_on_surface),
                surfaceVariant = c(R.color.weilian_surface_variant),
                onSurfaceVariant = c(R.color.weilian_on_surface_variant),
                container = c(R.color.weilian_surface_container),
                containerHigh = c(R.color.weilian_surface_container_high),
                outline = c(R.color.weilian_outline),
                outlineVariant = c(R.color.weilian_outline_variant),
                success = c(R.color.weilian_success),
                warning = c(R.color.weilian_warning),
                error = c(R.color.weilian_error),
                onError = c(R.color.weilian_on_error),
                errorContainer = c(R.color.weilian_error_container),
                scrim = c(R.color.weilian_scrim),
                navBg = c(R.color.weilian_nav_bg),
                navSelected = c(R.color.weilian_nav_selected),
                iconMuted = c(R.color.weilian_icon_muted),
                codeBg = c(R.color.weilian_code_bg),
                headerStart = c(R.color.weilian_header_start),
                headerEnd = c(R.color.weilian_header_end),
                white = c(R.color.weilian_white),
                black = c(R.color.weilian_black),
                isNight = night,
            )
        }

        /** 文件夹 / 类型配色（与微涟色系一致）。 */
        fun accentFor(key: String): Int = when (key) {
            "pink" -> 0xFFFA709E.toInt()
            "violet" -> 0xFF8B72F7.toInt()
            "mint" -> 0xFF3EAE9B.toInt()
            "amber" -> 0xFFE09231.toInt()
            "sky" -> 0xFF518FCE.toInt()
            "rose" -> 0xFFD65D8A.toInt()
            else -> 0xFFFA709E.toInt()
        }
    }
}
