package com.graficasbk.app.data.remote

import android.content.Context
import com.graficasbk.app.data.preferences.ManualShiftStore
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.domain.model.WorkShift
import com.graficasbk.app.domain.ocr.BkScheduleParser
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.UUID

interface CloudLocalScheduleStore {
    suspend fun getShift(legajo: String, date: LocalDate): WorkShift?
    suspend fun saveShift(shift: WorkShift, recordHistory: Boolean)
    suspend fun getTeamShiftsForDate(date: LocalDate): List<TeamShiftEntry>
    suspend fun getDailyMeta(date: LocalDate): DailyScheduleMeta?
    suspend fun getAllDatesWithSchedules(): List<LocalDate>
    suspend fun saveTeamScheduleBatch(
        employees: List<EmployeeProfile>,
        shifts: List<WorkShift>,
        dailyMetas: List<DailyScheduleMeta>
    )
}

interface CloudPhotoPersistence {
    fun hasValidLocalPhoto(path: String?): Boolean
    suspend fun saveDownloadedPhoto(
        date: LocalDate,
        jpegBytes: ByteArray,
        ownerLegajo: String? = null
    ): String?
    suspend fun compressPhotoForUpload(sourcePath: String): ByteArray?
}

object NoOpManualShiftStore : ManualShiftStore {
    override fun isManual(legajo: String, date: LocalDate): Boolean = false
    override fun markManual(legajo: String, date: LocalDate) = Unit
    override fun clearManual(legajo: String, date: LocalDate) = Unit
}

class RepositoryCloudLocalStore(
    private val repository: ScheduleRepository
) : CloudLocalScheduleStore {

    override suspend fun getShift(legajo: String, date: LocalDate): WorkShift? {
        return repository.getShift(legajo, date)
    }

    override suspend fun saveShift(shift: WorkShift, recordHistory: Boolean) {
        repository.saveShift(shift, recordHistory = recordHistory)
    }

    override suspend fun getTeamShiftsForDate(date: LocalDate): List<TeamShiftEntry> {
        return repository.getTeamShiftsForDate(date)
    }

    override suspend fun getDailyMeta(date: LocalDate): DailyScheduleMeta? {
        return repository.getDailyMeta(date)
    }

    override suspend fun getAllDatesWithSchedules(): List<LocalDate> {
        val shiftDates = repository.getAllTeamSchedules()
            .flatMap { (_, shifts) -> shifts.map { it.date } }
        val metaDates = repository.getAllDailyMetas().map { it.date }
        return (shiftDates + metaDates).distinct().sorted()
    }

    override suspend fun saveTeamScheduleBatch(
        employees: List<EmployeeProfile>,
        shifts: List<WorkShift>,
        dailyMetas: List<DailyScheduleMeta>
    ) {
        repository.saveTeamScheduleBatch(
            employees = employees,
            shifts = shifts,
            dailyMetas = dailyMetas,
            recordHistoryForCurrentUser = true
        )
    }
}

class AndroidCloudPhotoPersistence(
    private val appContext: Context
) : CloudPhotoPersistence {

    override fun hasValidLocalPhoto(path: String?): Boolean {
        val cleanPath = path?.takeIf { it.isNotBlank() } ?: return false
        return SchedulePhotoStorage.isValidImageFile(File(cleanPath))
    }

    override suspend fun saveDownloadedPhoto(
        date: LocalDate,
        jpegBytes: ByteArray,
        ownerLegajo: String?
    ): String? {
        if (jpegBytes.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            val dir = SchedulePhotoStorage.photosDirectory(appContext)
            val staged = File(dir, ".cloud_dl_${date}_${UUID.randomUUID()}.jpg")
            try {
                FileOutputStream(staged).use { it.write(jpegBytes) }
                SchedulePhotoStorage.importStagedPhotoToDate(
                    context = appContext,
                    stagedFile = staged,
                    date = date,
                    ownerLegajo = ownerLegajo
                )?.absolutePath
            } catch (_: Throwable) {
                SchedulePhotoStorage.deleteFileSafely(staged)
                null
            }
        }
    }

    override suspend fun compressPhotoForUpload(sourcePath: String): ByteArray? {
        val file = File(sourcePath)
        if (!file.exists() || !file.isFile) return null
        return withContext(Dispatchers.IO) {
            val out = ByteArrayOutputStream()
            val ok = SchedulePhotoStorage.compressPhotoForExport(
                sourceFile = file,
                outputStream = out,
                maxEdgePx = SchedulePhotoStorage.EXPORT_MAX_EDGE_PX,
                jpegQuality = SchedulePhotoStorage.EXPORT_JPEG_QUALITY
            )
            if (ok && out.size() > 0) out.toByteArray() else null
        }
    }
}

