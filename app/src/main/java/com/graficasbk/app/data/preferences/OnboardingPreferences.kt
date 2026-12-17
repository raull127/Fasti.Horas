package com.graficasbk.app.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TutorialTab(val label: String, val description: String) {
    HOME("Inicio", "Botón + Cargar, Alertas y Menú"),
    CALENDAR("Mi Calendario", "Opciones del día"),
    TEAM("Equipo", "Opciones de la planilla"),
    STATS("Datos", "Compartir y respaldar datos")
}

enum class TutorialTip(val tab: TutorialTab) {
    HOME_FAB_HINT(TutorialTab.HOME),
    HOME_FAB_MENU(TutorialTab.HOME),
    HOME_NOTIFICATIONS(TutorialTab.HOME),
    CALENDAR_EDIT_CARD(TutorialTab.CALENDAR),
    TEAM_SCAN_AND_PHOTO(TutorialTab.TEAM),
    STATS_BACKUP_CARD(TutorialTab.STATS)
}

class OnboardingPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _dismissedKeys = MutableStateFlow(readDismissedSet())
    val dismissedKeys: StateFlow<Set<String>> = _dismissedKeys.asStateFlow()

    fun isTipVisible(dismissed: Set<String>, legajo: String, tip: TutorialTip): Boolean {
        val key = buildKey(legajo, tip) ?: return false
        return key !in dismissed
    }

    fun isTabEnabled(dismissed: Set<String>, legajo: String, tab: TutorialTab): Boolean {
        val tipsForTab = TutorialTip.entries.filter { it.tab == tab }
        return tipsForTab.any { tip -> isTipVisible(dismissed, legajo, tip) }
    }

    fun dismissTip(legajo: String, tip: TutorialTip) {
        val key = buildKey(legajo, tip) ?: return
        val updated = _dismissedKeys.value + key
        saveSet(updated)
    }

    fun dismissTips(legajo: String, tips: List<TutorialTip>) {
        val keys = tips.mapNotNull { buildKey(legajo, it) }.toSet()
        if (keys.isEmpty()) return
        saveSet(_dismissedKeys.value + keys)
    }

    fun setTabTutorialsEnabled(legajo: String, tab: TutorialTab, enabled: Boolean) {
        val keysForTab = TutorialTip.entries
            .filter { it.tab == tab }
            .mapNotNull { buildKey(legajo, it) }
            .toSet()
        if (keysForTab.isEmpty()) return

        val updated = if (enabled) {
            _dismissedKeys.value - keysForTab
        } else {
            _dismissedKeys.value + keysForTab
        }
        saveSet(updated)
    }

    private fun buildKey(legajo: String, tip: TutorialTip): String? {
        val norm = legajo.trim().uppercase()
        if (norm.isEmpty()) return null
        return "$norm:${tip.name}"
    }

    private fun saveSet(updated: Set<String>) {
        prefs.edit().putStringSet(KEY_DISMISSED_TIPS, updated).apply()
        _dismissedKeys.value = updated
    }

    private fun readDismissedSet(): Set<String> {
        return prefs.getStringSet(KEY_DISMISSED_TIPS, emptySet())
            ?.toSet()
            ?: emptySet()
    }

    companion object {
        private const val PREFS_NAME = "graficasbk_onboarding_prefs"
        private const val KEY_DISMISSED_TIPS = "dismissed_tutorial_tips"
    }
}