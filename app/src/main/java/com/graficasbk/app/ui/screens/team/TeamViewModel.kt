package com.graficasbk.app.ui.screens.team

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.remote.CloudSyncManager
import com.graficasbk.app.data.remote.CloudSyncUploadResult
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.calculator.RestPeriodChecker
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.domain.model.WorkShift
import com.graficasbk.app.domain.ocr.BkScheduleParser
import com.graficasbk.app.domain.ocr.ParsedScheduleResult
import com.graficasbk.app.domain.ocr.ParsedScheduleRow
import com.graficasbk.app.domain.ocr.ScheduleImageRecognizer
import com.graficasbk.app.notifications.ShiftNotificationHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class TeamUiState(
    val isLoading: Boolean = true,
    val selectedDate: LocalDate = LocalDate.now(),
    val entries: List<TeamShiftEntry> = emptyList(),
    val dailyMeta: DailyScheduleMeta? = null,
    val recentEmployees: List<EmployeeProfile> = emptyList(),
    val searchQuery: String = "",
    val currentUserShift: WorkShift? = null,
    val scanProgressText: String? = null,
    val reviewSession: ScanReviewSession? = null,
    val feedbackMessage: String? = null,
    val cloudUploadProgressText: String? = null,
    val cloudUploadNeedsEditorConfig: Boolean = false,
    val recentUploadDatesCount: Int? = null
) {
    val isProcessingPhoto: Boolean
        get() = scanProgressText != null

    val isUploadingToCloud: Boolean
        get() = cloudUploadProgressText != null

    fun isCoverOtherStore(shift: WorkShift): Boolean {
        if (shift.status != ShiftStatus.WORKING) return false
        val shiftStore = shift.storeName?.takeIf { it.isNotBlank() } ?: return false
        val mainStore = dailyMeta?.storeName?.takeIf { it.isNotBlank() }
        return if (mainStore != null) {
            BkScheduleParser.isDifferentStore(shiftStore, mainStore)
        } else {
            true
        }
    }

    private val filteredEntries: List<TeamShiftEntry>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return entries
            return entries.filter {
                it.employee.fullName.contains(q, ignoreCase = true) ||
                        it.employee.legajo.contains(q, ignoreCase = true) ||
                        (it.shift.storeName?.contains(q, ignoreCase = true) == true)
            }
        }

    val workingEntries: List<TeamShiftEntry>
        get() = filteredEntries
            .filter { it.shift.status == ShiftStatus.WORKING && !isCoverOtherStore(it.shift) }
            .sortedWith(
                compareBy<TeamShiftEntry>(
                    { businessDayStartMinutes(it.shift.startTime) },
                    { it.shift.displayOrder ?: Int.MAX_VALUE },
                    { it.employee.fullName }
                )
            )

    val coverStoreEntries: List<TeamShiftEntry>
        get() = filteredEntries
            .filter { isCoverOtherStore(it.shift) }
            .sortedWith(
                compareBy<TeamShiftEntry>(
                    { businessDayStartMinutes(it.shift.startTime) },
                    { it.shift.displayOrder ?: Int.MAX_VALUE },
                    { it.employee.fullName }
                )
            )

    private fun businessDayStartMinutes(startTime: LocalTime?): Int {
        if (startTime == null) return Int.MAX_VALUE
        val rawMinutes = startTime.hour * 60 + startTime.minute
        val businessDayStart = 5 * 60 + 30 // 05:30 AM
        return if (rawMinutes < businessDayStart) {
            rawMinutes + (24 * 60) // 00:00..05:29 van al final (cierre)
        } else {
            rawMinutes
        }
    }

    val offEntries: List<TeamShiftEntry>
        get() = filteredEntries
            .filter { it.shift.status == ShiftStatus.OFF }
            .sortedWith(
                compareBy<TeamShiftEntry>(
                    { it.shift.displayOrder ?: Int.MAX_VALUE },
                    { it.employee.fullName }
                )
            )

    val totalWorkingCount: Int
        get() = entries.count { it.shift.status == ShiftStatus.WORKING && !isCoverOtherStore(it.shift) }

    val totalCoverStoreCount: Int
        get() = entries.count { isCoverOtherStore(it.shift) }

    val totalOffCount: Int
        get() = entries.count { it.shift.status == ShiftStatus.OFF }

    val totalTeamMinutes: Long
        get() = entries
            .filterNot { isCoverOtherStore(it.shift) }
            .sumOf { ShiftHoursCalculator.calculateShiftMinutes(it.shift) }

    val availableImageFile: File?
        get() = dailyMeta?.imageFilePath
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }

    fun overlapsWithCurrentUser(otherShift: WorkShift): Boolean {
        val myShift = currentUserShift ?: return false
        if (myShift.status != ShiftStatus.WORKING || otherShift.status != ShiftStatus.WORKING) return false
        if (myShift.employeeLegajo == otherShift.employeeLegajo) return false
        if (isCoverOtherStore(myShift) != isCoverOtherStore(otherShift)) return false
        if (isCoverOtherStore(myShift) &&
            BkScheduleParser.isDifferentStore(myShift.storeName, otherShift.storeName)
        ) {
            return false
        }
        val myStart = RestPeriodChecker.shiftStartDateTime(myShift) ?: return false
        val myEnd = RestPeriodChecker.shiftEndDateTime(myShift) ?: return false
        val otherStart = RestPeriodChecker.shiftStartDateTime(otherShift) ?: return false
        val otherEnd = RestPeriodChecker.shiftEndDateTime(otherShift) ?: return false
        return otherStart.isBefore(myEnd) && myStart.isBefore(otherEnd)
    }
}

