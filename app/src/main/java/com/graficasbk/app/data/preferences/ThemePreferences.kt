package com.graficasbk.app.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

class ThemePreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _glowEnabled = MutableStateFlow(readGlowEnabled())
    val glowEnabled: StateFlow<Boolean> = _glowEnabled.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setGlowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GLOW_ENABLED, enabled).apply()
        _glowEnabled.value = enabled
    }

    private fun readThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        return runCatching { AppThemeMode.valueOf(raw ?: AppThemeMode.SYSTEM.name) }
            .getOrDefault(AppThemeMode.SYSTEM)
    }

    private fun readGlowEnabled(): Boolean =
        prefs.getBoolean(KEY_GLOW_ENABLED, true)

    companion object {
        private const val PREFS_NAME = "graficasbk_theme_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_GLOW_ENABLED = "atmospheric_glow_enabled"
    }
}