data class PendingCloudDay(
    val date: LocalDate,
    val item: CloudScheduleItemDto,
    val needsScheduleUpdate: Boolean,
    val needsPhotoDownload: Boolean,
    val hasUnresolvedManualConflict: Boolean = false
)

data class PendingCloudUpdate(
    val storeId: String,
    val storeName: String,
    val activePassword: String,
    val serverTimeMs: Long,
    val days: List<PendingCloudDay>
) {
    val schedulesCount: Int
        get() = days.count { it.needsScheduleUpdate }

    val photosToDownloadCount: Int
        get() = days.count { it.needsPhotoDownload }

    val hasOnlyManualConflicts: Boolean
        get() = schedulesCount == 0 &&
                photosToDownloadCount == 0 &&
                days.any { it.hasUnresolvedManualConflict }
}

data class CloudShiftConflict(
    val date: LocalDate,
    val employeeLegajo: String,
    val manualShift: WorkShift,
    val cloudShift: WorkShift,
    val cloudUpdatedAtMs: Long = 0L
)

sealed class CloudSyncCheckResult {
    data object SkippedSilently : CloudSyncCheckResult()
    data class UpToDate(val storeName: String) : CloudSyncCheckResult()
    data class UpdatesAvailable(val pending: PendingCloudUpdate) : CloudSyncCheckResult()
    data class Error(
        val message: String,
        val needsConfiguration: Boolean = false,
        val isRateLimitError: Boolean = false
    ) : CloudSyncCheckResult()
}

sealed class CloudSyncDownloadResult {
    data class Success(
        val storeName: String,
        val updatedDays: Int,
        val downloadedPhotos: Int,
        val failedPhotos: Int,
        val conflicts: List<CloudShiftConflict> = emptyList()
    ) : CloudSyncDownloadResult()

    data class Error(
        val message: String,
        val needsConfiguration: Boolean = false
    ) : CloudSyncDownloadResult()
}

sealed class CloudSyncUploadResult {
    data class Success(
        val date: LocalDate,
        val uploadedPhoto: Boolean
    ) : CloudSyncUploadResult()

    data class Error(
        val message: String,
        val needsEditorConfig: Boolean = false
    ) : CloudSyncUploadResult()
}

data class CloudSyncBatchUploadResult(
    val uploadedDays: Int,
    val uploadedPhotos: Int,
    val failedDays: Int,
    val firstErrorMessage: String? = null
)

private sealed interface QuotaDecision {
    data object Allowed : QuotaDecision
    data object SilentSkip : QuotaDecision
    data class Blocked(val message: String) : QuotaDecision
}

