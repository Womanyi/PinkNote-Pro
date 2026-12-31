package com.manyi.pinknotepro.ui

import android.content.Context
import android.content.res.Configuration
import com.manyi.pinknotepro.data.Repository
import com.manyi.pinknotepro.data.Settings
import com.manyi.pinknotepro.ui.design.BaseActivity
import com.manyi.pinknotepro.ui.design.color
import com.manyi.pinknotepro.ui.design.isNight

/**
 * 微涟 M3 基础页面：
 * - attachBaseContext 阶段应用界面缩放 / 字体缩放（与设置同步）
 * - onResume 检测缩放变化后自动 recreate
 * - 状态栏/导航栏颜色与深浅图标跟随主题
 */
abstract class PinkBaseActivity : BaseActivity() {

    protected var appliedUi: Int = 100
        private set
    protected var appliedFont: Int = 100
        private set

    override fun attachBaseContext(newBase: Context) {
        val s = Repository.readSettingsRaw(newBase)
        appliedUi = UiScale.clampUi(s.uiScale)
        appliedFont = UiScale.clampFont(s.fontScale)
        super.attachBaseContext(UiScale.wrap(newBase, appliedUi, appliedFont))
    }

    protected fun repo(): Repository = Repository.get(this)

    protected fun settings(): Settings = repo().settings()

    protected fun palette(): Palette = Palette.of(this)

    override fun onResume() {
        super.onResume()
        val s = settings()
        if (UiScale.clampUi(s.uiScale) != appliedUi || UiScale.clampFont(s.fontScale) != appliedFont) {
            recreate()
        }
    }

    protected fun applyThemeMode(mode: Int) {
        val night = when (mode) {
            Settings.THEME_LIGHT -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            Settings.THEME_DARK -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        if (androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode() != night) {
            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(night)
        }
    }

    override fun configureBars() {
        window.statusBarColor = color(com.manyi.pinknotepro.R.color.weilian_background)
        window.navigationBarColor = color(com.manyi.pinknotepro.R.color.weilian_nav_bg)
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isNight()
        controller.isAppearanceLightNavigationBars = !isNight()
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, true)
    }

    /** 进入编辑页的右滑入场转场。 */
    protected fun slideIn() {
        overridePendingTransition(com.manyi.pinknotepro.R.anim.slide_in_right, com.manyi.pinknotepro.R.anim.fade_out_slight)
    }

    /** 退出时反向转场。 */
    protected fun slideOut() {
        overridePendingTransition(com.manyi.pinknotepro.R.anim.fade_in_slight, com.manyi.pinknotepro.R.anim.slide_out_right)
    }
}
