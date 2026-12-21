package com.graficasbk.app.data.preferences

import android.content.Context
import com.graficasbk.app.domain.calculator.SalaryConfig
import com.graficasbk.app.domain.holiday.HolidayCountry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

class SalaryPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<SalaryConfig> = _config.asStateFlow()

    fun getCurrentConfig(): SalaryConfig = _config.value

    fun saveConfig(newConfig: SalaryConfig) {
        val sanitized = newConfig.copy(
            hourlyRate = newConfig.hourlyRate.coerceAtLeast(0.0),
            nightHourlyRate = newConfig.nightHourlyRate.coerceAtLeast(0.0),
            holidayExtraPercent = newConfig.holidayExtraPercent.coerceAtLeast(0.0),
            seniorityPercent = newConfig.seniorityPercent.coerceAtLeast(0.0),
            deductionsPercent = newConfig.deductionsPercent.coerceIn(0.0, 100.0)
        )
        prefs.edit()
            .putString(KEY_HOURLY_RATE, sanitized.hourlyRate.toString())
            .putString(KEY_NIGHT_HOURLY_RATE, sanitized.nightHourlyRate.toString())
            .putString(KEY_HOLIDAY_EXTRA_PERCENT, sanitized.holidayExtraPercent.toString())
            .putBoolean(KEY_ATTENDANCE_ENABLED, sanitized.attendanceEnabled)
            .putString(KEY_SENIORITY_PERCENT, sanitized.seniorityPercent.toString())
            .putString(KEY_DEDUCTIONS_PERCENT, sanitized.deductionsPercent.toString())
            .putString(KEY_COUNTRY_CODE, sanitized.country.code)
            .putStringSet(KEY_CUSTOM_HOLIDAYS, sanitized.customHolidayDates.map { it.toString() }.toSet())
            .putStringSet(KEY_EXCLUDED_HOLIDAYS, sanitized.excludedHolidayDates.map { it.toString() }.toSet())
            .apply()
        _config.value = sanitized
    }

    private fun readConfig(): SalaryConfig {
        return SalaryConfig(
            hourlyRate = readDouble(KEY_HOURLY_RATE, 0.0),
            nightHourlyRate = readDouble(KEY_NIGHT_HOURLY_RATE, SalaryConfig.DEFAULT_NIGHT_HOURLY_RATE),
            holidayExtraPercent = readDouble(KEY_HOLIDAY_EXTRA_PERCENT, SalaryConfig.DEFAULT_HOLIDAY_EXTRA_PERCENT),
            attendanceEnabled = prefs.getBoolean(KEY_ATTENDANCE_ENABLED, true),
            seniorityPercent = readDouble(KEY_SENIORITY_PERCENT, SalaryConfig.DEFAULT_SENIORITY_PERCENT),
            deductionsPercent = readDouble(KEY_DEDUCTIONS_PERCENT, SalaryConfig.DEFAULT_DEDUCTIONS_PERCENT),
            country = HolidayCountry.fromCode(prefs.getString(KEY_COUNTRY_CODE, HolidayCountry.ARGENTINA.code)),
            customHolidayDates = readDateSet(KEY_CUSTOM_HOLIDAYS),
            excludedHolidayDates = readDateSet(KEY_EXCLUDED_HOLIDAYS)
        )
    }

    private fun readDouble(key: String, defaultValue: Double): Double {
        return prefs.getString(key, null)?.toDoubleOrNull() ?: defaultValue
    }

    private fun readDateSet(key: String): Set<LocalDate> {
        return prefs.getStringSet(key, emptySet())
            .orEmpty()
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .toSet()
    }

    companion object {
        private const val PREFS_NAME = "graficasbk_salary_prefs"
        private const val KEY_HOURLY_RATE = "hourly_rate"
        private const val KEY_NIGHT_HOURLY_RATE = "night_hourly_rate"
        private const val KEY_HOLIDAY_EXTRA_PERCENT = "holiday_extra_percent"
        private const val KEY_ATTENDANCE_ENABLED = "attendance_enabled"
        private const val KEY_SENIORITY_PERCENT = "seniority_percent"
        private const val KEY_DEDUCTIONS_PERCENT = "deductions_percent"
        private const val KEY_COUNTRY_CODE = "holiday_country_code"
        private const val KEY_CUSTOM_HOLIDAYS = "custom_holiday_dates"
        private const val KEY_EXCLUDED_HOLIDAYS = "excluded_holiday_dates"
    }
}