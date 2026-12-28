package com.graficasbk.app.data.preferences

import android.content.Context
import java.time.LocalDate

interface ManualShiftStore {
    fun isManual(legajo: String, date: LocalDate): Boolean
    fun markManual(legajo: String, date: LocalDate)
    fun clearManual(legajo: String, date: LocalDate)
}

class ManualShiftPreferences(context: Context) : ManualShiftStore {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    override fun isManual(legajo: String, date: LocalDate): Boolean {
        val key = buildKey(legajo, date) ?: return false
        return readKeys().contains(key)
    }

    override fun markManual(legajo: String, date: LocalDate) {
        val key = buildKey(legajo, date) ?: return
        val updated = readKeys().toMutableSet()
        if (updated.add(key)) {
            prefs.edit().putStringSet(KEY_MANUAL_SHIFTS, updated).apply()
        }
    }

    override fun clearManual(legajo: String, date: LocalDate) {
        val key = buildKey(legajo, date) ?: return
        val updated = readKeys().toMutableSet()
        if (updated.remove(key)) {
            prefs.edit().putStringSet(KEY_MANUAL_SHIFTS, updated).apply()
        }
    }

    private fun readKeys(): Set<String> {
        // Siempre devolvemos copia inmutable (Android recomienda no mutar el set de SharedPreferences)
        return prefs.getStringSet(KEY_MANUAL_SHIFTS, emptySet())?.toSet() ?: emptySet()
    }

    private fun buildKey(legajo: String, date: LocalDate): String? {
        val norm = legajo.trim().uppercase()
        if (norm.isEmpty()) return null
        return "$norm|$date"
    }

    companion object {
        private const val PREFS_NAME = "graficasbk_manual_shifts_prefs"
        private const val KEY_MANUAL_SHIFTS = "manual_shift_keys"
    }
}