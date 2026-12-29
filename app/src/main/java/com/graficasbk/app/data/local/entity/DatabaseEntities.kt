package com.graficasbk.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "employees")
data class EmployeeEntity(
    @PrimaryKey
    val legajo: String,
    val fullName: String,
    val storeName: String = "",
    val isCurrentUser: Boolean = true,
    val isRegisteredAccount: Boolean = false
)

@Entity(
    tableName = "work_shifts",
    primaryKeys = ["ownerLegajo", "dateIso", "employeeLegajo"]
)
data class WorkShiftEntity(
    val ownerLegajo: String = "",
    val dateIso: String,              // Ej: "2026-12-02"
    val employeeLegajo: String,       // Ej: "B00001"
    val status: String,               // "WORKING" o "OFF"
    val startTimeIso: String? = null, // Ej: "20:00"
    val endTimeIso: String? = null,   // Ej: "03:00"
    val storeName: String? = null,
    val scheduleVersion: Int = 1,
    val displayOrder: Int? = null
)

@Entity(tableName = "modification_logs")
data class ModificationLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val ownerLegajo: String = "",
    val timestampMillis: Long,
    val shiftDateIso: String,
    val employeeLegajo: String,
    val previousSummary: String,
    val newSummary: String,
    val scheduleVersion: Int? = null
)

@Entity(
    tableName = "daily_schedule_meta",
    primaryKeys = ["ownerLegajo", "dateIso"]
)
data class DailyScheduleMetaEntity(
    val ownerLegajo: String = "",
    val dateIso: String,
    val storeName: String = "",
    val scheduleVersion: Int = 1,
    val imageFilePath: String? = null,
    val expectedAssignments: Int? = null,
    val expectedTotalHours: Int? = null
)