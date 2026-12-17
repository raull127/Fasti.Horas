package com.graficasbk.app.domain.calculator

import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import com.graficasbk.app.notifications.ShiftNotificationHelper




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

    @Test
    fun findDurationAlerts_detectsOver12hAndUnder4h_andAllowsExact4hAnd12h() {
        val shifts = listOf(
            // 4h exactas -> válido
            WorkShift(LocalDate.of(2026, 12, 10), "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(13, 0)),
            // 12h exactas -> válido
            WorkShift(LocalDate.of(2026, 12, 11), "B00001", ShiftStatus.WORKING, LocalTime.of(8, 0), LocalTime.of(20, 0)),
            // 3h 30m (< 4h) -> alerta UNDER_MIN_HOURS
            WorkShift(LocalDate.of(2026, 12, 12), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(13, 30)),
            // 13h (> 12h) -> alerta OVER_MAX_HOURS
            WorkShift(LocalDate.of(2026, 12, 13), "B00001", ShiftStatus.WORKING, LocalTime.of(8, 0), LocalTime.of(21, 0)),
            // Nocturno 13h (> 12h) -> alerta OVER_MAX_HOURS
            WorkShift(LocalDate.of(2026, 12, 14), "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(9, 0)),
            // Franco -> sin alerta
            WorkShift(LocalDate.of(2026, 12, 15), "B00001", ShiftStatus.OFF)
        )

        val alerts = RestPeriodChecker.findDurationAlerts(shifts)

        assertEquals(3, alerts.size)
        assertEquals(ShiftDurationAlertType.UNDER_MIN_HOURS, alerts[0].type)
        assertEquals(LocalDate.of(2026, 12, 12), alerts[0].shift.date)
        assertEquals(ShiftDurationAlertType.OVER_MAX_HOURS, alerts[1].type)
        assertEquals(LocalDate.of(2026, 12, 13), alerts[1].shift.date)
        assertEquals(ShiftDurationAlertType.OVER_MAX_HOURS, alerts[2].type)
        assertEquals(LocalDate.of(2026, 12, 14), alerts[2].shift.date)
    }

    @Test
    fun formatDurationAlertMessage_matchesExactExpectedCopy() {
        val overShift = WorkShift(LocalDate.of(2026, 12, 14), "B00001", ShiftStatus.WORKING, LocalTime.of(8, 0), LocalTime.of(21, 0))
        val underShift = WorkShift(LocalDate.of(2026, 12, 15), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(13, 0))

        val alerts = RestPeriodChecker.findDurationAlerts(listOf(overShift, underShift))

        assertEquals(
            "Tu jornada laboral del 14/12/26 Supera las 12 Hrs",
            ShiftNotificationHelper.formatDurationAlertMessage(alerts[0])
        )
        assertEquals(
            "Tu jornada laboral del 15/12/26 dura menos de 4 Hrs",
            ShiftNotificationHelper.formatDurationAlertMessage(alerts[1])
        )
    }

    @Test
    fun findUpcomingDurationAlerts_ignoresPastShifts() {
        val shifts = listOf(
            WorkShift(LocalDate.of(2026, 12, 1), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(12, 0)),
            WorkShift(LocalDate.of(2026, 12, 15), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(12, 0))
        )

        val upcoming = RestPeriodChecker.findUpcomingDurationAlerts(
            shifts = shifts,
            fromDate = LocalDate.of(2026, 12, 10)
        )

        assertEquals(1, upcoming.size)
        assertEquals(LocalDate.of(2026, 12, 15), upcoming.first().shift.date)
    }




}