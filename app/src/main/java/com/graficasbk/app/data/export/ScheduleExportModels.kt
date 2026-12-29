package com.graficasbk.app.data.export

import kotlinx.serialization.Serializable

@Serializable
data class ScheduleExportDocument(
    val schemaVersion: Int = 1,
    val app: String = "GraficasBK",
    val exportedAtIso: String,
    val storeName: String = "",
    val employees: List<ExportedEmployeeSchedule>,
    val dailyMetas: List<ExportedDailyMeta> = emptyList()
)

@Serializable
data class ExportedEmployeeSchedule(
    val legajo: String,
    val fullName: String,
    val totalMinutes: Long,
    val totalFormatted: String,
    val workedDays: Int,
    val offDays: Int,
    val shifts: List<ExportedShift>
)

@Serializable
data class ExportedShift(
    val dateIso: String,
    val status: String,               // "WORKING" o "OFF"
    val startTime: String? = null,    // "HH:mm"
    val endTime: String? = null,      // "HH:mm"
    val durationMinutes: Long = 0L,
    val durationFormatted: String = "0h",
    val scheduleVersion: Int = 1,
    val displayOrder: Int? = null,
    val storeName: String? = null
)

@Serializable
data class ExportedDailyMeta(
    val dateIso: String,
    val storeName: String = "",
    val scheduleVersion: Int = 1,
    val photoEntryName: String? = null,
    val expectedAssignments: Int? = null,
    val expectedTotalHours: Int? = null
)