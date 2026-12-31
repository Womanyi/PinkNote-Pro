package com.manyi.pinknotepro.ui

import android.content.Context
import android.content.res.Configuration
import com.manyi.pinknotepro.data.Settings

/**
 * 界面缩放 + 字体缩放（真实生效，70%–150% / 70%–180%）。
 * 原理：基于原配置派生 densityDpi（uiScale）与 fontScale，createConfigurationContext 返回新 Context。
 */
object UiScale {

    fun clampUi(percent: Int): Int = percent.coerceIn(Settings.MIN_UI_SCALE, Settings.MAX_UI_SCALE)

    fun clampFont(percent: Int): Int = percent.coerceIn(Settings.MIN_FONT_SCALE, Settings.MAX_FONT_SCALE)

    fun wrap(base: Context, uiPercent: Int, fontPercent: Int): Context {
        val ui = clampUi(uiPercent)
        val font = clampFont(fontPercent)
        if (ui == 100 && font == 100) return base
        return try {
            val baseCfg = base.resources.configuration
            val cfg = Configuration(baseCfg)
            val baseDpi = baseCfg.densityDpi.takeIf { it > 0 } ?: base.resources.displayMetrics.densityDpi
            cfg.densityDpi = ((baseDpi * ui) / 100f).toInt().coerceIn(72, 4800)
            val baseFont = baseCfg.fontScale.takeIf { it > 0.05f } ?: 1f
            cfg.fontScale = (baseFont * font / 100f).coerceIn(0.4f, 2.4f)
            base.createConfigurationContext(cfg)
        } catch (e: Exception) {
            base
        }
    }
}
