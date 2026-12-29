package com.graficasbk.app.domain.holiday

import java.time.LocalDate
import java.time.YearMonth

enum class HolidayCountry(
    val code: String,
    val displayName: String
) {
    ARGENTINA(code = "AR", displayName = "Argentina");

    companion object {
        fun fromCode(code: String?): HolidayCountry {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ARGENTINA
        }
    }
}

interface HolidayProvider {
    val country: HolidayCountry
    fun holidaysForYear(year: Int): Map<LocalDate, String>
}

internal object EasterCalculator {
    /** Algoritmo gregoriano de Meeus/Jones/Butcher para calcular Domingo de Pascua en cualquier año. */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }
}

object ArgentinaHolidayProvider : HolidayProvider {
    override val country: HolidayCountry = HolidayCountry.ARGENTINA

    override fun holidaysForYear(year: Int): Map<LocalDate, String> {
        val easter = EasterCalculator.easterSunday(year)
        val holidays = linkedMapOf(
            // Inamovibles
            LocalDate.of(year, 1, 1) to "Año Nuevo",
            LocalDate.of(year, 3, 24) to "Día Nacional de la Memoria",
            LocalDate.of(year, 4, 2) to "Día del Veterano y de los Caídos en Malvinas",
            LocalDate.of(year, 5, 1) to "Día del Trabajador",
            LocalDate.of(year, 5, 25) to "Día de la Revolución de Mayo",
            LocalDate.of(year, 6, 20) to "Paso a la Inmortalidad de M. Belgrano",
            LocalDate.of(year, 7, 9) to "Día de la Independencia",
            LocalDate.of(year, 12, 8) to "Inmaculada Concepción de María",
            LocalDate.of(year, 12, 25) to "Navidad",

            // Móviles (Carnaval y Viernes Santo)
            easter.minusDays(48) to "Carnaval",
            easter.minusDays(47) to "Carnaval",
            easter.minusDays(2) to "Viernes Santo",

            // Trasladables (fecha base oficial)
            LocalDate.of(year, 6, 17) to "Paso a la Inmortalidad de M. M. de Güemes",
            LocalDate.of(year, 8, 17) to "Paso a la Inmortalidad de J. de San Martín",
            LocalDate.of(year, 10, 12) to "Día del Respeto a la Diversidad Cultural",
            LocalDate.of(year, 11, 20) to "Día de la Soberanía Nacional"
        )
        return holidays.toSortedMap()
    }
}

object HolidayCalendarRegistry {
    private val providers: Map<HolidayCountry, HolidayProvider> = mapOf(
        HolidayCountry.ARGENTINA to ArgentinaHolidayProvider
    )

    fun providerFor(country: HolidayCountry): HolidayProvider {
        return providers[country] ?: ArgentinaHolidayProvider
    }

    fun holidaysForMonth(
        country: HolidayCountry,
        yearMonth: YearMonth
    ): Map<LocalDate, String> {
        return providerFor(country)
            .holidaysForYear(yearMonth.year)
            .filterKeys { YearMonth.from(it) == yearMonth }
    }

    fun resolveEffectiveHolidays(
        country: HolidayCountry,
        yearMonth: YearMonth,
        addedDates: Set<LocalDate> = emptySet(),
        removedDates: Set<LocalDate> = emptySet()
    ): Map<LocalDate, String> {
        val result = holidaysForMonth(country, yearMonth)
            .filterKeys { it !in removedDates }
            .toMutableMap()

        addedDates
            .filter { YearMonth.from(it) == yearMonth }
            .forEach { customDate ->
                result.putIfAbsent(customDate, "Feriado personalizado")
            }

        return result.toSortedMap()
    }
}