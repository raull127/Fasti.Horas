package com.graficasbk.app.domain.calculator

import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class RestPeriodViolation(
    val previousShift: WorkShift,
    val nextShift: WorkShift,
    val restMinutes: Long,
    val missingMinutes: Long
) {
    val isOverlapping: Boolean
        get() = restMinutes < 0L
}

object RestPeriodChecker {

    const val MIN_LEGAL_REST_MINUTES: Long = 12L * 60L // 12 horas por ley

    fun shiftStartDateTime(shift: WorkShift): LocalDateTime? {
        if (shift.status != ShiftStatus.WORKING) return null
        val start = shift.startTime ?: return null
        return LocalDateTime.of(shift.date, start)
    }

    fun shiftEndDateTime(shift: WorkShift): LocalDateTime? {
        if (shift.status != ShiftStatus.WORKING) return null
        val start = shift.startTime ?: return null
        val end = shift.endTime ?: return null
        val endDate = if (end.isBefore(start)) shift.date.plusDays(1) else shift.date
        return LocalDateTime.of(endDate, end)
    }

    /**
     * Analiza todos los turnos laborales ordenados cronológicamente y devuelve
     * aquellos pares consecutivos donde el descanso entre la salida del primero
     * y la entrada del siguiente sea menor a 12 horas (720 minutos).
     */
    fun findViolations(
        shifts: List<WorkShift>,
        minRestMinutes: Long = MIN_LEGAL_REST_MINUTES
    ): List<RestPeriodViolation> {
        val workingShifts = shifts
            .filter {
                it.status == ShiftStatus.WORKING &&
                        it.startTime != null &&
                        it.endTime != null &&
                        ShiftHoursCalculator.calculateShiftMinutes(it) > 0L
            }
            .sortedWith(compareBy({ it.date }, { it.startTime }))

        val violations = mutableListOf<RestPeriodViolation>()
        for (i in 0 until workingShifts.lastIndex) {
            val previous = workingShifts[i]
            val next = workingShifts[i + 1]
            val previousEnd = shiftEndDateTime(previous) ?: continue
            val nextStart = shiftStartDateTime(next) ?: continue

            val restMinutes = ChronoUnit.MINUTES.between(previousEnd, nextStart)
            if (restMinutes < minRestMinutes) {
                violations.add(
                    RestPeriodViolation(
                        previousShift = previous,
                        nextShift = next,
                        restMinutes = restMinutes,
                        missingMinutes = minRestMinutes - restMinutes.coerceAtLeast(0L)
                    )
                )
            }
        }
        return violations
    }

    /**
     * Devuelve solo alertas vigentes o futuras (cuyo segundo turno es hoy o más adelante),
     * ideal para el indicador de la campanita y las notificaciones activas.
     */
    fun findUpcomingViolations(
        shifts: List<WorkShift>,
        fromDate: LocalDate = LocalDate.now(),
        minRestMinutes: Long = MIN_LEGAL_REST_MINUTES
    ): List<RestPeriodViolation> {
        return findViolations(shifts, minRestMinutes)
            .filter { !it.nextShift.date.isBefore(fromDate) }
    }
}