class CloudSyncManager(
    private val client: CloudScheduleClient,
    private val store: CloudSyncStore,
    private val localStore: CloudLocalScheduleStore,
    private val photoPersistence: CloudPhotoPersistence,
    private val manualShiftStore: ManualShiftStore = NoOpManualShiftStore,
    private val enforceQuota: Boolean = true,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val nowMillisProvider: () -> Long = { System.currentTimeMillis() }
) {

    val isClientConfigured: Boolean
        get() = client.isConfigured

    suspend fun verifyAndSaveReaderCredentials(
        storeId: String,
        password: String
    ): CloudApiResult<CloudVerifiedStore> = withContext(ioDispatcher) {
        val cleanStore = CloudSyncPreferences.normalizeStoreId(storeId)
        val cleanPass = password.trim()
        if (cleanStore.isBlank() || cleanPass.isBlank()) {
            return@withContext CloudApiResult.Error("Ingresá el código de tienda y la contraseña.")
        }

        val result = client.verifyCredentials(cleanStore, cleanPass)
        if (result is CloudApiResult.Success) {
            store.saveReaderCredentials(
                storeId = result.data.storeId,
                readerPassword = cleanPass,
                verifiedStoreName = result.data.storeName
            )
        } else {
            store.setConnectionStatus(CloudConnectionStatus.DISCONNECTED)
        }
        result
    }

    suspend fun verifyAndSaveEditorCredentials(
        storeId: String,
        editorPassword: String
    ): CloudApiResult<CloudVerifiedStore> = withContext(ioDispatcher) {
        val cleanStore = CloudSyncPreferences.normalizeStoreId(storeId)
        val cleanPass = editorPassword.trim()
        if (cleanStore.isBlank() || cleanPass.isBlank()) {
            return@withContext CloudApiResult.Error("Ingresá el código de tienda y la contraseña de editor.")
        }

        when (val result = client.verifyCredentials(cleanStore, cleanPass)) {
            is CloudApiResult.Error -> {
                store.setConnectionStatus(CloudConnectionStatus.DISCONNECTED)
                result
            }
            is CloudApiResult.Success -> {
                if (result.data.role != CloudRole.EDITOR) {
                    CloudApiResult.Error(
                        message = "Esa contraseña es solo de lectura. Ingresá la contraseña de editor.",
                        httpCode = 403,
                        isAuthError = true
                    )
                } else {
                    store.saveEditorCredentials(
                        storeId = result.data.storeId,
                        editorPassword = cleanPass,
                        verifiedStoreName = result.data.storeName
                    )
                    result
                }
            }
        }
    }

    /**
     * Paso 1: Consulta a Cloudflare si hay planillas nuevas/modificadas/borradas, fotos faltantes
     * o discrepancias sin resolver con horarios cargados manualmente (hoy o futuro).
     */
    suspend fun checkForCloudUpdates(
        isAuto: Boolean,
        currentUserLegajo: String? = null,
        lookbackDays: Long = SchedulePhotoStorage.EXPORT_PHOTO_MAX_AGE_DAYS
    ): CloudSyncCheckResult = withContext(ioDispatcher) {
        if (!client.isConfigured) {
            return@withContext if (isAuto) {
                CloudSyncCheckResult.SkippedSilently
            } else {
                CloudSyncCheckResult.Error("La sincronización en la nube no está configurada.")
            }
        }

        val settings = store.settings.value
        val activePassword = settings.readerPassword.ifBlank { settings.editorPassword }
        if (settings.storeId.isBlank() || activePassword.isBlank()) {
            return@withContext if (isAuto) {
                CloudSyncCheckResult.SkippedSilently
            } else {
                CloudSyncCheckResult.Error(
                    message = "Primero configurá el código de tienda y contraseña en Opciones.",
                    needsConfiguration = true
                )
            }
        }

        val today = todayProvider()
        val nowMs = nowMillisProvider()

        when (val quotaDecision = evaluateQuota(today = today, nowMs = nowMs, isAuto = isAuto)) {
            QuotaDecision.SilentSkip -> return@withContext CloudSyncCheckResult.SkippedSilently
            is QuotaDecision.Blocked -> {
                return@withContext CloudSyncCheckResult.Error(
                    message = quotaDecision.message,
                    isRateLimitError = true
                )
            }
            QuotaDecision.Allowed -> Unit
        }

        store.recordSyncRequest(today = today, nowMs = nowMs, isAuto = isAuto)

        val fromDate = today.minusDays(lookbackDays.coerceAtLeast(1L))
        val bundle = when (
            val fetchResult = client.fetchSchedules(
                storeId = settings.storeId,
                password = activePassword,
                fromDate = fromDate,
                sinceEpochMs = 0L
            )
        ) {
            is CloudApiResult.Error -> {
                store.setConnectionStatus(CloudConnectionStatus.DISCONNECTED)
                return@withContext CloudSyncCheckResult.Error(
                    message = fetchResult.message,
                    needsConfiguration = fetchResult.isAuthError
                )
            }
            is CloudApiResult.Success -> {
                store.setConnectionStatus(CloudConnectionStatus.CONNECTED)
                fetchResult.data
            }
        }

        val normCurrentLegajo = currentUserLegajo?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val pendingDays = mutableListOf<PendingCloudDay>()

        for (item in bundle.schedules) {
            val date = runCatching { LocalDate.parse(item.date) }.getOrNull() ?: continue
            val localEntries = localStore.getTeamShiftsForDate(date)
            val localMeta = localStore.getDailyMeta(date)
            val savedDayUpdatedMs = store.getDayUpdatedAtMs(date)

            val needsScheduleUpdate = localEntries.isEmpty() || item.updatedAtMs > savedDayUpdatedMs
            val needsPhotoDownload = if (item.hasPhoto) {
                val localPhotoValid = photoPersistence.hasValidLocalPhoto(localMeta?.imageFilePath)
                val cachedSha = store.getPhotoSha256(date)
                val sameHash = !item.photoSha256.isNullOrBlank() && cachedSha == item.photoSha256
                !(localPhotoValid && sameHash)
            } else {
                false
            }

            val hasUnresolvedConflict = detectUnresolvedManualConflict(
                date = date,
                today = today,
                normCurrentLegajo = normCurrentLegajo,
                item = item
            ) != null

            if (needsScheduleUpdate || needsPhotoDownload || hasUnresolvedConflict) {
                pendingDays.add(
                    PendingCloudDay(
                        date = date,
                        item = item,
                        needsScheduleUpdate = needsScheduleUpdate,
                        needsPhotoDownload = needsPhotoDownload,
                        hasUnresolvedManualConflict = hasUnresolvedConflict
                    )
                )
            }
        }

        if (pendingDays.isEmpty()) {
            val summary = "Al día (${bundle.storeName})"
            store.updateLastSync(
                epochMs = maxOf(settings.lastSyncEpochMs, bundle.serverTimeMs),
                summary = summary
            )
            return@withContext CloudSyncCheckResult.UpToDate(storeName = bundle.storeName)
        }

        CloudSyncCheckResult.UpdatesAvailable(
            pending = PendingCloudUpdate(
                storeId = settings.storeId,
                storeName = bundle.storeName,
                activePassword = activePassword,
                serverTimeMs = bundle.serverTimeMs,
                days = pendingDays
            )
        )
    }

    /**
     * Paso 2: Descarga únicamente las fotos faltantes/actualizadas y guarda las planillas en Room.
     * Protege horarios cargados manualmente por el usuario actual para hoy o fechas futuras.
     */
    suspend fun applyPendingCloudUpdate(
        pending: PendingCloudUpdate,
        currentUserLegajo: String?,
        onProgress: ((fraction: Float, message: String) -> Unit)? = null
    ): CloudSyncDownloadResult = withContext(ioDispatcher) {
        val today = todayProvider()
        val normCurrentLegajo = currentUserLegajo?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val photoOwner = normCurrentLegajo ?: store.getActiveAccountLegajo().takeIf { it.isNotBlank() }

        val allEmployees = mutableListOf<EmployeeProfile>()
        val allShifts = mutableListOf<WorkShift>()
        val allMetas = mutableListOf<DailyScheduleMeta>()
        val conflicts = mutableListOf<CloudShiftConflict>()

        var downloadedPhotos = 0
        var failedPhotos = 0
        var updatedSchedules = 0
        var maxUpdatedAtMs = store.settings.value.lastSyncEpochMs

        val totalSteps = (pending.days.size + 1).coerceAtLeast(1)

        pending.days.forEachIndexed { index, day ->
            val progressFraction = ((index + 1).toFloat() / totalSteps.toFloat()).coerceIn(0.08f, 0.92f)
            var savedPhotoPath: String? = null
            var photoFailedForDay = false

            if (day.needsPhotoDownload) {
                onProgress?.invoke(
                    progressFraction,
                    "Descargando foto ${index + 1} de ${pending.days.size}..."
                )
                when (
                    val photoResult = client.downloadPhoto(
                        storeId = pending.storeId,
                        password = pending.activePassword,
                        date = day.date
                    )
                ) {
                    is CloudApiResult.Success -> {
                        val persisted = photoPersistence.saveDownloadedPhoto(
                            date = day.date,
                            jpegBytes = photoResult.data,
                            ownerLegajo = photoOwner
                        )
                        if (persisted != null) {
                            savedPhotoPath = persisted
                            downloadedPhotos++
                            day.item.photoSha256?.takeIf { it.isNotBlank() }?.let { sha ->
                                store.savePhotoSha256(day.date, sha)
                            }
                        } else {
                            failedPhotos++
                            photoFailedForDay = true
                        }
                    }
                    is CloudApiResult.Error -> {
                        failedPhotos++
                        photoFailedForDay = true
                    }
                }
            } else {
                onProgress?.invoke(progressFraction, "Espera un momento.")
            }

            val unresolvedConflict = detectUnresolvedManualConflict(
                date = day.date,
                today = today,
                normCurrentLegajo = normCurrentLegajo,
                item = day.item
            )
            if (unresolvedConflict != null) {
                conflicts.add(unresolvedConflict)
            }

            if (day.needsScheduleUpdate) {
                val mapped = CloudSchedulePayloadMapper.toDomain(
                    date = day.date,
                    payload = day.item.payload,
                    downloadedPhotoPath = savedPhotoPath
                )

                val protectManual = normCurrentLegajo != null &&
                        !day.date.isBefore(today) &&
                        manualShiftStore.isManual(normCurrentLegajo, day.date) &&
                        localStore.getShift(normCurrentLegajo, day.date) != null

                val shiftsToSave = if (protectManual && normCurrentLegajo != null) {
                    mapped.shifts.filterNot { it.employeeLegajo == normCurrentLegajo }
                } else {
                    mapped.shifts
                }

                allEmployees.addAll(mapped.employees)
                allShifts.addAll(shiftsToSave)
                allMetas.add(mapped.dailyMeta)
                updatedSchedules++
            } else if (savedPhotoPath != null) {
                val existingMeta = localStore.getDailyMeta(day.date)
                allMetas.add(
                    DailyScheduleMeta(
                        date = day.date,
                        storeName = existingMeta?.storeName
                            ?: day.item.payload.dailyMeta?.storeName.orEmpty(),
                        scheduleVersion = existingMeta?.scheduleVersion ?: 1,
                        imageFilePath = savedPhotoPath,
                        expectedAssignments = existingMeta?.expectedAssignments
                            ?: day.item.payload.dailyMeta?.expectedAssignments,
                        expectedTotalHours = existingMeta?.expectedTotalHours
                            ?: day.item.payload.dailyMeta?.expectedTotalHours
                    )
                )
            }

            if (!photoFailedForDay) {
                store.saveDayUpdatedAtMs(day.date, day.item.updatedAtMs)
            }
            if (day.item.updatedAtMs > maxUpdatedAtMs) {
                maxUpdatedAtMs = day.item.updatedAtMs
            }
        }

        onProgress?.invoke(0.96f, "Guardando horarios...")
        if (allEmployees.isNotEmpty() || allShifts.isNotEmpty() || allMetas.isNotEmpty()) {
            localStore.saveTeamScheduleBatch(
                employees = allEmployees.distinctBy { it.legajo },
                shifts = allShifts,
                dailyMetas = allMetas
            )
        }

        val summary = buildString {
            if (updatedSchedules > 0) {
                append("$updatedSchedules ")
                append(if (updatedSchedules == 1) "planilla" else "planillas")
            }
            if (downloadedPhotos > 0) {
                if (isNotEmpty()) append(" · ")
                append("$downloadedPhotos ")
                append(if (downloadedPhotos == 1) "foto" else "fotos")
            }
            if (isEmpty()) append("Al día")
        }

        store.updateLastSync(
            epochMs = maxOf(maxUpdatedAtMs, pending.serverTimeMs),
            summary = summary
        )
        onProgress?.invoke(1f, "Listo")

        CloudSyncDownloadResult.Success(
            storeName = pending.storeName,
            updatedDays = updatedSchedules,
            downloadedPhotos = downloadedPhotos,
            failedPhotos = failedPhotos,
            conflicts = conflicts.sortedBy { it.date }
        )
    }

    suspend fun resolveShiftConflict(
        conflict: CloudShiftConflict,
        useCloudShift: Boolean
    ) = withContext(ioDispatcher) {
        if (useCloudShift) {
            localStore.saveShift(conflict.cloudShift, recordHistory = true)
            manualShiftStore.clearManual(conflict.employeeLegajo, conflict.date)
            store.clearAcknowledgedConflictStamp(conflict.employeeLegajo, conflict.date)
        } else {
            val stamp = buildConflictStamp(
                cloudUpdatedAtMs = conflict.cloudUpdatedAtMs,
                manualShift = conflict.manualShift,
                cloudShift = conflict.cloudShift
            )
            store.saveAcknowledgedConflictStamp(conflict.employeeLegajo, conflict.date, stamp)
        }
    }

    suspend fun uploadDayToCloud(date: LocalDate): CloudSyncUploadResult = withContext(ioDispatcher) {
        if (!client.isConfigured) {
            return@withContext CloudSyncUploadResult.Error("La sincronización en la nube no está configurada.")
        }

        val settings = store.settings.value
        if (!settings.hasEditorConfig) {
            return@withContext CloudSyncUploadResult.Error(
                message = "Configurá el código de tienda y la contraseña de editor en Opciones.",
                needsEditorConfig = true
            )
        }

        val entries = localStore.getTeamShiftsForDate(date)
        if (entries.isEmpty()) {
            return@withContext CloudSyncUploadResult.Error("No hay horarios cargados para el $date.")
        }

        val meta = localStore.getDailyMeta(date)
        val payload = CloudSchedulePayloadMapper.toCloudPayload(entries, meta)

        val uploadedAtMs = when (
            val uploadResult = client.uploadSchedule(
                storeId = settings.storeId,
                editorPassword = settings.editorPassword,
                date = date,
                payload = payload
            )
        ) {
            is CloudApiResult.Error -> {
                store.setConnectionStatus(CloudConnectionStatus.DISCONNECTED)
                return@withContext CloudSyncUploadResult.Error(
                    message = uploadResult.message,
                    needsEditorConfig = uploadResult.isAuthError
                )
            }
            is CloudApiResult.Success -> {
                store.setConnectionStatus(CloudConnectionStatus.CONNECTED)
                uploadResult.data
            }
        }
        store.saveDayUpdatedAtMs(date, uploadedAtMs)

        var uploadedPhoto = false
        val localPhotoPath = meta?.imageFilePath?.takeIf { it.isNotBlank() }
        if (localPhotoPath != null && photoPersistence.hasValidLocalPhoto(localPhotoPath)) {
            val compressedBytes = photoPersistence.compressPhotoForUpload(localPhotoPath)
            if (compressedBytes != null) {
                when (
                    val photoResult = client.uploadPhoto(
                        storeId = settings.storeId,
                        editorPassword = settings.editorPassword,
                        date = date,
                        jpegBytes = compressedBytes
                    )
                ) {
                    is CloudApiResult.Success -> {
                        uploadedPhoto = true
                        store.savePhotoSha256(date, photoResult.data)
                    }
                    is CloudApiResult.Error -> {
                        return@withContext CloudSyncUploadResult.Error(
                            message = "Horarios publicados, pero falló la foto: ${photoResult.message}",
                            needsEditorConfig = photoResult.isAuthError
                        )
                    }
                }
            }
        }

        CloudSyncUploadResult.Success(
            date = date,
            uploadedPhoto = uploadedPhoto
        )
    }

    suspend fun getRecentLocalDatesForUpload(
        lookbackDays: Long = SchedulePhotoStorage.EXPORT_PHOTO_MAX_AGE_DAYS
    ): List<LocalDate> = withContext(ioDispatcher) {
        val cutoff = todayProvider().minusDays(lookbackDays.coerceAtLeast(1L))
        localStore.getAllDatesWithSchedules()
            .filter { !it.isBefore(cutoff) }
            .sorted()
    }

    suspend fun uploadDaysToCloud(
        dates: List<LocalDate>,
        onProgress: ((current: Int, total: Int, date: LocalDate) -> Unit)? = null
    ): CloudSyncBatchUploadResult = withContext(ioDispatcher) {
        var uploadedDays = 0
        var uploadedPhotos = 0
        var failedDays = 0
        var firstError: String? = null

        dates.forEachIndexed { index, date ->
            onProgress?.invoke(index + 1, dates.size, date)
            when (val result = uploadDayToCloud(date)) {
                is CloudSyncUploadResult.Success -> {
                    uploadedDays++
                    if (result.uploadedPhoto) uploadedPhotos++
                }
                is CloudSyncUploadResult.Error -> {
                    failedDays++
                    if (firstError == null) firstError = result.message
                }
            }
        }

        CloudSyncBatchUploadResult(
            uploadedDays = uploadedDays,
            uploadedPhotos = uploadedPhotos,
            failedDays = failedDays,
            firstErrorMessage = firstError
        )
    }

    private suspend fun detectUnresolvedManualConflict(
        date: LocalDate,
        today: LocalDate,
        normCurrentLegajo: String?,
        item: CloudScheduleItemDto
    ): CloudShiftConflict? {
        if (normCurrentLegajo == null || date.isBefore(today)) return null
        if (!manualShiftStore.isManual(normCurrentLegajo, date)) return null

        val localShift = localStore.getShift(normCurrentLegajo, date) ?: return null
        val mapped = CloudSchedulePayloadMapper.toDomain(date = date, payload = item.payload)
        val cloudShift = mapped.shifts.firstOrNull { it.employeeLegajo == normCurrentLegajo }
            ?: return null

        if (!shiftsDiffer(localShift, cloudShift, mapped.dailyMeta.storeName)) return null

        val stamp = buildConflictStamp(item.updatedAtMs, localShift, cloudShift)
        if (store.getAcknowledgedConflictStamp(normCurrentLegajo, date) == stamp) {
            return null
        }

        return CloudShiftConflict(
            date = date,
            employeeLegajo = normCurrentLegajo,
            manualShift = localShift,
            cloudShift = cloudShift,
            cloudUpdatedAtMs = item.updatedAtMs
        )
    }

    private fun buildConflictStamp(
        cloudUpdatedAtMs: Long,
        manualShift: WorkShift,
        cloudShift: WorkShift
    ): String {
        val mSummary = "${ShiftHoursCalculator.formatShiftSummary(manualShift)}|${manualShift.storeName.orEmpty()}"
        val cSummary = "${ShiftHoursCalculator.formatShiftSummary(cloudShift)}|${cloudShift.storeName.orEmpty()}"
        return "$cloudUpdatedAtMs|$mSummary|$cSummary"
    }

    private fun evaluateQuota(
        today: LocalDate,
        nowMs: Long,
        isAuto: Boolean
    ): QuotaDecision {
        val quota = store.getQuotaState(today)

        if (!enforceQuota) {
            if (isAuto && quota.lastAutoAttemptMs > 0L && (nowMs - quota.lastAutoAttemptMs) < UNLIMITED_AUTO_DEBOUNCE_MS) {
                return QuotaDecision.SilentSkip
            }
            return QuotaDecision.Allowed
        }

        if (quota.dailyTotalCount >= MAX_DAILY_TOTAL_REQUESTS) {
            return QuotaDecision.Blocked(
                "Alcanzaste el límite de $MAX_DAILY_TOTAL_REQUESTS actualizaciones por hoy. Volvé a intentar mañana."
            )
        }

        if (isAuto) {
            val autoThreshold = MAX_DAILY_TOTAL_REQUESTS - RESERVED_MANUAL_DAILY_REQUESTS
            if (quota.dailyTotalCount >= autoThreshold || quota.dailyAutoCount >= autoThreshold) {
                return QuotaDecision.SilentSkip
            }
            if (quota.lastAutoAttemptMs > 0L && (nowMs - quota.lastAutoAttemptMs) < AUTO_COOLDOWN_MS) {
                return QuotaDecision.SilentSkip
            }
            return QuotaDecision.Allowed
        }

        val recentInWindow = quota.recentManualTimestampsMs
            .filter { (nowMs - it) in 0 until MANUAL_WINDOW_MS }
            .sorted()

        if (recentInWindow.size >= MAX_MANUAL_PER_WINDOW) {
            val remainingMs = MANUAL_WINDOW_MS - (nowMs - recentInWindow.first())
            val remainingMin = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
            return QuotaDecision.Blocked(
                "Límite manual alcanzado ($MAX_MANUAL_PER_WINDOW cada 5 min). Esperá $remainingMin min para volver a actualizar."
            )
        }

        return QuotaDecision.Allowed
    }

    private fun shiftsDiffer(
        manualShift: WorkShift,
        cloudShift: WorkShift,
        mainStoreName: String
    ): Boolean {
        if (manualShift.status != cloudShift.status) return true
        if (manualShift.status == ShiftStatus.OFF) return false
        if (manualShift.startTime != cloudShift.startTime) return true
        if (manualShift.endTime != cloudShift.endTime) return true

        val manualCover = effectiveCoverStore(manualShift.storeName, mainStoreName)
        val cloudCover = effectiveCoverStore(cloudShift.storeName, mainStoreName)
        return when {
            manualCover == null && cloudCover == null -> false
            manualCover == null || cloudCover == null -> true
            else -> BkScheduleParser.isDifferentStore(manualCover, cloudCover)
        }
    }

    private fun effectiveCoverStore(shiftStore: String?, mainStoreName: String): String? {
        val cleanShiftStore = shiftStore?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val cleanMain = mainStoreName.trim()
        if (cleanMain.isBlank()) return cleanShiftStore
        return if (BkScheduleParser.isDifferentStore(cleanShiftStore, cleanMain)) {
            cleanShiftStore
        } else {
            null
        }
    }

    companion object {
        const val MAX_DAILY_TOTAL_REQUESTS = 20
        const val RESERVED_MANUAL_DAILY_REQUESTS = 5
        const val AUTO_COOLDOWN_MS = 20 * 60 * 1000L
        const val UNLIMITED_AUTO_DEBOUNCE_MS = 5_000L
        const val MANUAL_WINDOW_MS = 5 * 60 * 1000L
        const val MAX_MANUAL_PER_WINDOW = 2
    }
}