private data class TeamRepoData(
    val entries: List<TeamShiftEntry>,
    val meta: DailyScheduleMeta?,
    val currentUser: EmployeeProfile?,
    val recentEmployees: List<EmployeeProfile>
)

private data class TeamUiOverlays(
    val searchQuery: String,
    val scanProgressText: String?,
    val reviewSession: ScanReviewSession?,
    val feedbackMessage: String?
)

private data class CloudUploadUiOverlay(
    val progressText: String?,
    val needsEditorConfig: Boolean,
    val recentDatesCount: Int?
)

class TeamViewModel(
    private val repository: ScheduleRepository,
    private val recognizer: ScheduleImageRecognizer,
    private val cloudSyncManager: CloudSyncManager? = null
) : ViewModel() {

    private val spanishLocale = Locale.forLanguageTag("es-AR")
    private val shortDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val searchQuery = MutableStateFlow("")
    private val scanProgressText = MutableStateFlow<String?>(null)
    private val reviewSession = MutableStateFlow<ScanReviewSession?>(null)
    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val cloudUploadProgressText = MutableStateFlow<String?>(null)
    private val cloudUploadNeedsEditorConfig = MutableStateFlow(false)
    private val recentUploadDatesCount = MutableStateFlow<Int?>(null)

    private val recentEmployeesFlow: StateFlow<List<EmployeeProfile>> =
        repository.observeRecentEmployees(daysBack = 30L)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList()
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TeamUiState> = selectedDate
        .flatMapLatest { date ->
            val repoDataFlow = combine(
                repository.observeTeamShiftsForDate(date),
                repository.observeDailyMeta(date),
                repository.observeCurrentUser(),
                recentEmployeesFlow
            ) { entries, meta, currentUser, recentEmployees ->
                TeamRepoData(entries, meta, currentUser, recentEmployees)
            }

            val overlaysFlow = combine(
                searchQuery,
                scanProgressText,
                reviewSession,
                feedbackMessage
            ) { query, progress, session, message ->
                TeamUiOverlays(query, progress, session, message)
            }

            val cloudOverlayFlow = combine(
                cloudUploadProgressText,
                cloudUploadNeedsEditorConfig,
                recentUploadDatesCount
            ) { uploadProgress, needsConfig, recentCount ->
                CloudUploadUiOverlay(uploadProgress, needsConfig, recentCount)
            }

            combine(repoDataFlow, overlaysFlow, cloudOverlayFlow) { repoData, overlays, cloud ->
                val myShift = repoData.currentUser?.let { user ->
                    repoData.entries.firstOrNull { it.employee.legajo == user.legajo }?.shift
                }
                TeamUiState(
                    isLoading = false,
                    selectedDate = date,
                    entries = repoData.entries,
                    dailyMeta = repoData.meta,
                    recentEmployees = repoData.recentEmployees,
                    searchQuery = overlays.searchQuery,
                    currentUserShift = myShift,
                    scanProgressText = overlays.scanProgressText,
                    reviewSession = overlays.reviewSession,
                    feedbackMessage = overlays.feedbackMessage,
                    cloudUploadProgressText = cloud.progressText,
                    cloudUploadNeedsEditorConfig = cloud.needsEditorConfig,
                    recentUploadDatesCount = cloud.recentDatesCount
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TeamUiState(isLoading = true)
        )

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }

    fun previousDay() {
        selectedDate.value = selectedDate.value.minusDays(1)
    }

    fun nextDay() {
        selectedDate.value = selectedDate.value.plusDays(1)
    }

    fun goToToday() {
        selectedDate.value = LocalDate.now()
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun notifyFeedback(message: String) {
        feedbackMessage.value = message
    }

    fun consumeFeedbackMessage() {
        feedbackMessage.value = null
    }

    fun consumeCloudUploadNeedsEditorConfig() {
        cloudUploadNeedsEditorConfig.value = false
    }

    fun refreshRecentUploadCount() {
        val manager = cloudSyncManager ?: return
        viewModelScope.launch {
            recentUploadDatesCount.value = runCatching {
                manager.getRecentLocalDatesForUpload().size
            }.getOrNull()
        }
    }

    fun uploadSelectedDayToCloud() {
        if (cloudUploadProgressText.value != null || scanProgressText.value != null) return
        val manager = cloudSyncManager ?: run {
            feedbackMessage.value = "Sincronización en la nube no disponible."
            return
        }
        val date = selectedDate.value
        val formattedDate = date.format(shortDateFormatter)

        viewModelScope.launch {
            cloudUploadProgressText.value = "Publicando planilla del $formattedDate..."
            try {
                when (val result = manager.uploadDayToCloud(date)) {
                    is CloudSyncUploadResult.Success -> {
                        val photoLabel = if (result.uploadedPhoto) "horarios y foto" else "solo horarios"
                        feedbackMessage.value = "Planilla del $formattedDate publicada ($photoLabel)."
                    }
                    is CloudSyncUploadResult.Error -> {
                        if (result.needsEditorConfig) {
                            cloudUploadNeedsEditorConfig.value = true
                        } else {
                            feedbackMessage.value = result.message
                        }
                    }
                }
            } finally {
                cloudUploadProgressText.value = null
            }
        }
    }

    fun uploadRecentDaysToCloud() {
        if (cloudUploadProgressText.value != null || scanProgressText.value != null) return
        val manager = cloudSyncManager ?: run {
            feedbackMessage.value = "Sincronización en la nube no disponible."
            return
        }

        viewModelScope.launch {
            cloudUploadProgressText.value = "Buscando planillas recientes..."
            try {
                val dates = manager.getRecentLocalDatesForUpload()
                if (dates.isEmpty()) {
                    feedbackMessage.value = "No hay planillas recientes para subir."
                    return@launch
                }

                val batch = manager.uploadDaysToCloud(dates) { current, total, date ->
                    val label = date.format(shortDateFormatter)
                    cloudUploadProgressText.value = "Publicando $current de $total ($label)..."
                }

                feedbackMessage.value = when {
                    batch.failedDays == 0 -> {
                        val daysLabel = if (batch.uploadedDays == 1) "planilla" else "planillas"
                        val photosLabel = if (batch.uploadedPhotos == 1) "foto" else "fotos"
                        "Publicadas ${batch.uploadedDays} $daysLabel y ${batch.uploadedPhotos} $photosLabel."
                    }
                    batch.uploadedDays == 0 -> {
                        val err = batch.firstErrorMessage ?: "No se pudieron publicar las planillas."
                        if (err.contains("editor", ignoreCase = true) ||
                            err.contains("Ajustes", ignoreCase = true) ||
                            err.contains("Opciones", ignoreCase = true)
                        ) {
                            cloudUploadNeedsEditorConfig.value = true
                            null
                        } else {
                            err
                        }
                    }
                    else -> {
                        "Publicadas ${batch.uploadedDays} planillas (${batch.uploadedPhotos} fotos). Fallaron ${batch.failedDays}."
                    }
                }
            } finally {
                cloudUploadProgressText.value = null
            }
        }
    }

    fun openManualEditForSelectedDate() {
        if (scanProgressText.value != null) return
        val current = uiState.value
        val date = current.selectedDate
        val meta = current.dailyMeta

        val orderedEntries = current.workingEntries + current.offEntries + current.coverStoreEntries
        val rows = orderedEntries.map { entry ->
            val coverStore = if (current.isCoverOtherStore(entry.shift)) {
                entry.shift.storeName
            } else {
                null
            }
            ParsedScheduleRow(
                id = UUID.randomUUID().toString(),
                legajo = entry.employee.legajo,
                fullName = entry.employee.fullName,
                status = entry.shift.status,
                startTime = if (entry.shift.status == ShiftStatus.WORKING) entry.shift.startTime else null,
                endTime = if (entry.shift.status == ShiftStatus.WORKING) entry.shift.endTime else null,
                coverStore = coverStore,
                needsAttention = false,
                note = null
            )
        }

        val parsed = ParsedScheduleResult(
            detectedDate = date,
            storeName = meta?.storeName.orEmpty(),
            scheduleVersion = meta?.scheduleVersion ?: 1,
            expectedAssignments = meta?.expectedAssignments,
            expectedTotalHours = meta?.expectedTotalHours?.toDouble(),
            rows = rows,
            rawLineCount = rows.size
        )

        reviewSession.value = ScanReviewSession(
            pages = listOf(
                PendingScannedPage(
                    stagedImageFile = current.availableImageFile,
                    selectedDate = date,
                    dateDetectedByOcr = false,
                    parsedResult = parsed,
                    isStagedTempFile = false,
                    replaceExistingDateShifts = true
                )
            ),
            activePageIndex = 0,
            originTeamDate = date
        )
    }

    fun rescanSavedPhotoForSelectedDate() {
        if (scanProgressText.value != null) return
        val current = uiState.value
        val photoFile = current.availableImageFile ?: run {
            feedbackMessage.value = "Foto de planilla no disponible."
            return
        }
        val originDate = current.selectedDate

        viewModelScope.launch {
            scanProgressText.value = "Re-escaneando planilla..."
            try {
                val parsed = runCatching {
                    val lines = recognizer.recognizeLines(photoFile)
                    BkScheduleParser.parse(lines)
                }.getOrElse {
                    ParsedScheduleResult(
                        detectedDate = originDate,
                        storeName = current.dailyMeta?.storeName.orEmpty(),
                        scheduleVersion = 1,
                        expectedAssignments = null,
                        expectedTotalHours = null,
                        rows = emptyList(),
                        rawLineCount = 0,
                        warnings = listOf("No se pudo ejecutar el OCR sobre esta foto.")
                    )
                }

                reviewSession.value = ScanReviewSession(
                    pages = listOf(
                        PendingScannedPage(
                            stagedImageFile = photoFile,
                            selectedDate = parsed.detectedDate ?: originDate,
                            dateDetectedByOcr = parsed.detectedDate != null,
                            parsedResult = parsed,
                            isStagedTempFile = false,
                            replaceExistingDateShifts = true
                        )
                    ),
                    activePageIndex = 0,
                    originTeamDate = originDate
                )
            } finally {
                scanProgressText.value = null
            }
        }
    }

    fun analyzeScheduleImages(context: Context, uris: List<Uri>) {
        if (uris.isEmpty() || scanProgressText.value != null) return

        val appContext = context.applicationContext
        val originDate = selectedDate.value

        viewModelScope.launch {
            val scannedPages = mutableListOf<PendingScannedPage>()
            var failedCount = 0

            try {
                uris.forEachIndexed { index, uri ->
                    scanProgressText.value = if (uris.size == 1) {
                        "Analizando planilla..."
                    } else {
                        "Analizando planilla ${index + 1} de ${uris.size}..."
                    }

                    val stagedFile = runCatching {
                        SchedulePhotoStorage.saveStagedScanPhoto(appContext, uri)
                    }.getOrNull()

                    if (stagedFile == null) {
                        failedCount++
                        return@forEachIndexed
                    }

                    val parsed = runCatching {
                        val lines = recognizer.recognizeLines(stagedFile)
                        BkScheduleParser.parse(lines)
                    }.getOrElse {
                        ParsedScheduleResult(
                            detectedDate = null,
                            storeName = "",
                            scheduleVersion = 1,
                            expectedAssignments = null,
                            expectedTotalHours = null,
                            rows = emptyList(),
                            rawLineCount = 0,
                            warnings = listOf("No se pudo ejecutar el OCR sobre esta foto.")
                        )
                    }

                    scannedPages.add(
                        PendingScannedPage(
                            stagedImageFile = stagedFile,
                            selectedDate = parsed.detectedDate,
                            dateDetectedByOcr = parsed.detectedDate != null,
                            parsedResult = parsed,
                            isStagedTempFile = true,
                            replaceExistingDateShifts = false
                        )
                    )
                }

                if (scannedPages.isEmpty()) {
                    feedbackMessage.value = "No se pudo abrir ninguna de las imágenes seleccionadas."
                } else {
                    val ordered = scannedPages.sortedWith(compareBy(nullsLast()) { it.selectedDate })
                    reviewSession.value = ScanReviewSession(
                        pages = ordered,
                        activePageIndex = 0,
                        originTeamDate = originDate
                    )
                    if (failedCount > 0) {
                        feedbackMessage.value = "Se omitieron $failedCount imagen(es) que no se pudieron abrir."
                    }
                }
            } finally {
                scanProgressText.value = null
            }
        }
    }

    fun selectReviewPage(index: Int) {
        val session = reviewSession.value ?: return
        if (index in session.pages.indices) {
            reviewSession.value = session.copy(activePageIndex = index)
        }
    }

    fun removeReviewPage(index: Int) {
        val session = reviewSession.value ?: return
        val removed = session.pages.getOrNull(index) ?: return
        if (removed.isStagedTempFile) {
            SchedulePhotoStorage.deleteFileSafely(removed.stagedImageFile)
        }

        val remaining = session.pages.filterIndexed { i, _ -> i != index }
        if (remaining.isEmpty()) {
            reviewSession.value = null
        } else {
            val nextIndex = index.coerceAtMost(remaining.lastIndex)
            reviewSession.value = session.copy(pages = remaining, activePageIndex = nextIndex)
        }
    }

    fun updateReviewPageDate(pageIndex: Int, newDate: LocalDate) {
        updatePage(pageIndex) { page ->
            page.copy(
                selectedDate = newDate,
                dateDetectedByOcr = false,
                parsedResult = page.parsedResult.copy(detectedDate = newDate)
            )
        }
    }

    fun updateReviewPageVersion(pageIndex: Int, newVersion: Int) {
        updatePage(pageIndex) { page ->
            page.copy(
                parsedResult = page.parsedResult.copy(scheduleVersion = newVersion.coerceAtLeast(1))
            )
        }
    }

    fun upsertReviewRow(pageIndex: Int, row: ParsedScheduleRow) {
        updatePage(pageIndex) { page ->
            val existingRows = page.parsedResult.rows
            val index = existingRows.indexOfFirst { it.id == row.id }
            val updatedRows = if (index >= 0) {
                existingRows.toMutableList().apply { this[index] = row }
            } else {
                existingRows + row
            }
            page.copy(parsedResult = page.parsedResult.copy(rows = updatedRows))
        }
    }

    fun deleteReviewRow(pageIndex: Int, rowId: String) {
        updatePage(pageIndex) { page ->
            val updatedRows = page.parsedResult.rows.filterNot { it.id == rowId }
            page.copy(parsedResult = page.parsedResult.copy(rows = updatedRows))
        }
    }

    fun cancelReviewSession() {
        val session = reviewSession.value ?: return
        session.pages.forEach { page ->
            if (page.isStagedTempFile) {
                SchedulePhotoStorage.deleteFileSafely(page.stagedImageFile)
            }
        }
        reviewSession.value = null
    }

    fun confirmSaveReviewSession(context: Context) {
        val session = reviewSession.value ?: return
        if (!session.allPagesHaveDate || session.isSaving) return

        val hadScannedPhotos = session.pages.any { it.isStagedTempFile && it.stagedImageFile != null }
        val appContext = context.applicationContext
        val currentEntriesSnapshot = uiState.value.entries
        reviewSession.value = session.copy(isSaving = true)

        viewModelScope.launch {
            try {
                val currentUser = repository.getCurrentUser()
                val defaultStore = currentUser?.storeName.orEmpty()
                val savedDates = mutableListOf<LocalDate>()
                var totalSavedShifts = 0

                for (page in session.pages) {
                    val targetDate = page.selectedDate ?: continue

                    val finalImagePath = when {
                        page.stagedImageFile != null && page.isStagedTempFile -> {
                            SchedulePhotoStorage.promoteStagedPhotoToDate(
                                context = appContext,
                                stagedFile = page.stagedImageFile,
                                date = targetDate
                            ).absolutePath
                        }
                        else -> page.stagedImageFile?.absolutePath
                    }

                    val storeName = page.parsedResult.storeName.ifBlank { defaultStore }
                    val version = page.parsedResult.scheduleVersion.coerceAtLeast(1)

                    val validRows = page.parsedResult.rows.filter { row ->
                        row.legajo.isNotBlank() && (
                                row.status == ShiftStatus.OFF ||
                                        (row.startTime != null && row.endTime != null && row.startTime != row.endTime)
                                )
                    }

                    val employees = validRows.map { row ->
                        EmployeeProfile(
                            legajo = row.legajo.trim().uppercase(spanishLocale),
                            fullName = row.fullName.trim().uppercase(spanishLocale),
                            storeName = storeName,
                            isCurrentUser = false
                        )
                    }

                    val shifts = validRows.mapIndexed { index, row ->
                        val rowStoreName = if (row.isCoveringOtherStore) {
                            row.coverStore?.trim()
                        } else {
                            storeName.ifBlank { null }
                        }
                        WorkShift(
                            date = targetDate,
                            employeeLegajo = row.legajo.trim().uppercase(spanishLocale),
                            status = row.status,
                            startTime = if (row.status == ShiftStatus.WORKING) row.startTime else null,
                            endTime = if (row.status == ShiftStatus.WORKING) row.endTime else null,
                            storeName = rowStoreName,
                            scheduleVersion = version,
                            displayOrder = index
                        )
                    }

                    if (page.replaceExistingDateShifts) {
                        val keptLegajos = shifts.map { it.employeeLegajo }.toSet()
                        val removedLegajos = currentEntriesSnapshot
                            .filter { it.shift.date == targetDate }
                            .map { it.employee.legajo }
                            .filter { it !in keptLegajos }

                        for (removedLegajo in removedLegajos) {
                            repository.deleteShift(
                                legajo = removedLegajo,
                                date = targetDate,
                                recordHistory = (removedLegajo == currentUser?.legajo)
                            )
                        }
                    }

                    val meta = DailyScheduleMeta(
                        date = targetDate,
                        storeName = storeName,
                        scheduleVersion = version,
                        imageFilePath = finalImagePath,
                        expectedAssignments = page.parsedResult.expectedAssignments,
                        expectedTotalHours = page.parsedResult.expectedTotalHours?.toInt()
                    )

                    repository.saveTeamSchedule(
                        employees = employees,
                        shifts = shifts,
                        meta = meta,
                        recordHistoryForCurrentUser = true
                    )

                    savedDates.add(targetDate)
                    totalSavedShifts += shifts.size
                }

                // Limpiar fotos locales de planillas con más de 60 días (solo al escanear nuevas fotos)
                if (hadScannedPhotos) {
                    repository.purgeExpiredSchedulePhotos(appContext = appContext)
                }

                // Verificar regla legal de descanso (< 12h) y duración de jornada (> 12h o < 4h)
                if (currentUser != null) {
                    val myShifts = repository.getAllShiftsForEmployee(currentUser.legajo)
                    val today = LocalDate.now()
                    val upcomingViolations = RestPeriodChecker.findViolations(myShifts)
                        .filter { !it.nextShift.date.isBefore(today) }
                    if (upcomingViolations.isNotEmpty()) {
                        ShiftNotificationHelper.showRestWarningNotification(appContext, upcomingViolations)
                    }
                    val upcomingDurationAlerts = RestPeriodChecker.findUpcomingDurationAlerts(myShifts, today)
                    if (upcomingDurationAlerts.isNotEmpty()) {
                        ShiftNotificationHelper.showDurationWarningNotification(appContext, upcomingDurationAlerts)
                    }
                }

                reviewSession.value = null

                if (savedDates.isNotEmpty()) {
                    val destinationDate = savedDates.first()
                    selectedDate.value = destinationDate
                    feedbackMessage.value = if (savedDates.size == 1) {
                        "Planilla guardada en ${destinationDate.format(shortDateFormatter)} ($totalSavedShifts horarios)."
                    } else {
                        "Se guardaron ${savedDates.size} planillas ($totalSavedShifts horarios) en sus fechas correspondientes."
                    }
                }
            } catch (error: Exception) {
                reviewSession.value = reviewSession.value?.copy(isSaving = false)
                feedbackMessage.value = "Error al guardar la planilla: ${error.localizedMessage ?: "error desconocido"}"
            }
        }
    }

    fun deleteOriginalImageForSelectedDate() {
        val current = uiState.value
        val file = current.availableImageFile
        viewModelScope.launch {
            SchedulePhotoStorage.deleteFileSafely(file)
            repository.clearDailyMetaImage(current.selectedDate)
            feedbackMessage.value = "Foto eliminada."
        }
    }

    fun deleteTeamScheduleForSelectedDate() {
        val current = uiState.value
        val file = current.availableImageFile
        viewModelScope.launch {
            SchedulePhotoStorage.deleteFileSafely(file)
            repository.deleteTeamScheduleForDate(current.selectedDate)
            feedbackMessage.value = "Planilla del día eliminada."
        }
    }

    private fun updatePage(
        pageIndex: Int,
        transform: (PendingScannedPage) -> PendingScannedPage
    ) {
        val session = reviewSession.value ?: return
        if (pageIndex !in session.pages.indices) return
        val updatedPages = session.pages.toMutableList()
        updatedPages[pageIndex] = transform(updatedPages[pageIndex])
        reviewSession.value = session.copy(pages = updatedPages)
    }

    override fun onCleared() {
        reviewSession.value?.pages?.forEach { page ->
            if (page.isStagedTempFile) {
                SchedulePhotoStorage.deleteFileSafely(page.stagedImageFile)
            }
        }
        super.onCleared()
    }

    companion object {
        fun factory(
            repository: ScheduleRepository,
            recognizer: ScheduleImageRecognizer,
            cloudSyncManager: CloudSyncManager? = null
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TeamViewModel(repository, recognizer, cloudSyncManager) as T
                }
            }
    }
}