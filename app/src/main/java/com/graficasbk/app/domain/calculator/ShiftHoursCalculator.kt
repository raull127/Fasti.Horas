package com.graficasbk.app.domain.calculator

import com.graficasbk.app.domain.model.PeriodSummary
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

object ShiftHoursCalculator {

    private const val MINUTES_PER_DAY = 24L * 60L
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Calcula la duración en minutos entre entrada y salida.
     * Si la salida es anterior a la entrada (ej. 20:00 -> 03:00),
     * suma 24 horas automáticamente para contemplar el cruce de medianoche.
     */
    fun calculateShiftMinutes(startTime: LocalTime, endTime: LocalTime): Long {
        val diff = ChronoUnit.MINUTES.between(startTime, endTime)
        return when {
            diff > 0L -> diff
            diff < 0L -> diff + MINUTES_PER_DAY
            else -> 0L
        }
    }

    fun calculateShiftMinutes(shift: WorkShift): Long {
        if (shift.status != ShiftStatus.WORKING) return 0L
        val start = shift.startTime ?: return 0L
        val end = shift.endTime ?: return 0L
        return calculateShiftMinutes(start, end)
    }

    fun summarizeRange(
        shifts: List<WorkShift>,
        startDate: LocalDate,
        endDate: LocalDate
    ): PeriodSummary {
        var totalMinutes = 0L
        var workedDays = 0
        var offDays = 0

        for (shift in shifts) {
            if (!shift.date.isBefore(startDate) && !shift.date.isAfter(endDate)) {
                when (shift.status) {
                    ShiftStatus.WORKING -> {
                        val minutes = calculateShiftMinutes(shift)
                        totalMinutes += minutes
                        if (minutes > 0L) workedDays++
                    }
                    ShiftStatus.OFF -> {
                        offDays++
                    }
                }
            }
        }

        return PeriodSummary(
            totalMinutes = totalMinutes,
            workedDays = workedDays,
            offDays = offDays
        )
    }

    fun summarizeWeek(
        shifts: List<WorkShift>,
        referenceDate: LocalDate
    ): PeriodSummary {
        val monday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return summarizeRange(shifts, monday, sunday)
    }

    fun summarizeFirstFortnight(
        shifts: List<WorkShift>,
        yearMonth: YearMonth
    ): PeriodSummary {
        return summarizeRange(
            shifts = shifts,
            startDate = yearMonth.atDay(1),
            endDate = yearMonth.atDay(15)
        )
    }

    fun summarizeSecondFortnight(
        shifts: List<WorkShift>,
        yearMonth: YearMonth
    ): PeriodSummary {
        return summarizeRange(
            shifts = shifts,
            startDate = yearMonth.atDay(16),
            endDate = yearMonth.atEndOfMonth()
        )
    }

    fun summarizeMonth(
        shifts: List<WorkShift>,
        yearMonth: YearMonth
    ): PeriodSummary {
        return summarizeRange(
            shifts = shifts,
            startDate = yearMonth.atDay(1),
            endDate = yearMonth.atEndOfMonth()
        )
    }

    fun formatDuration(totalMinutes: Long): String {
        val safeMinutes = totalMinutes.coerceAtLeast(0L)
        val hours = safeMinutes / 60L
        val minutes = safeMinutes % 60L
        return when {
            hours == 0L && minutes == 0L -> "0h"
            hours == 0L -> "${minutes}m"
            minutes == 0L -> "${hours}h"
            else -> "${hours}h ${minutes}m"
        }
    }

    fun formatShiftSummary(shift: WorkShift): String {
        return when (shift.status) {
            ShiftStatus.OFF -> "Off (Franco)"
            ShiftStatus.WORKING -> {
                val start = shift.startTime?.format(timeFormatter) ?: "--:--"
                val end = shift.endTime?.format(timeFormatter) ?: "--:--"
                val duration = formatDuration(calculateShiftMinutes(shift))
                "$start - $end ($duration)"
            }
        }
    }
}