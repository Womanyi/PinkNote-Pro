package com.manyi.pinknotepro

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.manyi.pinknotepro.data.Repository
import com.manyi.pinknotepro.data.Settings
import com.manyi.pinknotepro.util.CrashGuard

class PinkNoteApp : Application() {

    override fun onCreate() {
        super.onCreate()
        runCatching { CrashGuard.install(this) }
        val s = runCatching { Repository.get(this).settings() }.getOrElse { Settings() }
        applyThemeMode(s.themeMode)
    }

    companion object {
        fun applyThemeMode(mode: Int) {
            val night = when (mode) {
                Settings.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                Settings.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            if (AppCompatDelegate.getDefaultNightMode() != night) {
                AppCompatDelegate.setDefaultNightMode(night)
            }
        }
    }
}
