package com.graficasbk.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.graficasbk.app.data.local.AppDatabase
import com.graficasbk.app.data.local.entity.DailyScheduleMetaEntity
import com.graficasbk.app.data.local.entity.EmployeeEntity
import com.graficasbk.app.data.local.entity.ModificationLogEntity
import com.graficasbk.app.data.local.entity.WorkShiftEntity
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ModificationLog
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SavedScheduleDay(
    val date: LocalDate,
    val imageFilePath: String?,
    val hasPhoto: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleRepository(
    private val database: AppDatabase
) {
    private val employeeDao = database.employeeDao()
    private val workShiftDao = database.workShiftDao()
    private val modificationLogDao = database.modificationLogDao()
    private val dailyMetaDao = database.dailyScheduleMetaDao()

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val spanishLocale: Locale = Locale.forLanguageTag("es-AR")

    private fun observeOwnerLegajo(): Flow<String> {
        return employeeDao.observeCurrentUser()
            .map { it?.legajo ?: DEFAULT_OWNER_LEGAJO }
            .distinctUntilChanged()
    }

    private suspend fun currentOwnerLegajo(): String {
        return employeeDao.getCurrentUser()?.legajo ?: DEFAULT_OWNER_LEGAJO
    }

    private suspend fun insertModificationLog(log: ModificationLogEntity) {
        modificationLogDao.insertLog(log)
        modificationLogDao.trimLogsForOwner(log.ownerLegajo, MAX_MODIFICATION_LOGS_PER_OWNER)
    }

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

    /**
     * Observa los empleados distintos que tuvieron alguna asignación en los últimos [daysBack] días
     * (y fechas futuras cargadas) para la cuenta activa, ordenados alfabéticamente.
     */
    fun observeRecentEmployees(daysBack: Long = 30L): Flow<List<EmployeeProfile>> {
        val fromDateIso = LocalDate.now().minusDays(daysBack.coerceAtLeast(1L)).toString()
        return observeOwnerLegajo().flatMapLatest { owner ->
            combine(
                workShiftDao.observeDistinctEmployeeLegajosSince(owner, fromDateIso),
                employeeDao.observeAllEmployees()
            ) { recentLegajos, employeeEntities ->
                val employeesByLegajo = employeeEntities.associateBy { it.legajo }
                recentLegajos
                    .distinct()
                    .map { legajo ->
                        employeesByLegajo[legajo]?.toDomain()
                            ?: EmployeeProfile(
                                legajo = legajo,
                                fullName = legajo,
                                isCurrentUser = false,
                                isRegisteredAccount = false
                            )
                    }
                    .sortedWith(
                        compareBy<EmployeeProfile>(
                            { it.fullName.lowercase(spanishLocale) },
                            { it.legajo }
                        )
                    )
            }
        }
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
        val filesToDelete = mutableListOf<File>()
        database.withTransaction {
            dailyMetaDao.getAllMetas(normLegajo).forEach { meta ->
                meta.imageFilePath?.takeIf { it.isNotBlank() }?.let { filesToDelete.add(File(it)) }
            }
            workShiftDao.deleteAllForOwner(normLegajo)
            dailyMetaDao.deleteAllForOwner(normLegajo)
            modificationLogDao.clearAllLogs(normLegajo)
            employeeDao.unregisterAccount(normLegajo)
        }
        withContext(Dispatchers.IO) {
            filesToDelete.forEach { SchedulePhotoStorage.deleteFileSafely(it) }
        }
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
                // Migra dueño de planillas, horarios propios, metadatos e historial sin colisiones de PK
                workShiftDao.migrateOwnerLegajoIgnoringConflicts(
                    oldOwner = previousUser.legajo,
                    newOwner = normalized.legajo
                )
                workShiftDao.migrateEmployeeLegajoIgnoringConflicts(
                    ownerLegajo = normalized.legajo,
                    oldLegajo = previousUser.legajo,
                    newLegajo = normalized.legajo
                )
                dailyMetaDao.migrateOwnerLegajoIgnoringConflicts(
                    oldOwner = previousUser.legajo,
                    newOwner = normalized.legajo
                )
                modificationLogDao.migrateOwnerLegajo(
                    oldOwner = previousUser.legajo,
                    newOwner = normalized.legajo
                )
                modificationLogDao.trimLogsForOwner(
                    ownerLegajo = normalized.legajo,
                    maxEntries = MAX_MODIFICATION_LOGS_PER_OWNER
                )
                employeeDao.unregisterAccount(previousUser.legajo)
            }

            employeeDao.upsertEmployee(normalized.toEntity())
        }
    }

    // --- Horarios Laborales (aislados por cuenta activa ownerLegajo) ---

    fun observeShiftsForEmployee(legajo: String): Flow<List<WorkShift>> {
        val normLegajo = legajo.trim().uppercase()
        return observeOwnerLegajo().flatMapLatest { owner ->
            workShiftDao.observeShiftsForEmployee(owner, normLegajo)
                .map { entities -> entities.map { it.toDomain() } }
        }
    }

    fun observeShiftsInRange(
        legajo: String,
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<WorkShift>> {
        val normLegajo = legajo.trim().uppercase()
        return observeOwnerLegajo().flatMapLatest { owner ->
            workShiftDao.observeShiftsInRange(
                ownerLegajo = owner,
                legajo = normLegajo,
                startDateIso = startDate.toString(),
                endDateIso = endDate.toString()
            ).map { entities -> entities.map { it.toDomain() } }
        }
    }

    fun observeTeamShiftsForDate(date: LocalDate): Flow<List<TeamShiftEntry>> {
        return observeOwnerLegajo().flatMapLatest { owner ->
            combine(
                workShiftDao.observeShiftsByDate(owner, date.toString()),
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
    }

    suspend fun getTeamShiftsForDate(date: LocalDate): List<TeamShiftEntry> {
        return observeTeamShiftsForDate(date).first()
    }

    suspend fun getShift(legajo: String, date: LocalDate): WorkShift? {
        val owner = currentOwnerLegajo()
        return workShiftDao.getShift(
            ownerLegajo = owner,
            legajo = legajo.trim().uppercase(),
            dateIso = date.toString()
        )?.toDomain()
    }

    suspend fun getAllShiftsForEmployee(legajo: String): List<WorkShift> {
        val owner = currentOwnerLegajo()
        return workShiftDao.getAllShiftsForEmployee(owner, legajo.trim().uppercase())
            .map { it.toDomain() }
    }

    suspend fun getAllTeamSchedules(): List<Pair<EmployeeProfile, List<WorkShift>>> {
        val owner = currentOwnerLegajo()
        val employees = employeeDao.getAllEmployees().map { it.toDomain() }
        val shiftsByLegajo = workShiftDao.getAllShifts(owner)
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
            val owner = currentOwnerLegajo()
            saveShiftInternal(owner, shift, recordHistory)
        }
    }

    suspend fun saveShifts(shifts: List<WorkShift>, recordHistory: Boolean = true) {
        if (shifts.isEmpty()) return
        database.withTransaction {
            val owner = currentOwnerLegajo()
            for (shift in shifts) {
                saveShiftInternal(owner, shift, recordHistory)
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
            val owner = currentLegajo ?: DEFAULT_OWNER_LEGAJO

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
                saveShiftInternal(
                    owner = owner,
                    shift = shift.copy(employeeLegajo = normLegajo),
                    recordHistory = shouldLog
                )
            }

            for (meta in dailyMetas) {
                val existing = dailyMetaDao.getMetaByDate(owner, meta.date.toString())?.toDomain()
                val merged = DailyScheduleMeta(
                    date = meta.date,
                    storeName = meta.storeName.trim().ifBlank { existing?.storeName.orEmpty() },
                    scheduleVersion = meta.scheduleVersion.coerceAtLeast(1),
                    imageFilePath = meta.imageFilePath?.takeIf { it.isNotBlank() } ?: existing?.imageFilePath,
                    expectedAssignments = meta.expectedAssignments ?: existing?.expectedAssignments,
                    expectedTotalHours = meta.expectedTotalHours ?: existing?.expectedTotalHours
                )
                dailyMetaDao.upsertMeta(merged.toEntity(owner))
            }
        }
    }

    private suspend fun saveShiftInternal(
        owner: String,
        shift: WorkShift,
        recordHistory: Boolean
    ) {
        val normalizedShift = shift.copy(
            employeeLegajo = shift.employeeLegajo.trim().uppercase()
        )
        val existing = workShiftDao.getShift(
            ownerLegajo = owner,
            legajo = normalizedShift.employeeLegajo,
            dateIso = normalizedShift.date.toString()
        )?.toDomain()

        val previousSummary = existing?.let {
            ShiftHoursCalculator.formatShiftSummary(it)
        } ?: "Sin datos"
        val newSummary = ShiftHoursCalculator.formatShiftSummary(normalizedShift)

        workShiftDao.upsertShift(normalizedShift.toEntity(owner))

        if (recordHistory && previousSummary != newSummary) {
            insertModificationLog(
                ModificationLogEntity(
                    ownerLegajo = owner,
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
            val owner = currentOwnerLegajo()
            val existing = workShiftDao.getShift(owner, normalizedLegajo, date.toString())?.toDomain()
            if (existing != null) {
                workShiftDao.deleteShift(owner, normalizedLegajo, date.toString())
                if (recordHistory) {
                    insertModificationLog(
                        ModificationLogEntity(
                            ownerLegajo = owner,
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

    // --- Metadatos diarios (incluye ruta de foto original, aislados por ownerLegajo) ---

    fun observeDailyMeta(date: LocalDate): Flow<DailyScheduleMeta?> {
        return observeOwnerLegajo().flatMapLatest { owner ->
            dailyMetaDao.observeMetaByDate(owner, date.toString()).map { it?.toDomain() }
        }
    }

    suspend fun getDailyMeta(date: LocalDate): DailyScheduleMeta? {
        val owner = currentOwnerLegajo()
        return dailyMetaDao.getMetaByDate(owner, date.toString())?.toDomain()
    }

    suspend fun getAllDailyMetas(): List<DailyScheduleMeta> {
        val owner = currentOwnerLegajo()
        return dailyMetaDao.getAllMetas(owner).map { it.toDomain() }
    }

    suspend fun saveDailyMeta(meta: DailyScheduleMeta) {
        val owner = currentOwnerLegajo()
        dailyMetaDao.upsertMeta(meta.toEntity(owner))
    }

    suspend fun clearDailyMetaImage(date: LocalDate) {
        val owner = currentOwnerLegajo()
        dailyMetaDao.clearImagePath(owner, date.toString())
    }

    suspend fun purgeExpiredSchedulePhotos(
        appContext: Context,
        maxAgeDays: Long = SchedulePhotoStorage.LOCAL_PHOTO_RETENTION_DAYS,
        referenceDate: LocalDate = LocalDate.now()
    ): Int {
        val filesToDelete = mutableListOf<File>()
        database.withTransaction {
            val owner = currentOwnerLegajo()
            val allMetas = dailyMetaDao.getAllMetas(owner)
            for (meta in allMetas) {
                val path = meta.imageFilePath?.takeIf { it.isNotBlank() } ?: continue
                val date = runCatching { LocalDate.parse(meta.dateIso) }.getOrNull() ?: continue
                if (!SchedulePhotoStorage.isDateWithinRetention(date, maxAgeDays, referenceDate)) {
                    filesToDelete.add(File(path))
                    dailyMetaDao.clearImagePath(owner, meta.dateIso)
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
            val owner = currentUser?.legajo ?: DEFAULT_OWNER_LEGAJO
            if (recordHistoryForCurrentUser && currentUser != null) {
                val existing = workShiftDao.getShift(owner, currentUser.legajo, dateIso)?.toDomain()
                if (existing != null) {
                    insertModificationLog(
                        ModificationLogEntity(
                            ownerLegajo = owner,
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
            workShiftDao.deleteAllShiftsByDate(owner, dateIso)
            dailyMetaDao.deleteMetaByDate(owner, dateIso)
        }
    }

    fun observeSavedScheduleDays(): Flow<List<SavedScheduleDay>> {
        return observeOwnerLegajo().flatMapLatest { owner ->
            combine(
                workShiftDao.observeDatesWithShifts(owner),
                dailyMetaDao.observeAllMetas(owner)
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
            val owner = currentUser?.legajo ?: DEFAULT_OWNER_LEGAJO
            for (date in dates) {
                val dateIso = date.toString()
                val meta = dailyMetaDao.getMetaByDate(owner, dateIso)
                meta?.imageFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                    filesToDelete.add(File(path))
                }
                if (recordHistoryForCurrentUser && currentUser != null) {
                    val existing = workShiftDao.getShift(owner, currentUser.legajo, dateIso)?.toDomain()
                    if (existing != null) {
                        insertModificationLog(
                            ModificationLogEntity(
                                ownerLegajo = owner,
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
                workShiftDao.deleteAllShiftsByDate(owner, dateIso)
                dailyMetaDao.deleteMetaByDate(owner, dateIso)
            }
        }
        withContext(Dispatchers.IO) {
            filesToDelete.forEach { SchedulePhotoStorage.deleteFileSafely(it) }
        }
    }

    // --- Historial de Modificaciones (aislado por ownerLegajo, máx. 100 entradas) ---

    fun observeModificationLogs(): Flow<List<ModificationLog>> {
        return observeOwnerLegajo().flatMapLatest { owner ->
            modificationLogDao.observeAllLogs(owner).map { entities ->
                entities.map { it.toDomain() }
            }
        }
    }

    suspend fun clearModificationLogs() {
        val owner = currentOwnerLegajo()
        modificationLogDao.clearAllLogs(owner)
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

    private fun WorkShift.toEntity(ownerLegajo: String) = WorkShiftEntity(
        ownerLegajo = ownerLegajo,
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

    private fun DailyScheduleMeta.toEntity(ownerLegajo: String) = DailyScheduleMetaEntity(
        ownerLegajo = ownerLegajo,
        dateIso = date.toString(),
        storeName = storeName.trim(),
        scheduleVersion = scheduleVersion.coerceAtLeast(1),
        imageFilePath = imageFilePath,
        expectedAssignments = expectedAssignments,
        expectedTotalHours = expectedTotalHours
    )

    companion object {
        const val MAX_REGISTERED_ACCOUNTS = 3
        const val MAX_MODIFICATION_LOGS_PER_OWNER = 100
        private const val DEFAULT_OWNER_LEGAJO = ""
    }
}