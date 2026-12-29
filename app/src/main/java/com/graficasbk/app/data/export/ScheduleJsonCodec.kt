package com.graficasbk.app.data.export

import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ImportedScheduleResult(
    val sourceEmployeeName: String,
    val sourceLegajo: String,
    val matchedCurrentUser: Boolean,
    val shifts: List<WorkShift>
)

data class ImportedTeamScheduleResult(
    val storeName: String,
    val employees: List<EmployeeProfile>,
    val shifts: List<WorkShift>,
    val dailyMetas: List<DailyScheduleMeta> = emptyList()
)

object ScheduleJsonCodec {

    private const val WIRE_APP_NAME = "GraficasBK"
    private val ACCEPTED_APP_NAMES = setOf("GraficasBK", "FastiHoras")
    private const val CURRENT_SCHEMA_VERSION = 2

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val exportedAtFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
    private val spanishLocale: Locale = Locale.forLanguageTag("es-AR")

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeEmployeeSchedule(
        profile: EmployeeProfile,
        shifts: List<WorkShift>,
        exportedAt: LocalDateTime = LocalDateTime.now()
    ): String {
        return encodeTeamSchedule(
            employeesWithShifts = listOf(profile to shifts),
            storeName = profile.storeName,
            exportedAt = exportedAt
        )
    }

    fun encodeTeamSchedule(
        employeesWithShifts: List<Pair<EmployeeProfile, List<WorkShift>>>,
        storeName: String = "",
        exportedAt: LocalDateTime = LocalDateTime.now(),
        dailyMetas: List<DailyScheduleMeta> = emptyList(),
        photoEntryNamesByDate: Map<LocalDate, String> = emptyMap()
    ): String {
        val exportedEmployees = employeesWithShifts.map { (profile, shifts) ->
            val sortedShifts = shifts.sortedBy { it.date }
            var totalMinutes = 0L
            var workedDays = 0
            var offDays = 0

            val exportedShifts = sortedShifts.map { shift ->
                val minutes = ShiftHoursCalculator.calculateShiftMinutes(shift)
                when (shift.status) {
                    ShiftStatus.WORKING -> {
                        totalMinutes += minutes
                        if (minutes > 0L) workedDays++
                    }
                    ShiftStatus.OFF -> offDays++
                }
                ExportedShift(
                    dateIso = shift.date.toString(),
                    status = shift.status.name,
                    startTime = if (shift.status == ShiftStatus.WORKING) shift.startTime?.format(timeFormatter) else null,
                    endTime = if (shift.status == ShiftStatus.WORKING) shift.endTime?.format(timeFormatter) else null,
                    durationMinutes = minutes,
                    durationFormatted = ShiftHoursCalculator.formatDuration(minutes),
                    scheduleVersion = shift.scheduleVersion,
                    displayOrder = shift.displayOrder,
                    storeName = shift.storeName?.trim()?.ifBlank { null }
                )
            }

            ExportedEmployeeSchedule(
                legajo = profile.legajo.trim().uppercase(),
                fullName = profile.fullName.trim().uppercase(spanishLocale),
                totalMinutes = totalMinutes,
                totalFormatted = ShiftHoursCalculator.formatDuration(totalMinutes),
                workedDays = workedDays,
                offDays = offDays,
                shifts = exportedShifts
            )
        }

        val resolvedStore = storeName.ifBlank {
            employeesWithShifts.firstOrNull { it.first.storeName.isNotBlank() }?.first?.storeName.orEmpty()
        }

        val exportedMetas = buildExportedDailyMetas(
            dailyMetas = dailyMetas,
            photoEntryNamesByDate = photoEntryNamesByDate,
            fallbackStoreName = resolvedStore
        )

        val document = ScheduleExportDocument(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            app = WIRE_APP_NAME,
            exportedAtIso = exportedAt.format(exportedAtFormatter),
            storeName = resolvedStore,
            employees = exportedEmployees,
            dailyMetas = exportedMetas
        )

        return json.encodeToString(ScheduleExportDocument.serializer(), document)
    }

    fun decodeDocument(rawJson: String): Result<ScheduleExportDocument> {
        return runCatching {
            val document = json.decodeFromString(ScheduleExportDocument.serializer(), rawJson)
            require(document.app in ACCEPTED_APP_NAMES) {
                "El archivo no corresponde a una gráfica de Fasti Horas / GraficasBK."
            }
            require(document.employees.isNotEmpty()) {
                "El archivo no contiene empleados ni horarios."
            }
            document
        }
    }

