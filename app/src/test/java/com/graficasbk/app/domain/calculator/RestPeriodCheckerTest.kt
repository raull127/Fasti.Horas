package com.graficasbk.app.domain.calculator

import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RestPeriodCheckerTest {

    @Test
    fun overnightShiftFollowedByMorningShift_detectsShortRest() {
        // Lunes 20:00 -> Martes 03:00; luego Martes 11:00 -> 16:00 (solo 8h de descanso)
        val shifts = listOf(
            WorkShift(LocalDate.of(2026, 12, 7), "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0)),
            WorkShift(LocalDate.of(2026, 12, 8), "B00001", ShiftStatus.WORKING, LocalTime.of(11, 0), LocalTime.of(16, 0))
        )

        val violations = RestPeriodChecker.findViolations(shifts)

        assertEquals(1, violations.size)
        assertEquals(8L * 60L, violations[0].restMinutes)
        assertEquals(4L * 60L, violations[0].missingMinutes)
        assertFalse(violations[0].isOverlapping)
    }

    @Test
    fun lateNightFollowedByEarlyOpening_detectsShortRest() {
        // Lunes 18:00 -> 23:00; luego Martes 06:00 -> 11:00 (solo 7h de descanso)
        val shifts = listOf(
            WorkShift(LocalDate.of(2026, 12, 7), "B00001", ShiftStatus.WORKING, LocalTime.of(18, 0), LocalTime.of(23, 0)),
            WorkShift(LocalDate.of(2026, 12, 8), "B00001", ShiftStatus.WORKING, LocalTime.of(6, 0), LocalTime.of(11, 0))
        )

        val violations = RestPeriodChecker.findViolations(shifts)

        assertEquals(1, violations.size)
        assertEquals(7L * 60L, violations[0].restMinutes)
        assertEquals(5L * 60L, violations[0].missingMinutes)
    }

    @Test
    fun exactTwelveHoursRestAfterOvernight_isValid() {
        // Lunes 22:00 -> Martes 03:00; luego Martes 15:00 -> 20:00 (exactamente 12h)
        val shifts = listOf(
            WorkShift(LocalDate.of(2026, 12, 7), "B00001", ShiftStatus.WORKING, LocalTime.of(22, 0), LocalTime.of(3, 0)),
            WorkShift(LocalDate.of(2026, 12, 8), "B00001", ShiftStatus.WORKING, LocalTime.of(15, 0), LocalTime.of(20, 0))
        )

        val violations = RestPeriodChecker.findViolations(shifts)

        assertTrue(violations.isEmpty())
    }

    @Test
    fun offDayBetweenShifts_producesNoViolation() {
        val shifts = listOf(
            WorkShift(LocalDate.of(2026, 12, 7), "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0)),
            WorkShift(LocalDate.of(2026, 12, 8), "B00001", ShiftStatus.OFF),
            WorkShift(LocalDate.of(2026, 12, 9), "B00001", ShiftStatus.WORKING, LocalTime.of(6, 0), LocalTime.of(11, 0))
        )

        val violations = RestPeriodChecker.findViolations(shifts)

        assertTrue(violations.isEmpty())
    }

    @Test
    fun overlappingShifts_flagsAsOverlapping() {
        // Lunes 20:00 -> Martes 03:00; luego Martes 02:00 -> 07:00 (se superponen 1h)
        val shifts = listOf(
            WorkShift(LocalDate.of(2026, 12, 7), "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0)),
            WorkShift(LocalDate.of(2026, 12, 8), "B00001", ShiftStatus.WORKING, LocalTime.of(2, 0), LocalTime.of(7, 0))
        )

        val violations = RestPeriodChecker.findViolations(shifts)

        assertEquals(1, violations.size)
        assertTrue(violations[0].isOverlapping)
        assertEquals(-60L, violations[0].restMinutes)
    }

    @Test
    fun unsortedInputList_stillDetectsViolation() {
        val shifts = listOf(
            WorkShift(LocalDate.of(2026, 12, 8), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(15, 0)),
            WorkShift(LocalDate.of(2026, 12, 7), "B00001", ShiftStatus.WORKING, LocalTime.of(22, 0), LocalTime.of(3, 0))
        )

        val violations = RestPeriodChecker.findViolations(shifts)

        assertEquals(1, violations.size)
        assertEquals(7L * 60L, violations[0].restMinutes)
    }

    @Test
    fun findUpcomingViolations_ignoresPastViolations() {
        val shifts = listOf(
            // Alerta pasada (noviembre)
            WorkShift(LocalDate.of(2026, 11, 10), "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0)),
            WorkShift(LocalDate.of(2026, 11, 11), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(15, 0)),
            // Alerta futura (diciembre)
            WorkShift(LocalDate.of(2026, 12, 10), "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0)),
            WorkShift(LocalDate.of(2026, 12, 11), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(15, 0))
        )

        val upcoming = RestPeriodChecker.findUpcomingViolations(
            shifts = shifts,
            fromDate = LocalDate.of(2026, 12, 1)
        )

        assertEquals(1, upcoming.size)
        assertEquals(LocalDate.of(2026, 12, 11), upcoming[0].nextShift.date)
    }
}