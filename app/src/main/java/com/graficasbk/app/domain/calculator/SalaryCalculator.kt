package com.graficasbk.app.domain.calculator

import com.graficasbk.app.domain.holiday.HolidayCalendarRegistry
import com.graficasbk.app.domain.holiday.HolidayCountry
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class SalaryConfig(
    val hourlyRate: Double = 0.0,
    val nightHourlyRate: Double = DEFAULT_NIGHT_HOURLY_RATE,
    val holidayExtraPercent: Double = DEFAULT_HOLIDAY_EXTRA_PERCENT,
    val attendanceEnabled: Boolean = true,
    val attendancePercent: Double = DEFAULT_ATTENDANCE_PERCENT,
    val seniorityPercent: Double = DEFAULT_SENIORITY_PERCENT,
    val deductionsPercent: Double = DEFAULT_DEDUCTIONS_PERCENT,
    val country: HolidayCountry = HolidayCountry.ARGENTINA,
    val customHolidayDates: Set<LocalDate> = emptySet(),
    val excludedHolidayDates: Set<LocalDate> = emptySet()
) {
    companion object {
        const val DEFAULT_NIGHT_HOURLY_RATE = 736.33
        const val DEFAULT_HOLIDAY_EXTRA_PERCENT = 150.0
        const val DEFAULT_ATTENDANCE_PERCENT = 14.0
        const val DEFAULT_SENIORITY_PERCENT = 3.0
        const val DEFAULT_DEDUCTIONS_PERCENT = 21.0
    }
}

data class SalaryBreakdown(
    val totalMinutes: Long,
    val nightMinutes: Long,
    val holidayMinutes: Long,
    val holidayWorkedDays: Int,
    val basePay: Double,
    val nightBonus: Double,
    val holidayBonus: Double,
    val seniorityBonus: Double,
    val grossBeforeAttendance: Double,
    val attendanceBonus: Double,
    val totalGross: Double,
    val deductionsAmount: Double,
    val estimatedNet: Double
)

data class MonthlySalaryBreakdown(
    val yearMonth: YearMonth,
    val monthly: SalaryBreakdown,
    val firstFortnight: SalaryBreakdown,
    val secondFortnight: SalaryBreakdown,
    val effectiveHolidays: Map<LocalDate, String>,
    val workedDatesInMonth: List<LocalDate>
)

object SalaryCalculator {