    fun extractShiftsForEmployee(
        document: ScheduleExportDocument,
        targetLegajo: String,
        fallbackToSingleEmployee: Boolean = true
    ): Result<ImportedScheduleResult> {
        return runCatching {
            val normalizedTarget = targetLegajo.trim().uppercase()
            val exactMatch = document.employees.firstOrNull {
                it.legajo.trim().uppercase() == normalizedTarget
            }

            val selectedEmployee = exactMatch
                ?: if (fallbackToSingleEmployee && document.employees.size == 1) {
                    document.employees.first()
                } else {
                    error("No se encontró tu legajo ($normalizedTarget) dentro de este archivo.")
                }

            val shifts = parseExportedShifts(
                exportedShifts = selectedEmployee.shifts,
                targetLegajo = normalizedTarget,
                storeName = document.storeName
            )

            ImportedScheduleResult(
                sourceEmployeeName = selectedEmployee.fullName,
                sourceLegajo = selectedEmployee.legajo,
                matchedCurrentUser = exactMatch != null,
                shifts = shifts
            )
        }
    }

    fun extractAllTeamSchedules(
        document: ScheduleExportDocument
    ): Result<ImportedTeamScheduleResult> {
        return runCatching {
            val employees = mutableListOf<EmployeeProfile>()
            val allShifts = mutableListOf<WorkShift>()

            for (emp in document.employees) {
                val normLegajo = emp.legajo.trim().uppercase()
                require(normLegajo.isNotBlank()) { "Hay un empleado sin legajo en el archivo." }

                employees.add(
                    EmployeeProfile(
                        legajo = normLegajo,
                        fullName = emp.fullName.trim().uppercase(spanishLocale).ifBlank { normLegajo },
                        storeName = document.storeName.trim(),
                        isCurrentUser = false
                    )
                )

                allShifts.addAll(
                    parseExportedShifts(
                        exportedShifts = emp.shifts,
                        targetLegajo = normLegajo,
                        storeName = document.storeName
                    )
                )
            }

            val dailyMetas = document.dailyMetas.map { meta ->
                DailyScheduleMeta(
                    date = LocalDate.parse(meta.dateIso),
                    storeName = meta.storeName.trim().ifBlank { document.storeName.trim() },
                    scheduleVersion = meta.scheduleVersion.coerceAtLeast(1),
                    imageFilePath = null,
                    expectedAssignments = meta.expectedAssignments,
                    expectedTotalHours = meta.expectedTotalHours
                )
            }

            ImportedTeamScheduleResult(
                storeName = document.storeName.trim(),
                employees = employees,
                shifts = allShifts,
                dailyMetas = dailyMetas
            )
        }
    }

    private fun buildExportedDailyMetas(
        dailyMetas: List<DailyScheduleMeta>,
        photoEntryNamesByDate: Map<LocalDate, String>,
        fallbackStoreName: String
    ): List<ExportedDailyMeta> {
        if (dailyMetas.isEmpty() && photoEntryNamesByDate.isEmpty()) {
            return emptyList()
        }

        val metaByDate = dailyMetas.associateBy { it.date }
        val allDates = (metaByDate.keys + photoEntryNamesByDate.keys).sorted()

        return allDates.map { date ->
            val existing = metaByDate[date]
            ExportedDailyMeta(
                dateIso = date.toString(),
                storeName = existing?.storeName?.trim().orEmpty().ifBlank { fallbackStoreName },
                scheduleVersion = existing?.scheduleVersion?.coerceAtLeast(1) ?: 1,
                photoEntryName = photoEntryNamesByDate[date],
                expectedAssignments = existing?.expectedAssignments,
                expectedTotalHours = existing?.expectedTotalHours
            )
        }
    }

    private fun parseExportedShifts(
        exportedShifts: List<ExportedShift>,
        targetLegajo: String,
        storeName: String
    ): List<WorkShift> {
        return exportedShifts.map { exported ->
            val date = LocalDate.parse(exported.dateIso)
            val status = ShiftStatus.valueOf(exported.status.uppercase())
            val startTime = if (status == ShiftStatus.WORKING) {
                requireNotNull(exported.startTime) { "Falta hora de entrada en ${exported.dateIso}" }
                    .let { LocalTime.parse(it) }
            } else {
                null
            }
            val endTime = if (status == ShiftStatus.WORKING) {
                requireNotNull(exported.endTime) { "Falta hora de salida en ${exported.dateIso}" }
                    .let { LocalTime.parse(it) }
            } else {
                null
            }

            WorkShift(
                date = date,
                employeeLegajo = targetLegajo,
                status = status,
                startTime = startTime,
                endTime = endTime,
                storeName = exported.storeName?.trim()?.ifBlank { null } ?: storeName.ifBlank { null },
                scheduleVersion = exported.scheduleVersion.coerceAtLeast(1),
                displayOrder = exported.displayOrder
            )
        }
    }
}
