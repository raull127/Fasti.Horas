package com.graficasbk.app.domain.model

import java.time.LocalDate
import java.time.LocalTime

data class EmployeeProfile(
    val legajo: String,
    val fullName: String,
    val storeName: String = "",
    val isCurrentUser: Boolean = true,
    val isRegisteredAccount: Boolean = false
)

enum class ShiftStatus {
    WORKING, // "Si" en la gráfica
    OFF      // "Off" (Franco) en la gráfica
}

data class WorkShift(
    val date: LocalDate,
    val employeeLegajo: String,
    val status: ShiftStatus,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
    val storeName: String? = null,
    val scheduleVersion: Int = 1,
    val displayOrder: Int? = null
)

data class ModificationLog(
    val id: Long = 0L,
    val timestampMillis: Long,
    val shiftDate: LocalDate,
    val employeeLegajo: String,
    val previousSummary: String,
    val newSummary: String,
    val scheduleVersion: Int? = null
)

data class PeriodSummary(
    val totalMinutes: Long,
    val workedDays: Int,
    val offDays: Int
) {
    val hoursPart: Long get() = totalMinutes / 60L
    val minutesPart: Long get() = totalMinutes % 60L
}

data class DailyScheduleMeta(
    val date: LocalDate,
    val storeName: String = "",
    val scheduleVersion: Int = 1,
    val imageFilePath: String? = null,
    val expectedAssignments: Int? = null,
    val expectedTotalHours: Int? = null
)

data class TeamShiftEntry(
    val employee: EmployeeProfile,
    val shift: WorkShift
)