package com.graficasbk.app.data.remote

import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Serializable
data class CloudErrorResponse(
    val ok: Boolean = false,
    val error: String = "Error desconocido del servidor."
)

@Serializable
data class CloudVerifyResponse(
    val ok: Boolean = false,
    val storeId: String = "",
    val storeName: String = "",
    val role: String = ""
)

@Serializable
data class CloudSchedulesResponse(
    val ok: Boolean = false,
    val storeId: String = "",
    val storeName: String = "",
    val serverTimeMs: Long = 0L,
    val schedules: List<CloudScheduleItemDto> = emptyList()
)

@Serializable
data class CloudScheduleItemDto(
    val date: String,
    val payload: CloudDayPayloadDto,
    val hasPhoto: Boolean = false,
    val photoSha256: String? = null,
    val updatedAtMs: Long = 0L
)

@Serializable
data class CloudDayPayloadDto(
    val schemaVersion: Int = 2,
    val dailyMeta: CloudDailyMetaDto? = null,
    val shifts: List<CloudEmployeeShiftDto> = emptyList()
)

@Serializable
data class CloudDailyMetaDto(
    val storeName: String = "",
    val scheduleVersion: Int = 1,
    val expectedAssignments: Int? = null,
    val expectedTotalHours: Int? = null
)

@Serializable
data class CloudEmployeeShiftDto(
    val legajo: String,
    val fullName: String,
    val status: String,
    val startTime: String? = null,
    val endTime: String? = null,
    val storeName: String? = null,
    val scheduleVersion: Int = 1,
    val displayOrder: Int? = null
)

@Serializable
data class CloudUploadScheduleResponse(
    val ok: Boolean = false,
    val date: String = "",
    val updatedAtMs: Long = 0L
)

@Serializable
data class CloudUploadPhotoResponse(
    val ok: Boolean = false,
    val date: String = "",
    val photoSha256: String = "",
    val bytes: Int = 0,
    val updatedAtMs: Long = 0L
)

data class MappedCloudDay(
    val employees: List<EmployeeProfile>,
    val shifts: List<WorkShift>,
    val dailyMeta: DailyScheduleMeta
)

object CloudSchedulePayloadMapper {

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun toCloudPayload(
        entries: List<TeamShiftEntry>,
        meta: DailyScheduleMeta?
    ): CloudDayPayloadDto {
        val sortedEntries = entries.sortedWith(
            compareBy<TeamShiftEntry>(
                { it.shift.displayOrder ?: Int.MAX_VALUE },
                { it.employee.fullName }
            )
        )

        val shiftDtos = sortedEntries.map { entry ->
            val shift = entry.shift
            val isWorking = shift.status == ShiftStatus.WORKING
            CloudEmployeeShiftDto(
                legajo = entry.employee.legajo.trim().uppercase(),
                fullName = entry.employee.fullName.trim(),
                status = shift.status.name,
                startTime = if (isWorking) shift.startTime?.format(timeFormatter) else null,
                endTime = if (isWorking) shift.endTime?.format(timeFormatter) else null,
                storeName = shift.storeName?.trim()?.takeIf { it.isNotBlank() },
                scheduleVersion = shift.scheduleVersion.coerceAtLeast(1),
                displayOrder = shift.displayOrder
            )
        }

        val metaDto = CloudDailyMetaDto(
            storeName = meta?.storeName?.trim().orEmpty(),
            scheduleVersion = (meta?.scheduleVersion ?: 1).coerceAtLeast(1),
            expectedAssignments = meta?.expectedAssignments,
            expectedTotalHours = meta?.expectedTotalHours
        )

        return CloudDayPayloadDto(
            schemaVersion = 2,
            dailyMeta = metaDto,
            shifts = shiftDtos
        )
    }

    fun toDomain(
        date: LocalDate,
        payload: CloudDayPayloadDto,
        downloadedPhotoPath: String? = null
    ): MappedCloudDay {
        val metaStoreName = payload.dailyMeta?.storeName?.trim().orEmpty()
        val employees = mutableListOf<EmployeeProfile>()
        val shifts = mutableListOf<WorkShift>()

        for (dto in payload.shifts) {
            val legajo = dto.legajo.trim().uppercase()
            if (legajo.isBlank()) continue

            val status = runCatching { ShiftStatus.valueOf(dto.status.trim().uppercase()) }
                .getOrDefault(ShiftStatus.OFF)
            val start = if (status == ShiftStatus.WORKING) {
                dto.startTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            } else {
                null
            }
            val end = if (status == ShiftStatus.WORKING) {
                dto.endTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            } else {
                null
            }
            val effectiveStatus = if (status == ShiftStatus.WORKING && start != null && end != null) {
                ShiftStatus.WORKING
            } else {
                ShiftStatus.OFF
            }

            employees.add(
                EmployeeProfile(
                    legajo = legajo,
                    fullName = dto.fullName.trim().ifBlank { legajo },
                    storeName = metaStoreName,
                    isCurrentUser = false,
                    isRegisteredAccount = false
                )
            )

            shifts.add(
                WorkShift(
                    date = date,
                    employeeLegajo = legajo,
                    status = effectiveStatus,
                    startTime = if (effectiveStatus == ShiftStatus.WORKING) start else null,
                    endTime = if (effectiveStatus == ShiftStatus.WORKING) end else null,
                    storeName = dto.storeName?.trim()?.takeIf { it.isNotBlank() },
                    scheduleVersion = dto.scheduleVersion.coerceAtLeast(1),
                    displayOrder = dto.displayOrder
                )
            )
        }

        val dailyMeta = DailyScheduleMeta(
            date = date,
            storeName = metaStoreName,
            scheduleVersion = (payload.dailyMeta?.scheduleVersion ?: 1).coerceAtLeast(1),
            imageFilePath = downloadedPhotoPath?.takeIf { it.isNotBlank() },
            expectedAssignments = payload.dailyMeta?.expectedAssignments,
            expectedTotalHours = payload.dailyMeta?.expectedTotalHours
        )

        return MappedCloudDay(
            employees = employees.distinctBy { it.legajo },
            shifts = shifts,
            dailyMeta = dailyMeta
        )
    }
}