    private val argentineSymbols = DecimalFormatSymbols(Locale.forLanguageTag("es-AR")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    /**
     * Calcula los minutos trabajados dentro de la franja nocturna 21:00 a 06:00,
     * soportando horarios diurnos, de madrugada y con cruce de medianoche.
     */
    fun calculateNightMinutes(shift: WorkShift): Long {
        if (shift.status != ShiftStatus.WORKING) return 0L
        val start = shift.startTime ?: return 0L
        val end = shift.endTime ?: return 0L
        if (ShiftHoursCalculator.calculateShiftMinutes(shift) <= 0L) return 0L

        val startMin = start.hour * 60L + start.minute
        val rawEndMin = end.hour * 60L + end.minute
        val endMin = if (rawEndMin > startMin) rawEndMin else rawEndMin + 1_440L

        // Ventanas nocturnas [00:00..06:00], [21:00..06:00+1d] y [21:00+1d..24:00+1d]
        val earlyMorningOverlap = overlapMinutes(startMin, endMin, 0L, 360L)
        val nightToNextMorningOverlap = overlapMinutes(startMin, endMin, 1_260L, 1_800L)
        val nextNightOverlap = overlapMinutes(startMin, endMin, 2_700L, 2_880L)

        return earlyMorningOverlap + nightToNextMorningOverlap + nextNightOverlap
    }

    fun calculateForPeriod(
        shifts: List<WorkShift>,
        config: SalaryConfig,
        holidayDates: Set<LocalDate>
    ): SalaryBreakdown {
        val safeHourlyRate = config.hourlyRate.coerceAtLeast(0.0)
        val safeNightRate = config.nightHourlyRate.coerceAtLeast(0.0)
        val safeHolidayPercent = config.holidayExtraPercent.coerceAtLeast(0.0)
        val safeSeniorityPercent = config.seniorityPercent.coerceAtLeast(0.0)
        val safeAttendancePercent = config.attendancePercent.coerceAtLeast(0.0)
        val safeDeductionsPercent = config.deductionsPercent.coerceIn(0.0, 100.0)

        var totalMinutes = 0L
        var nightMinutes = 0L
        var holidayMinutes = 0L
        var holidayWorkedDays = 0

        for (shift in shifts) {
            if (shift.status != ShiftStatus.WORKING) continue
            val minutes = ShiftHoursCalculator.calculateShiftMinutes(shift)
            if (minutes <= 0L) continue

            totalMinutes += minutes
            nightMinutes += calculateNightMinutes(shift)

            if (shift.date in holidayDates) {
                holidayMinutes += minutes
                holidayWorkedDays++
            }
        }

        val basePay = (totalMinutes / 60.0) * safeHourlyRate
        val nightBonus = (nightMinutes / 60.0) * safeNightRate
        // El adicional por feriado (ej. 150% del valor normal) se suma a las horas normales ya contadas en basePay
        val holidayBonus = (holidayMinutes / 60.0) * safeHourlyRate * (safeHolidayPercent / 100.0)

        val remunerativeSubtotal = basePay + nightBonus + holidayBonus
        val seniorityBonus = remunerativeSubtotal * (safeSeniorityPercent / 100.0)
        val grossBeforeAttendance = remunerativeSubtotal + seniorityBonus

        val attendanceBonus = if (config.attendanceEnabled) {
            grossBeforeAttendance * (safeAttendancePercent / 100.0)
        } else {
            0.0
        }

        val totalGross = grossBeforeAttendance + attendanceBonus
        val deductionsAmount = totalGross * (safeDeductionsPercent / 100.0)
        val estimatedNet = (totalGross - deductionsAmount).coerceAtLeast(0.0)

        return SalaryBreakdown(
            totalMinutes = totalMinutes,
            nightMinutes = nightMinutes,
            holidayMinutes = holidayMinutes,
            holidayWorkedDays = holidayWorkedDays,
            basePay = basePay,
            nightBonus = nightBonus,
            holidayBonus = holidayBonus,
            seniorityBonus = seniorityBonus,
            grossBeforeAttendance = grossBeforeAttendance,
            attendanceBonus = attendanceBonus,
            totalGross = totalGross,
            deductionsAmount = deductionsAmount,
            estimatedNet = estimatedNet
        )
    }

    fun calculateForMonth(
        shifts: List<WorkShift>,
        yearMonth: YearMonth,
        config: SalaryConfig
    ): MonthlySalaryBreakdown {
        val monthShifts = shifts.filter { YearMonth.from(it.date) == yearMonth }
        val firstFortnightShifts = monthShifts.filter { it.date.dayOfMonth <= 15 }
        val secondFortnightShifts = monthShifts.filter { it.date.dayOfMonth >= 16 }

        val effectiveHolidays = HolidayCalendarRegistry.resolveEffectiveHolidays(
            country = config.country,
            yearMonth = yearMonth,
            addedDates = config.customHolidayDates,
            removedDates = config.excludedHolidayDates
        )
        val holidayDates = effectiveHolidays.keys

        val workedDatesInMonth = monthShifts
            .filter { it.status == ShiftStatus.WORKING && ShiftHoursCalculator.calculateShiftMinutes(it) > 0L }
            .map { it.date }
            .distinct()
            .sorted()

        return MonthlySalaryBreakdown(
            yearMonth = yearMonth,
            monthly = calculateForPeriod(monthShifts, config, holidayDates),
            firstFortnight = calculateForPeriod(firstFortnightShifts, config, holidayDates),
            secondFortnight = calculateForPeriod(secondFortnightShifts, config, holidayDates),
            effectiveHolidays = effectiveHolidays,
            workedDatesInMonth = workedDatesInMonth
        )
    }

    /** Formatea montos redondeados al entero con separador de miles argentino (ej. "$145.350"). */
    fun formatPesos(amount: Double): String {
        val rounded = amount.roundToLong()
        val formatter = DecimalFormat("#,##0", argentineSymbols)
        return if (rounded < 0L) {
            "-$${formatter.format(-rounded)}"
        } else {
            "$${formatter.format(rounded)}"
        }
    }

    /** Formatea valores unitarios conservando decimales si existen (ej. "$8.500" o "$736,33"). */
    fun formatRate(amount: Double): String {
        val roundedTwo = (amount * 100.0).roundToLong() / 100.0
        val hasDecimals = roundedTwo % 1.0 != 0.0
        val pattern = if (hasDecimals) "#,##0.00" else "#,##0"
        val formatter = DecimalFormat(pattern, argentineSymbols)
        return "$${formatter.format(roundedTwo)}"
    }

    /** Formatea porcentaje sin ".0" innecesario (ej. "150%" o "14,5%"). */
    fun formatPercent(value: Double): String {
        val rounded = (value * 10.0).roundToLong() / 10.0
        val hasDecimals = rounded % 1.0 != 0.0
        val pattern = if (hasDecimals) "0.#" else "0"
        val formatter = DecimalFormat(pattern, argentineSymbols)
        return "${formatter.format(rounded)}%"
    }

    private fun overlapMinutes(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Long {
        return (min(aEnd, bEnd) - max(aStart, bStart)).coerceAtLeast(0L)
    }
}