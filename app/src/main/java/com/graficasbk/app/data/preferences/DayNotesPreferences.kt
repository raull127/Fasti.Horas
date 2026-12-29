package com.graficasbk.app.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.util.Locale

class DayNotesPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _allNotes = MutableStateFlow(readAllNotes())
    val allNotes: StateFlow<Map<String, String>> = _allNotes.asStateFlow()

    fun saveNote(legajo: String, date: LocalDate, noteText: String) {
        val cleanText = noteText.trim()
        val key = buildKey(legajo, date)
        if (cleanText.isEmpty()) {
            deleteNote(legajo, date)
            return
        }
        prefs.edit().putString(key, cleanText).apply()
        _allNotes.value = _allNotes.value + (key to cleanText)
    }

    fun deleteNote(legajo: String, date: LocalDate) {
        val key = buildKey(legajo, date)
        prefs.edit().remove(key).apply()
        _allNotes.value = _allNotes.value - key
    }

    fun notesForLegajo(
        snapshot: Map<String, String>,
        legajo: String
    ): Map<LocalDate, String> {
        val prefix = "${normalizeLegajo(legajo)}|"
        if (prefix == "|") return emptyMap()

        val result = linkedMapOf<LocalDate, String>()
        for ((key, value) in snapshot) {
            if (key.startsWith(prefix) && value.isNotBlank()) {
                val datePart = key.removePrefix(prefix)
                val parsedDate = runCatching { LocalDate.parse(datePart) }.getOrNull()
                if (parsedDate != null) {
                    result[parsedDate] = value
                }
            }
        }
        return result
    }

    private fun readAllNotes(): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for ((key, rawValue) in prefs.all) {
            val text = (rawValue as? String)?.trim().orEmpty()
            if (text.isNotEmpty()) {
                result[key] = text
            }
        }
        return result
    }

    private fun buildKey(legajo: String, date: LocalDate): String {
        return "${normalizeLegajo(legajo)}|$date"
    }

    private fun normalizeLegajo(legajo: String): String {
        return legajo.trim().uppercase(Locale.ROOT)
    }

    companion object {
        private const val PREFS_NAME = "graficasbk_day_notes_prefs"
    }
}