package com.graficasbk.app.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationSettings(
    val todayReminderEnabled: Boolean = false,
    val todayReminderHour: Int = 8,
    val todayReminderMinute: Int = 0,
    val tomorrowReminderEnabled: Boolean = false,
    val tomorrowReminderHour: Int = 21,
    val tomorrowReminderMinute: Int = 0
)

class NotificationPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<NotificationSettings> = _settings.asStateFlow()

    fun getCurrentSettings(): NotificationSettings = _settings.value

    fun setTodayReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TODAY_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(todayReminderEnabled = enabled)
    }

    fun setTodayReminderTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_TODAY_HOUR, safeHour)
            .putInt(KEY_TODAY_MINUTE, safeMinute)
            .apply()
        _settings.value = _settings.value.copy(
            todayReminderHour = safeHour,
            todayReminderMinute = safeMinute
        )
    }

    fun setTomorrowReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TOMORROW_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(tomorrowReminderEnabled = enabled)
    }

    fun setTomorrowReminderTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_TOMORROW_HOUR, safeHour)
            .putInt(KEY_TOMORROW_MINUTE, safeMinute)
            .apply()
        _settings.value = _settings.value.copy(
            tomorrowReminderHour = safeHour,
            tomorrowReminderMinute = safeMinute
        )
    }

    private fun readSettings(): NotificationSettings {
        return NotificationSettings(
            todayReminderEnabled = prefs.getBoolean(KEY_TODAY_ENABLED, false),
            todayReminderHour = prefs.getInt(KEY_TODAY_HOUR, 8),
            todayReminderMinute = prefs.getInt(KEY_TODAY_MINUTE, 0),
            tomorrowReminderEnabled = prefs.getBoolean(KEY_TOMORROW_ENABLED, false),
            tomorrowReminderHour = prefs.getInt(KEY_TOMORROW_HOUR, 21),
            tomorrowReminderMinute = prefs.getInt(KEY_TOMORROW_MINUTE, 0)
        )
    }

    companion object {
        private const val PREFS_NAME = "graficasbk_notification_prefs"
        private const val KEY_TODAY_ENABLED = "today_enabled"
        private const val KEY_TODAY_HOUR = "today_hour"
        private const val KEY_TODAY_MINUTE = "today_minute"
        private const val KEY_TOMORROW_ENABLED = "tomorrow_enabled"
        private const val KEY_TOMORROW_HOUR = "tomorrow_hour"
        private const val KEY_TOMORROW_MINUTE = "tomorrow_minute"
    }
}