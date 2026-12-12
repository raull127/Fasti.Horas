package com.graficasbk.app.domain.calculator

import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class ShiftHoursCalculatorTest {

    @Test
    fun normalDayShift_calculatesExactHours() {
        val minutes = ShiftHoursCalculator.calculateShiftMinutes(
            startTime = LocalTime.of(6, 0),
            endTime = LocalTime.of(11, 0)
        )
        assertEquals(300L, minutes) // 5 horas
    }

    @Test
    fun shiftWithMinutes_calculatesHoursAndMinutes() {
        val minutes = ShiftHoursCalculator.calculateShiftMinutes(
            startTime = LocalTime.of(9, 30),
            endTime = LocalTime.of(16, 15)
        )
        assertEquals(405L, minutes) // 6h 45m
        assertEquals("6h 45m", ShiftHoursCalculator.formatDuration(minutes))
    }

    @Test
    fun midnightCrossingShift_calculatesCorrectDuration() {
        val shift1 = ShiftHoursCalculator.calculateShiftMinutes(
            startTime = LocalTime.of(20, 0),
            endTime = LocalTime.of(3, 0)
        )
        val shift2 = ShiftHoursCalculator.calculateShiftMinutes(
            startTime = LocalTime.of(22, 0),
            endTime = LocalTime.of(3, 0)
        )
        val shortMidnight = ShiftHoursCalculator.calculateShiftMinutes(
            startTime = LocalTime.of(23, 30),
            endTime = LocalTime.of(0, 15)
        )

        assertEquals(420L, shift1)        // 7h
        assertEquals(300L, shift2)        // 5h
        assertEquals(45L, shortMidnight)  // 45m
    }

    @Test
    fun midnightExactEnd_calculatesCorrectDuration() {
        val minutes = ShiftHoursCalculator.calculateShiftMinutes(
            startTime = LocalTime.of(18, 0),
            endTime = LocalTime.of(0, 0)
        )
        assertEquals(360L, minutes) // 6h
    }

    @Test
    fun sameStartAndEndTime_returnsZero() {
        val minutes = ShiftHoursCalculator.calculateShiftMinutes(
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(8, 0)
        )
        assertEquals(0L, minutes)
    }

    @Test
    fun offDayShift_returnsZeroMinutes() {
        val offShift = WorkShift(
            date = LocalDate.of(2026, 12, 2),
            employeeLegajo = "B00001",
            status = ShiftStatus.OFF
        )
        assertEquals(0L, ShiftHoursCalculator.calculateShiftMinutes(offShift))
        assertEquals("Off (Franco)", ShiftHoursCalculator.formatShiftSummary(offShift))
    }

    @Test
    fun fortnightSplit_handlesMidnightBoundaryAndLeapYear() {
        val feb2028 = YearMonth.of(2028, 2) // Año bisiesto (29 días)
        val shifts = listOf(
            // 1.ª quincena (días 1 al 15)
            WorkShift(
                date = LocalDate.of(2028, 2, 1),
                employeeLegajo = "B00001",
                status = ShiftStatus.WORKING,
                startTime = LocalTime.of(9, 0),
                endTime = LocalTime.of(16, 0) // 7h
            ),
            // Turno nocturno que empieza el 15 y termina el 16: debe sumar a la 1.ª quincena
            WorkShift(
                date = LocalDate.of(2028, 2, 15),
                employeeLegajo = "B00001",
                status = ShiftStatus.WORKING,
                startTime = LocalTime.of(22, 0),
                endTime = LocalTime.of(3, 0) // 5h
            ),
            // 2.ª quincena (días 16 al 29)
            WorkShift(
                date = LocalDate.of(2028, 2, 16),
                employeeLegajo = "B00001",
                status = ShiftStatus.OFF
            ),
            WorkShift(
                date = LocalDate.of(2028, 2, 29),
                employeeLegajo = "B00001",
                status = ShiftStatus.WORKING,
                startTime = LocalTime.of(12, 0),
                endTime = LocalTime.of(18, 0) // 6h
            )
        )

        val firstFortnight = ShiftHoursCalculator.summarizeFirstFortnight(shifts, feb2028)
        val secondFortnight = ShiftHoursCalculator.summarizeSecondFortnight(shifts, feb2028)
        val fullMonth = ShiftHoursCalculator.summarizeMonth(shifts, feb2028)

        assertEquals(720L, firstFortnight.totalMinutes) // 12h
        assertEquals(2, firstFortnight.workedDays)
        assertEquals(0, firstFortnight.offDays)

        assertEquals(360L, secondFortnight.totalMinutes) // 6h
        assertEquals(1, secondFortnight.workedDays)
        assertEquals(1, secondFortnight.offDays)

        assertEquals(1080L, fullMonth.totalMinutes) // 18h
        assertEquals(3, fullMonth.workedDays)
        assertEquals(1, fullMonth.offDays)
    }

    @Test
    fun weeklySummary_countsMondayToSundayOnly() {
        val wednesday = LocalDate.of(2026, 12, 2) // Semana: Lun 30/11 a Dom 06/12
        val shifts = listOf(
            // Domingo anterior (NO debe entrar)
            WorkShift(LocalDate.of(2026, 11, 29), "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(14, 0)),
            // Lunes de esta semana (5h)
            WorkShift(LocalDate.of(2026, 11, 30), "B00001", ShiftStatus.WORKING, LocalTime.of(8, 0), LocalTime.of(13, 0)),
            // Miércoles nocturno (7h)
            WorkShift(LocalDate.of(2026, 12, 2), "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0)),
            // Domingo franco
            WorkShift(LocalDate.of(2026, 12, 6), "B00001", ShiftStatus.OFF),
            // Lunes siguiente (NO debe entrar)
            WorkShift(LocalDate.of(2026, 12, 7), "B00001", ShiftStatus.WORKING, LocalTime.of(10, 0), LocalTime.of(15, 0))
        )

        val summary = ShiftHoursCalculator.summarizeWeek(shifts, wednesday)

        assertEquals(720L, summary.totalMinutes) // 12h
        assertEquals(2, summary.workedDays)
        assertEquals(1, summary.offDays)
    }

    @Test
    fun fullStoreDaySample_addsUpTo82Hours() {
        // Simulación con datos ficticios de los 15 turnos + 4 Off de una gráfica real
        val date = LocalDate.of(2026, 12, 2)
        val workingTimes = listOf(
            LocalTime.of(6, 0) to LocalTime.of(11, 0),
            LocalTime.of(6, 0) to LocalTime.of(11, 0),
            LocalTime.of(7, 0) to LocalTime.of(12, 0),
            LocalTime.of(9, 0) to LocalTime.of(16, 0),
            LocalTime.of(11, 0) to LocalTime.of(16, 0),
            LocalTime.of(11, 0) to LocalTime.of(16, 0),
            LocalTime.of(12, 0) to LocalTime.of(18, 0),
            LocalTime.of(12, 0) to LocalTime.of(17, 0),
            LocalTime.of(13, 0) to LocalTime.of(19, 0),
            LocalTime.of(17, 0) to LocalTime.of(22, 0),
            LocalTime.of(18, 0) to LocalTime.of(23, 0),
            LocalTime.of(20, 0) to LocalTime.of(3, 0),
            LocalTime.of(20, 0) to LocalTime.of(2, 0),
            LocalTime.of(22, 0) to LocalTime.of(3, 0),
            LocalTime.of(22, 0) to LocalTime.of(3, 0)
        )

        val shifts = workingTimes.mapIndexed { index, (start, end) ->
            WorkShift(
                date = date,
                employeeLegajo = "EMP${index + 1}",
                status = ShiftStatus.WORKING,
                startTime = start,
                endTime = end
            )
        } + List(4) { index ->
            WorkShift(
                date = date,
                employeeLegajo = "OFF${index + 1}",
                status = ShiftStatus.OFF
            )
        }

        val summary = ShiftHoursCalculator.summarizeRange(shifts, date, date)

        assertEquals(82L * 60L, summary.totalMinutes) // Exactamente 82 horas
        assertEquals("82h", ShiftHoursCalculator.formatDuration(summary.totalMinutes))
        assertEquals(15, summary.workedDays)
        assertEquals(4, summary.offDays)
    }

    @Test
    fun formatDuration_formatsAllCasesCleanly() {
        assertEquals("0h", ShiftHoursCalculator.formatDuration(0L))
        assertEquals("45m", ShiftHoursCalculator.formatDuration(45L))
        assertEquals("5h", ShiftHoursCalculator.formatDuration(300L))
        assertEquals("7h 30m", ShiftHoursCalculator.formatDuration(450L))
    }
}