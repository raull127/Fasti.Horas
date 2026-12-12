package com.graficasbk.app.domain.ocr

import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

data class OcrTextLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerY: Int
        get() = (top + bottom) / 2

    val height: Int
        get() = (bottom - top).coerceAtLeast(1)
}

data class ParsedScheduleRow(
    val id: String,
    val legajo: String,
    val fullName: String,
    val status: ShiftStatus,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val needsAttention: Boolean = false,
    val note: String? = null
) {
    fun durationMinutes(referenceDate: LocalDate = LocalDate.of(2026, 1, 1)): Long {
        if (status != ShiftStatus.WORKING || startTime == null || endTime == null) return 0L
        return ShiftHoursCalculator.calculateShiftMinutes(
            WorkShift(
                date = referenceDate,
                employeeLegajo = legajo,
                status = status,
                startTime = startTime,
                endTime = endTime,
                storeName = null,
                scheduleVersion = 1
            )
        )
    }
}

data class ParsedScheduleResult(
    val detectedDate: LocalDate?,
    val storeName: String,
    val scheduleVersion: Int,
    val expectedAssignments: Int?,
    val expectedTotalHours: Double?,
    val rows: List<ParsedScheduleRow>,
    val rawLineCount: Int,
    val warnings: List<String> = emptyList()
) {
    val parsedWorkingCount: Int
        get() = rows.count { it.status == ShiftStatus.WORKING }

    val parsedOffCount: Int
        get() = rows.count { it.status == ShiftStatus.OFF }

    val parsedTotalMinutes: Long
        get() {
            val refDate = detectedDate ?: LocalDate.of(2026, 1, 1)
            return rows.sumOf { it.durationMinutes(refDate) }
        }

    val assignmentsMatch: Boolean?
        get() = expectedAssignments?.let { it == parsedWorkingCount }

    val hoursMatch: Boolean?
        get() = expectedTotalHours?.let { expected ->
            val actualHours = parsedTotalMinutes / 60.0
            abs(actualHours - expected) <= 0.05
        }

    val hasChecksumMismatch: Boolean
        get() = assignmentsMatch == false || hoursMatch == false
}