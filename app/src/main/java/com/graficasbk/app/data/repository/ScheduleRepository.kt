package com.graficasbk.app.data.repository

import androidx.room.withTransaction
import com.graficasbk.app.data.local.AppDatabase
import com.graficasbk.app.data.local.entity.DailyScheduleMetaEntity
import com.graficasbk.app.data.local.entity.EmployeeEntity
import com.graficasbk.app.data.local.entity.ModificationLogEntity
import com.graficasbk.app.data.local.entity.WorkShiftEntity
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ModificationLog
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import android.content.Context

data class SavedScheduleDay(
    val date: LocalDate,
    val imageFilePath: String?,
    val hasPhoto: Boolean
)

class ScheduleRepository(
    private val database: AppDatabase
) {
    private val employeeDao = database.employeeDao()
    private val workShiftDao = database.workShiftDao()
    private val modificationLogDao = database.modificationLogDao()
    private val dailyMetaDao = database.dailyScheduleMetaDao()

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val spanishLocale: Locale = Locale.forLanguageTag("es-AR")

    // --- Perfil / Cuentas Multi-usuario (hasta 3 persistentes) ---

    fun observeCurrentUser(): Flow<EmployeeProfile?> {
        return employeeDao.observeCurrentUser().map { it?.toDomain() }
    }

    suspend fun getCurrentUser(): EmployeeProfile? {
        return employeeDao.getCurrentUser()?.toDomain()
    }

    fun observeRegisteredAccounts(): Flow<List<EmployeeProfile>> {
        return employeeDao.observeRegisteredAccounts().map { list -> list.map { it.toDomain() } }
    }

    suspend fun getRegisteredAccounts(): List<EmployeeProfile> {
        return employeeDao.getRegisteredAccounts().map { it.toDomain() }
    }

    fun observeAllEmployees(): Flow<List<EmployeeProfile>> {
        return employeeDao.observeAllEmployees().map { list -> list.map { it.toDomain() } }
    }

    suspend fun getAllEmployees(): List<EmployeeProfile> {
        return employeeDao.getAllEmployees().map { it.toDomain() }
    }

    suspend fun loginOrRegisterUser(
        legajo: String,
        fullName: String
    ): Result<EmployeeProfile> {
        val normLegajo = legajo.trim().uppercase()
        val normName = fullName.trim().uppercase(spanishLocale)
        if (normLegajo.isBlank() || normName.isBlank()) {
            return Result.failure(IllegalArgumentException("Completá tu legajo y nombre."))
        }

        return database.withTransaction {
            val existing = employeeDao.getEmployeeByLegajo(normLegajo)
            val registered = employeeDao.getRegisteredAccounts()
            val alreadyRegistered = existing?.isRegisteredAccount == true

            if (!alreadyRegistered && registered.size >= MAX_REGISTERED_ACCOUNTS) {
                return@withTransaction Result.failure(
                    IllegalStateException(
                        "Ya alcanzaste el máximo de $MAX_REGISTERED_ACCOUNTS usuarios registrados. Eliminá uno para agregar otro."
                    )
                )
            }

            // En Login el Local no se pide: si ya tenía uno guardado se conserva, si es nuevo queda vacío
            val preservedStore = if (alreadyRegistered) existing?.storeName.orEmpty() else ""

            val account = EmployeeEntity(
                legajo = normLegajo,
                fullName = normName,
                storeName = preservedStore,
                isCurrentUser = true,
                isRegisteredAccount = true
            )

            employeeDao.clearCurrentUserFlags()
            employeeDao.upsertEmployee(account)
            Result.success(account.toDomain())
        }
    }

    suspend fun switchToRegisteredUser(legajo: String): Boolean {
        val normLegajo = legajo.trim().uppercase()
        return database.withTransaction {
            val target = employeeDao.getEmployeeByLegajo(normLegajo)
            if (target == null || !target.isRegisteredAccount) {
                false
            } else {
                employeeDao.clearCurrentUserFlags()
                employeeDao.setCurrentUser(normLegajo)
                true
            }
        }
    }

    suspend fun logoutCurrentUser() {
        employeeDao.clearCurrentUserFlags()
    }

    suspend fun removeRegisteredAccount(legajo: String) {
        val normLegajo = legajo.trim().uppercase()
        employeeDao.unregisterAccount(normLegajo)
    }

    suspend fun saveCurrentUser(profile: EmployeeProfile) {
        val normalized = profile.copy(
            legajo = profile.legajo.trim().uppercase(),
            fullName = profile.fullName.trim().uppercase(spanishLocale),
            storeName = profile.storeName.trim(),
            isCurrentUser = true,
            isRegisteredAccount = true
        )
        database.withTransaction {
            val previousUser = employeeDao.getCurrentUser()
            val changingLegajo = previousUser != null && previousUser.legajo != normalized.legajo

            employeeDao.clearCurrentUserFlags()

            if (changingLegajo && previousUser != null) {
                // Migra turnos sin colisión de clave primaria (nunca crashea si el otro legajo ya tiene turnos ese día)
                workShiftDao.migrateEmployeeLegajoIgnoringConflicts(
                    oldLegajo = previousUser.legajo,
                    newLegajo = normalized.legajo
                )
                employeeDao.unregisterAccount(previousUser.legajo)
            }

            employeeDao.upsertEmployee(normalized.toEntity())
        }
    }

    // --- Turnos Laborales (individuales y de equipo) ---

    fun observeShiftsForEmployee(legajo: String): Flow<List<WorkShift>> {
        return workShiftDao.observeShiftsForEmployee(legajo.trim().uppercase())
            .map { entities -> entities.map { it.toDomain() } }
    }

    fun observeShiftsInRange(
        legajo: String,
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<WorkShift>> {
        return workShiftDao.observeShiftsInRange(
            legajo = legajo.trim().uppercase(),
            startDateIso = startDate.toString(),
            endDateIso = endDate.toString()
        ).map { entities -> entities.map { it.toDomain() } }
    }

    fun observeTeamShiftsForDate(date: LocalDate): Flow<List<TeamShiftEntry>> {
        return combine(
            workShiftDao.observeShiftsByDate(date.toString()),
            employeeDao.observeAllEmployees()
        ) { shiftEntities, employeeEntities ->
            val employeesByLegajo = employeeEntities.associateBy { it.legajo }
            shiftEntities.map { shiftEntity ->
                val shift = shiftEntity.toDomain()
                val employee = employeesByLegajo[shift.employeeLegajo]?.toDomain()
                    ?: EmployeeProfile(
                        legajo = shift.employeeLegajo,
                        fullName = shift.employeeLegajo,
                        storeName = shift.storeName.orEmpty(),
                        isCurrentUser = false,
                        isRegisteredAccount = false
                    )
                TeamShiftEntry(employee = employee, shift = shift)
            }
        }
    }

    suspend fun getShift(legajo: String, date: LocalDate): WorkShift? {
        return workShiftDao.getShift(
            legajo = legajo.trim().uppercase(),
            dateIso = date.toString()
        )?.toDomain()
    }

    suspend fun getAllShiftsForEmployee(legajo: String): List<WorkShift> {
        return workShiftDao.getAllShiftsForEmployee(legajo.trim().uppercase())
            .map { it.toDomain() }
    }

    suspend fun getAllTeamSchedules(): List<Pair<EmployeeProfile, List<WorkShift>>> {
        val employees = employeeDao.getAllEmployees().map { it.toDomain() }
        val shiftsByLegajo = workShiftDao.getAllShifts()
            .map { it.toDomain() }
            .groupBy { it.employeeLegajo }

        val knownLegajos = employees.map { it.legajo }.toSet()
        val result = employees.map { employee ->
            employee to (shiftsByLegajo[employee.legajo] ?: emptyList())
        }.toMutableList()

        for ((legajo, shifts) in shiftsByLegajo) {
            if (legajo !in knownLegajos) {
                result.add(
                    EmployeeProfile(
                        legajo = legajo,
                        fullName = legajo,
                        isCurrentUser = false,
                        isRegisteredAccount = false
                    ) to shifts
                )
            }
        }
        return result.filter { it.second.isNotEmpty() || it.first.isCurrentUser }
    }

    suspend fun saveShift(shift: WorkShift, recordHistory: Boolean = true) {
        database.withTransaction {
            saveShiftInternal(shift, recordHistory)
        }
    }

    suspend fun saveShifts(shifts: List<WorkShift>, recordHistory: Boolean = true) {
        if (shifts.isEmpty()) return
        database.withTransaction {
            for (shift in shifts) {
                saveShiftInternal(shift, recordHistory)
            }
        }
    }

    suspend fun saveTeamSchedule(
        employees: List<EmployeeProfile>,
        shifts: List<WorkShift>,
        meta: DailyScheduleMeta? = null,
        recordHistoryForCurrentUser: Boolean = true
    ) {
        saveTeamScheduleBatch(
            employees = employees,
            shifts = shifts,
            dailyMetas = listOfNotNull(meta),
            recordHistoryForCurrentUser = recordHistoryForCurrentUser
        )
    }

    suspend fun saveTeamScheduleBatch(
        employees: List<EmployeeProfile>,
        shifts: List<WorkShift>,
        dailyMetas: List<DailyScheduleMeta>,
        recordHistoryForCurrentUser: Boolean = true
    ) {
        database.withTransaction {
            val currentUser = employeeDao.getCurrentUser()
            val currentLegajo = currentUser?.legajo

            if (employees.isNotEmpty()) {
                val normalizedEmployees = employees.map { emp ->
                    val normLegajo = emp.legajo.trim().uppercase()
                    val isCurrent = normLegajo == currentLegajo
                    val existing = employeeDao.getEmployeeByLegajo(normLegajo)
                    val isRegistered = existing?.isRegisteredAccount == true || isCurrent

                    // Prioridad estricta al nombre (y Local opcional) elegido por cualquier usuario registrado
                    EmployeeEntity(
                        legajo = normLegajo,
                        fullName = if (isRegistered && existing != null && existing.fullName.isNotBlank()) {
                            existing.fullName
                        } else {
                            emp.fullName.trim().uppercase(spanishLocale)
                        },
                        storeName = if (isRegistered && existing != null) {
                            existing.storeName
                        } else {
                            emp.storeName.trim().ifBlank { existing?.storeName.orEmpty() }
                        },
                        isCurrentUser = isCurrent,
                        isRegisteredAccount = isRegistered
                    )
                }
                employeeDao.upsertEmployees(normalizedEmployees)
            }

            for (shift in shifts) {
                val normLegajo = shift.employeeLegajo.trim().uppercase()
                val shouldLog = recordHistoryForCurrentUser && (normLegajo == currentLegajo)
                saveShiftInternal(shift.copy(employeeLegajo = normLegajo), recordHistory = shouldLog)
            }

            for (meta in dailyMetas) {
                val existing = dailyMetaDao.getMetaByDate(meta.date.toString())?.toDomain()
                val merged = DailyScheduleMeta(
                    date = meta.date,
                    storeName = meta.storeName.trim().ifBlank { existing?.storeName.orEmpty() },
                    scheduleVersion = meta.scheduleVersion.coerceAtLeast(1),
                    // Si el archivo importado trae foto nueva, se actualiza; si no, se conserva la foto local
                    imageFilePath = meta.imageFilePath?.takeIf { it.isNotBlank() } ?: existing?.imageFilePath,
                    expectedAssignments = meta.expectedAssignments ?: existing?.expectedAssignments,
                    expectedTotalHours = meta.expectedTotalHours ?: existing?.expectedTotalHours
                )
                dailyMetaDao.upsertMeta(merged.toEntity())
            }
        }
    }

    private suspend fun saveShiftInternal(shift: WorkShift, recordHistory: Boolean) {
        val normalizedShift = shift.copy(
            employeeLegajo = shift.employeeLegajo.trim().uppercase()
        )
        val existing = workShiftDao.getShift(
            legajo = normalizedShift.employeeLegajo,
            dateIso = normalizedShift.date.toString()
        )?.toDomain()

        val previousSummary = existing?.let {
            ShiftHoursCalculator.formatShiftSummary(it)
        } ?: "Sin datos"
        val newSummary = ShiftHoursCalculator.formatShiftSummary(normalizedShift)

        workShiftDao.upsertShift(normalizedShift.toEntity())

        if (recordHistory && previousSummary != newSummary) {
            modificationLogDao.insertLog(
                ModificationLogEntity(
                    timestampMillis = System.currentTimeMillis(),
                    shiftDateIso = normalizedShift.date.toString(),
                    employeeLegajo = normalizedShift.employeeLegajo,
                    previousSummary = previousSummary,
                    newSummary = newSummary,
                    scheduleVersion = normalizedShift.scheduleVersion
                )
            )
        }
    }

    suspend fun deleteShift(
        legajo: String,
        date: LocalDate,
        recordHistory: Boolean = true
    ) {
        val normalizedLegajo = legajo.trim().uppercase()
        database.withTransaction {
            val existing = workShiftDao.getShift(normalizedLegajo, date.toString())?.toDomain()
            if (existing != null) {
                workShiftDao.deleteShift(normalizedLegajo, date.toString())
                if (recordHistory) {
                    modificationLogDao.insertLog(
                        ModificationLogEntity(
                            timestampMillis = System.currentTimeMillis(),
                            shiftDateIso = date.toString(),
                            employeeLegajo = normalizedLegajo,
                            previousSummary = ShiftHoursCalculator.formatShiftSummary(existing),
                            newSummary = "Eliminado",
                            scheduleVersion = existing.scheduleVersion
                        )
                    )
                }
            }
        }
    }

    // --- Metadatos diarios (incluye ruta de foto original) ---

    fun observeDailyMeta(date: LocalDate): Flow<DailyScheduleMeta?> {
        return dailyMetaDao.observeMetaByDate(date.toString()).map { it?.toDomain() }
    }

    suspend fun getDailyMeta(date: LocalDate): DailyScheduleMeta? {
        return dailyMetaDao.getMetaByDate(date.toString())?.toDomain()
    }

    suspend fun getAllDailyMetas(): List<DailyScheduleMeta> {
        return dailyMetaDao.getAllMetas().map { it.toDomain() }
    }

    suspend fun saveDailyMeta(meta: DailyScheduleMeta) {
        dailyMetaDao.upsertMeta(meta.toEntity())
    }

    suspend fun clearDailyMetaImage(date: LocalDate) {
        dailyMetaDao.clearImagePath(date.toString())
    }

    suspend fun purgeExpiredSchedulePhotos(
        appContext: Context,
        maxAgeDays: Long = SchedulePhotoStorage.LOCAL_PHOTO_RETENTION_DAYS,
        referenceDate: LocalDate = LocalDate.now()
    ): Int {
        val filesToDelete = mutableListOf<File>()
        database.withTransaction {
            val allMetas = dailyMetaDao.getAllMetas()
            for (meta in allMetas) {
                val path = meta.imageFilePath?.takeIf { it.isNotBlank() } ?: continue
                val date = runCatching { LocalDate.parse(meta.dateIso) }.getOrNull() ?: continue
                if (!SchedulePhotoStorage.isDateWithinRetention(date, maxAgeDays, referenceDate)) {
                    filesToDelete.add(File(path))
                    dailyMetaDao.clearImagePath(meta.dateIso)
                }
            }
        }
        return withContext(Dispatchers.IO) {
            var deletedCount = 0
            for (file in filesToDelete) {
                if (file.exists() && runCatching { file.delete() }.getOrDefault(false)) {
                    deletedCount++
                }
            }
            deletedCount + SchedulePhotoStorage.purgeExpiredPhotosInDirectory(
                directory = SchedulePhotoStorage.photosDirectory(appContext),
                maxAgeDays = maxAgeDays,
                referenceDate = referenceDate
            )
        }
    }

    suspend fun deleteTeamScheduleForDate(
        date: LocalDate,
        recordHistoryForCurrentUser: Boolean = true
    ) {
        val dateIso = date.toString()
        database.withTransaction {
            val currentUser = employeeDao.getCurrentUser()
            if (recordHistoryForCurrentUser && currentUser != null) {
                val existing = workShiftDao.getShift(currentUser.legajo, dateIso)?.toDomain()
                if (existing != null) {
                    modificationLogDao.insertLog(
                        ModificationLogEntity(
                            timestampMillis = System.currentTimeMillis(),
                            shiftDateIso = dateIso,
                            employeeLegajo = currentUser.legajo,
                            previousSummary = ShiftHoursCalculator.formatShiftSummary(existing),
                            newSummary = "Eliminado",
                            scheduleVersion = existing.scheduleVersion
                        )
                    )
                }
            }
            workShiftDao.deleteAllShiftsByDate(dateIso)
            dailyMetaDao.deleteMetaByDate(dateIso)
        }
    }

    fun observeSavedScheduleDays(): Flow<List<SavedScheduleDay>> {
        return combine(
            workShiftDao.observeDatesWithShifts(),
            dailyMetaDao.observeAllMetas()
        ) { shiftDateIsos, metaEntities ->
            val metasByDate = metaEntities.associateBy { it.dateIso }
            val allDateIsos = (shiftDateIsos + metaEntities.map { it.dateIso }).distinct()

            allDateIsos
                .mapNotNull { iso -> runCatching { LocalDate.parse(iso) }.getOrNull() }
                .sortedDescending()
                .map { date ->
                    val path = metasByDate[date.toString()]?.imageFilePath?.takeIf { it.isNotBlank() }
                    val fileExists = path?.let {
                        val file = File(it)
                        file.exists() && file.length() > 0L
                    } == true
                    SavedScheduleDay(
                        date = date,
                        imageFilePath = if (fileExists) path else null,
                        hasPhoto = fileExists
                    )
                }
        }.flowOn(Dispatchers.IO)
    }

    suspend fun deleteTeamSchedulesForDates(
        dates: Collection<LocalDate>,
        recordHistoryForCurrentUser: Boolean = true
    ) {
        if (dates.isEmpty()) return
        val filesToDelete = mutableListOf<File>()
        database.withTransaction {
            val currentUser = employeeDao.getCurrentUser()
            for (date in dates) {
                val dateIso = date.toString()
                val meta = dailyMetaDao.getMetaByDate(dateIso)
                meta?.imageFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                    filesToDelete.add(File(path))
                }
                if (recordHistoryForCurrentUser && currentUser != null) {
                    val existing = workShiftDao.getShift(currentUser.legajo, dateIso)?.toDomain()
                    if (existing != null) {
                        modificationLogDao.insertLog(
                            ModificationLogEntity(
                                timestampMillis = System.currentTimeMillis(),
                                shiftDateIso = dateIso,
                                employeeLegajo = currentUser.legajo,
                                previousSummary = ShiftHoursCalculator.formatShiftSummary(existing),
                                newSummary = "Eliminado",
                                scheduleVersion = existing.scheduleVersion
                            )
                        )
                    }
                }
                workShiftDao.deleteAllShiftsByDate(dateIso)
                dailyMetaDao.deleteMetaByDate(dateIso)
            }
        }
        withContext(Dispatchers.IO) {
            filesToDelete.forEach { SchedulePhotoStorage.deleteFileSafely(it) }
        }
    }

    // --- Historial de Modificaciones ---

    fun observeModificationLogs(): Flow<List<ModificationLog>> {
        return modificationLogDao.observeAllLogs().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    suspend fun clearModificationLogs() {
        modificationLogDao.clearAllLogs()
    }

    // --- Conversores internos ---

    private fun EmployeeEntity.toDomain() = EmployeeProfile(
        legajo = legajo,
        fullName = fullName,
        storeName = storeName,
        isCurrentUser = isCurrentUser,
        isRegisteredAccount = isRegisteredAccount
    )

    private fun EmployeeProfile.toEntity() = EmployeeEntity(
        legajo = legajo,
        fullName = fullName,
        storeName = storeName,
        isCurrentUser = isCurrentUser,
        isRegisteredAccount = isRegisteredAccount
    )

    private fun WorkShiftEntity.toDomain() = WorkShift(
        date = LocalDate.parse(dateIso),
        employeeLegajo = employeeLegajo,
        status = runCatching { ShiftStatus.valueOf(status) }.getOrDefault(ShiftStatus.OFF),
        startTime = startTimeIso?.let { LocalTime.parse(it) },
        endTime = endTimeIso?.let { LocalTime.parse(it) },
        storeName = storeName,
        scheduleVersion = scheduleVersion,
        displayOrder = displayOrder
    )

    private fun WorkShift.toEntity() = WorkShiftEntity(
        dateIso = date.toString(),
        employeeLegajo = employeeLegajo,
        status = status.name,
        startTimeIso = if (status == ShiftStatus.WORKING) startTime?.format(timeFormatter) else null,
        endTimeIso = if (status == ShiftStatus.WORKING) endTime?.format(timeFormatter) else null,
        storeName = storeName,
        scheduleVersion = scheduleVersion,
        displayOrder = displayOrder
    )

    private fun ModificationLogEntity.toDomain() = ModificationLog(
        id = id,
        timestampMillis = timestampMillis,
        shiftDate = LocalDate.parse(shiftDateIso),
        employeeLegajo = employeeLegajo,
        previousSummary = previousSummary,
        newSummary = newSummary,
        scheduleVersion = scheduleVersion
    )

    private fun DailyScheduleMetaEntity.toDomain() = DailyScheduleMeta(
        date = LocalDate.parse(dateIso),
        storeName = storeName,
        scheduleVersion = scheduleVersion,
        imageFilePath = imageFilePath,
        expectedAssignments = expectedAssignments,
        expectedTotalHours = expectedTotalHours
    )

    private fun DailyScheduleMeta.toEntity() = DailyScheduleMetaEntity(
        dateIso = date.toString(),
        storeName = storeName.trim(),
        scheduleVersion = scheduleVersion.coerceAtLeast(1),
        imageFilePath = imageFilePath,
        expectedAssignments = expectedAssignments,
        expectedTotalHours = expectedTotalHours
    )

    companion object {
        const val MAX_REGISTERED_ACCOUNTS = 3
    }
}