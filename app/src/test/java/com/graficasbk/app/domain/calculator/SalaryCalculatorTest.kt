package com.graficasbk.app.domain.calculator

import com.graficasbk.app.domain.holiday.ArgentinaHolidayProvider
import com.graficasbk.app.domain.holiday.HolidayCalendarRegistry
import com.graficasbk.app.domain.holiday.HolidayCountry
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class SalaryCalculatorTest {

    private fun shift(
        date: LocalDate,
        start: LocalTime?,
        end: LocalTime?,
        status: ShiftStatus = ShiftStatus.WORKING
    ): WorkShift = WorkShift(
        date = date,
        employeeLegajo = "B00001",
        status = status,
        startTime = start,
        endTime = end
    )

    @Test
    fun calculateNightMinutes_handlesDaytimeMixedMidnightCrossingAndEarlyMorning() {
        val date = LocalDate.of(2026, 12, 10)

        assertEquals(0L, SalaryCalculator.calculateNightMinutes(shift(date, LocalTime.of(6, 0), LocalTime.of(14, 0))))
        assertEquals(30L, SalaryCalculator.calculateNightMinutes(shift(date, LocalTime.of(5, 30), LocalTime.of(11, 0))))
        assertEquals(120L, SalaryCalculator.calculateNightMinutes(shift(date, LocalTime.of(18, 0), LocalTime.of(23, 0))))
        assertEquals(300L, SalaryCalculator.calculateNightMinutes(shift(date, LocalTime.of(20, 0), LocalTime.of(2, 0))))
        assertEquals(360L, SalaryCalculator.calculateNightMinutes(shift(date, LocalTime.of(22, 0), LocalTime.of(4, 0))))
        assertEquals(480L, SalaryCalculator.calculateNightMinutes(shift(date, LocalTime.of(22, 0), LocalTime.of(7, 0))))
        assertEquals(300L, SalaryCalculator.calculateNightMinutes(shift(date, LocalTime.of(0, 0), LocalTime.of(5, 0))))
        assertEquals(0L, SalaryCalculator.calculateNightMinutes(shift(date, null, null, ShiftStatus.OFF)))
    }

    @Test
    fun calculateForMonth_matchesBaseAndAttendanceExampleAndFortnightSum() {
        val month = YearMonth.of(2026, 12)
        val shifts = listOf(
            shift(LocalDate.of(2026, 12, 3), LocalTime.of(9, 0), LocalTime.of(14, 0)),  // 5h (1.ª Q)
            shift(LocalDate.of(2026, 12, 10), LocalTime.of(9, 0), LocalTime.of(14, 0)), // 5h (1.ª Q)
            shift(LocalDate.of(2026, 12, 20), LocalTime.of(9, 0), LocalTime.of(14, 0))  // 5h (2.ª Q)
        )
        val config = SalaryConfig(
            hourlyRate = 8_500.0,
            attendanceEnabled = true,
            seniorityPercent = 0.0,
            deductionsPercent = 0.0
        )

        val result = SalaryCalculator.calculateForMonth(shifts, month, config)

        assertEquals(85_000.0, result.firstFortnight.basePay, 0.01)
        assertEquals(96_900.0, result.firstFortnight.estimatedNet, 0.01)

        assertEquals(42_500.0, result.secondFortnight.basePay, 0.01)
        assertEquals(48_450.0, result.secondFortnight.estimatedNet, 0.01)

        assertEquals(127_500.0, result.monthly.basePay, 0.01)
        assertEquals(17_850.0, result.monthly.attendanceBonus, 0.01)
        assertEquals(145_350.0, result.monthly.estimatedNet, 0.01)
        assertEquals(
            result.monthly.estimatedNet,
            result.firstFortnight.estimatedNet + result.secondFortnight.estimatedNet,
            0.01
        )
    }

    @Test
    fun calculateForMonth_appliesArgentinaHoliday150PercentExtraOnTopOfNormalHours() {
        val month = YearMonth.of(2026, 12)
        val shifts = listOf(
            // 25/12 Navidad (feriado nacional inamovible de Argentina)
            shift(LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), LocalTime.of(17, 0))
        )
        val config = SalaryConfig(
            hourlyRate = 1_000.0,
            holidayExtraPercent = 150.0,
            attendanceEnabled = false,
            seniorityPercent = 0.0,
            deductionsPercent = 0.0
        )

        val result = SalaryCalculator.calculateForMonth(shifts, month, config)

        assertEquals(1, result.monthly.holidayWorkedDays)
        assertEquals(480L, result.monthly.holidayMinutes)
        assertEquals(8_000.0, result.monthly.basePay, 0.01)
        assertEquals(12_000.0, result.monthly.holidayBonus, 0.01)
        assertEquals(20_000.0, result.monthly.estimatedNet, 0.01)
    }

    @Test
    fun calculateForMonth_addsNightHoursBonusUsingConfiguredNightRate() {
        val month = YearMonth.of(2026, 12)
        val shifts = listOf(
            // 20:00 -> 02:00 = 6h totales, 5h nocturnas (21:00..02:00)
            shift(LocalDate.of(2026, 12, 10), LocalTime.of(20, 0), LocalTime.of(2, 0))
        )
        val config = SalaryConfig(
            hourlyRate = 1_000.0,
            nightHourlyRate = 736.33,
            attendanceEnabled = false,
            seniorityPercent = 0.0,
            deductionsPercent = 0.0
        )

        val result = SalaryCalculator.calculateForMonth(shifts, month, config)

        assertEquals(300L, result.monthly.nightMinutes)
        assertEquals(6_000.0, result.monthly.basePay, 0.01)
        assertEquals(3_681.65, result.monthly.nightBonus, 0.01)
        assertEquals(9_681.65, result.monthly.estimatedNet, 0.01)
    }

    @Test
    fun calculateForMonth_appliesSeniorityAttendanceOnGrossAndDeductionsAtEnd() {
        val month = YearMonth.of(2026, 12)
        val shifts = listOf(
            shift(LocalDate.of(2026, 12, 10), LocalTime.of(9, 0), LocalTime.of(19, 0)) // 10h
        )
        val config = SalaryConfig(
            hourlyRate = 1_000.0,
            seniorityPercent = 10.0,
            attendanceEnabled = true,
            deductionsPercent = 20.0
        )

        val result = SalaryCalculator.calculateForMonth(shifts, month, config)

        assertEquals(10_000.0, result.monthly.basePay, 0.01)
        assertEquals(1_000.0, result.monthly.seniorityBonus, 0.01)
        assertEquals(11_000.0, result.monthly.grossBeforeAttendance, 0.01)
        assertEquals(1_540.0, result.monthly.attendanceBonus, 0.01)
        assertEquals(12_540.0, result.monthly.totalGross, 0.01)
        assertEquals(2_508.0, result.monthly.deductionsAmount, 0.01)
        assertEquals(10_032.0, result.monthly.estimatedNet, 0.01)
    }

    @Test
    fun argentinaHolidayProvider_calculatesDynamicEasterCarnivalAndGoodFridayAndSupportsOverrides() {
        val holidays2026 = ArgentinaHolidayProvider.holidaysForYear(2026)
        assertTrue(LocalDate.of(2026, 2, 16) in holidays2026) // Carnaval lunes
        assertTrue(LocalDate.of(2026, 2, 17) in holidays2026) // Carnaval martes
        assertTrue(LocalDate.of(2026, 4, 3) in holidays2026)  // Viernes Santo
        assertTrue(LocalDate.of(2026, 12, 25) in holidays2026)

        val holidays2025 = ArgentinaHolidayProvider.holidaysForYear(2025)
        assertTrue(LocalDate.of(2025, 4, 18) in holidays2025) // Viernes Santo 2025

        val effectiveDec2026 = HolidayCalendarRegistry.resolveEffectiveHolidays(
            country = HolidayCountry.ARGENTINA,
            yearMonth = YearMonth.of(2026, 12),
            addedDates = setOf(LocalDate.of(2026, 12, 24)),
            removedDates = setOf(LocalDate.of(2026, 12, 8))
        )
        assertTrue(LocalDate.of(2026, 12, 24) in effectiveDec2026)
        assertTrue(LocalDate.of(2026, 12, 25) in effectiveDec2026)
        assertFalse(LocalDate.of(2026, 12, 8) in effectiveDec2026)
    }

    @Test
    fun formatters_formatArgentinePesosRatesAndPercentsCleanly() {
        assertEquals("$145.350", SalaryCalculator.formatPesos(145_350.0))
        assertEquals("$8.500", SalaryCalculator.formatRate(8_500.0))
        assertEquals("$736,33", SalaryCalculator.formatRate(736.33))
        assertEquals("150%", SalaryCalculator.formatPercent(150.0))
        assertEquals("14,5%", SalaryCalculator.formatPercent(14.5))
    }
}