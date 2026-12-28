package com.graficasbk.app.data.remote

import com.graficasbk.app.data.preferences.ManualShiftStore
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CloudSyncTest {

    @Test
    fun mapperRoundTripPreservesOrderCoverageAndOffShifts() {
        val date = LocalDate.of(2026, 12, 21)
        val entries = listOf(
            TeamShiftEntry(
                employee = EmployeeProfile("B00002", "GOMEZ, ANA", "19 - Local Centro"),
                shift = WorkShift(
                    date = date,
                    employeeLegajo = "B00002",
                    status = ShiftStatus.OFF,
                    displayOrder = 2
                )
            ),
            TeamShiftEntry(
                employee = EmployeeProfile("B00001", "PEREZ, JUAN", "19 - Local Centro"),
                shift = WorkShift(
                    date = date,
                    employeeLegajo = "B00001",
                    status = ShiftStatus.WORKING,
                    startTime = LocalTime.of(9, 0),
                    endTime = LocalTime.of(16, 0),
                    storeName = "35 - Local Sur",
                    displayOrder = 1
                )
            )
        )
        val meta = DailyScheduleMeta(
            date = date,
            storeName = "19 - Local Centro",
            expectedAssignments = 1,
            expectedTotalHours = 7
        )

        val dto = CloudSchedulePayloadMapper.toCloudPayload(entries, meta)
        assertEquals(2, dto.shifts.size)
        assertEquals("B00001", dto.shifts[0].legajo)
        assertEquals("35 - Local Sur", dto.shifts[0].storeName)
        assertEquals("B00002", dto.shifts[1].legajo)
        assertNull(dto.shifts[1].startTime)

        val mapped = CloudSchedulePayloadMapper.toDomain(date, dto, downloadedPhotoPath = "/tmp/p.jpg")
        assertEquals("19 - Local Centro", mapped.dailyMeta.storeName)
        assertEquals("/tmp/p.jpg", mapped.dailyMeta.imageFilePath)
        assertEquals(1, mapped.dailyMeta.expectedAssignments)
        assertEquals(7, mapped.dailyMeta.expectedTotalHours)
        assertEquals("35 - Local Sur", mapped.shifts[0].storeName)
        assertEquals(LocalTime.of(9, 0), mapped.shifts[0].startTime)
        assertEquals(ShiftStatus.OFF, mapped.shifts[1].status)
    }

    @Test
    fun checkAndApplyDownloadsOnlyMissingPhotoWhenOnePhotoWasDeleted() = runBlocking {
        val day1 = LocalDate.of(2026, 12, 20)
        val day2 = LocalDate.of(2026, 12, 21)
        val fakeClient = FakeCloudScheduleClient(
            remoteItems = listOf(
                sampleRemoteItem(day1, "sha_day1", 1_000L),
                sampleRemoteItem(day2, "sha_day2", 1_000L)
            )
        )
        val syncStore = InMemoryCloudSyncStore(
            CloudSyncSettings(
                storeId = "TIENDA-01",
                readerPassword = "pass",
                verifiedStoreName = "19 - Local Centro"
            )
        )
        val localStore = InMemoryCloudLocalStore()
        val photoPersistence = FakeCloudPhotoPersistence()
        var clockMs = 1_000_000L
        val manager = CloudSyncManager(
            client = fakeClient,
            store = syncStore,
            localStore = localStore,
            photoPersistence = photoPersistence,
            todayProvider = { LocalDate.of(2026, 12, 22) },
            nowMillisProvider = { clockMs }
        )

        val check1 = manager.checkForCloudUpdates(isAuto = false, currentUserLegajo = "B00001")
        assertTrue(check1 is CloudSyncCheckResult.UpdatesAvailable)
        val pending1 = (check1 as CloudSyncCheckResult.UpdatesAvailable).pending
        assertEquals(2, pending1.schedulesCount)
        assertEquals(2, pending1.photosToDownloadCount)
        assertEquals(CloudConnectionStatus.CONNECTED, syncStore.connectionStatus.value)

        val apply1 = manager.applyPendingCloudUpdate(pending1, currentUserLegajo = "B00001")
        assertTrue(apply1 is CloudSyncDownloadResult.Success)
        assertEquals(2, fakeClient.photoDownloadCalls)

        clockMs += 10 * 60 * 1000L
        val check2 = manager.checkForCloudUpdates(isAuto = false, currentUserLegajo = "B00001")
        assertTrue(check2 is CloudSyncCheckResult.UpToDate)
        assertEquals(2, fakeClient.photoDownloadCalls)

        val day2PhotoPath = localStore.metasByDate[day2]?.imageFilePath
        photoPersistence.validPaths.remove(day2PhotoPath)

        clockMs += 10 * 60 * 1000L
        val check3 = manager.checkForCloudUpdates(isAuto = false, currentUserLegajo = "B00001")
        assertTrue(check3 is CloudSyncCheckResult.UpdatesAvailable)
        val pending3 = (check3 as CloudSyncCheckResult.UpdatesAvailable).pending
        assertEquals(0, pending3.schedulesCount)
        assertEquals(1, pending3.photosToDownloadCount)
        assertEquals(listOf(day2), pending3.days.map { it.date })

        val apply3 = manager.applyPendingCloudUpdate(pending3, currentUserLegajo = "B00001")
        assertTrue(apply3 is CloudSyncDownloadResult.Success)
        apply3 as CloudSyncDownloadResult.Success
        assertEquals(1, apply3.downloadedPhotos)
        assertEquals(3, fakeClient.photoDownloadCalls)
    }

    @Test
    fun autoSyncRespects20MinuteCooldownAndReserves5ManualRequests() = runBlocking {
        val fakeClient = FakeCloudScheduleClient(remoteItems = emptyList())
        val syncStore = InMemoryCloudSyncStore(
            CloudSyncSettings(storeId = "TIENDA-01", readerPassword = "pass")
        )
        var clockMs = 1_000_000L
        val manager = CloudSyncManager(
            client = fakeClient,
            store = syncStore,
            localStore = InMemoryCloudLocalStore(),
            photoPersistence = FakeCloudPhotoPersistence(),
            todayProvider = { LocalDate.of(2026, 12, 22) },
            nowMillisProvider = { clockMs }
        )

        assertTrue(manager.checkForCloudUpdates(isAuto = true) is CloudSyncCheckResult.UpToDate)

        clockMs += 10 * 60 * 1000L
        assertTrue(manager.checkForCloudUpdates(isAuto = true) is CloudSyncCheckResult.SkippedSilently)

        clockMs += 10 * 60 * 1000L
        assertTrue(manager.checkForCloudUpdates(isAuto = true) is CloudSyncCheckResult.UpToDate)

        repeat(13) {
            clockMs += 20 * 60 * 1000L
            assertTrue(manager.checkForCloudUpdates(isAuto = true) is CloudSyncCheckResult.UpToDate)
        }
        assertEquals(15, fakeClient.fetchCalls)

        clockMs += 25 * 60 * 1000L
        assertTrue(manager.checkForCloudUpdates(isAuto = true) is CloudSyncCheckResult.SkippedSilently)
        assertEquals(15, fakeClient.fetchCalls)

        repeat(5) {
            clockMs += 6 * 60 * 1000L
            assertTrue(manager.checkForCloudUpdates(isAuto = false) is CloudSyncCheckResult.UpToDate)
        }
        assertEquals(20, fakeClient.fetchCalls)

        clockMs += 30 * 60 * 1000L
        val manualExhausted = manager.checkForCloudUpdates(isAuto = false)
        assertTrue(manualExhausted is CloudSyncCheckResult.Error && manualExhausted.isRateLimitError)

        val autoExhausted = manager.checkForCloudUpdates(isAuto = true)
        assertTrue(autoExhausted is CloudSyncCheckResult.Error && autoExhausted.isRateLimitError)
    }

    @Test
    fun manualSyncEnforcesTwoRequestsPerFiveMinutesWindow() = runBlocking {
        val fakeClient = FakeCloudScheduleClient(remoteItems = emptyList())
        val syncStore = InMemoryCloudSyncStore(
            CloudSyncSettings(storeId = "TIENDA-01", readerPassword = "pass")
        )
        var clockMs = 10_000_000L
        val manager = CloudSyncManager(
            client = fakeClient,
            store = syncStore,
            localStore = InMemoryCloudLocalStore(),
            photoPersistence = FakeCloudPhotoPersistence(),
            todayProvider = { LocalDate.of(2026, 12, 22) },
            nowMillisProvider = { clockMs }
        )

        assertTrue(manager.checkForCloudUpdates(isAuto = false) is CloudSyncCheckResult.UpToDate)
        clockMs += 60_000L
        assertTrue(manager.checkForCloudUpdates(isAuto = false) is CloudSyncCheckResult.UpToDate)

        clockMs += 60_000L
        val blocked = manager.checkForCloudUpdates(isAuto = false)
        assertTrue(blocked is CloudSyncCheckResult.Error && blocked.isRateLimitError)

        clockMs = 10_000_000L + (5 * 60 * 1000L) + 1_000L
        assertTrue(manager.checkForCloudUpdates(isAuto = false) is CloudSyncCheckResult.UpToDate)
    }

    @Test
    fun manualShiftPriorityRaisesConflictOnlyForCurrentUserAndTodayOrFuture() = runBlocking {
        val yesterday = LocalDate.of(2026, 12, 20)
        val today = LocalDate.of(2026, 12, 21)
        val tomorrow = LocalDate.of(2026, 12, 22)

        val fakeClient = FakeCloudScheduleClient(
            remoteItems = listOf(
                sampleTwoEmployeeItem(yesterday, 5_000L, startB1 = "14:00", endB1 = "21:00"),
                sampleTwoEmployeeItem(today, 5_000L, startB1 = "14:00", endB1 = "21:00"),
                sampleTwoEmployeeItem(tomorrow, 5_000L, startB1 = "14:00", endB1 = "21:00")
            )
        )
        val syncStore = InMemoryCloudSyncStore(
            CloudSyncSettings(storeId = "TIENDA-01", readerPassword = "pass")
        )
        val localStore = InMemoryCloudLocalStore().apply {
            saveShift(
                WorkShift(yesterday, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(16, 0)),
                recordHistory = false
            )
            saveShift(
                WorkShift(today, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(16, 0)),
                recordHistory = false
            )
            saveShift(
                WorkShift(today, "B00002", ShiftStatus.OFF),
                recordHistory = false
            )
        }
        val manualStore = InMemoryManualShiftStore().apply {
            markManual("B00001", yesterday)
            markManual("B00001", today)
            markManual("B00002", today)
        }

        val manager = CloudSyncManager(
            client = fakeClient,
            store = syncStore,
            localStore = localStore,
            photoPersistence = FakeCloudPhotoPersistence(),
            manualShiftStore = manualStore,
            todayProvider = { today }
        )

        val check = manager.checkForCloudUpdates(isAuto = false, currentUserLegajo = "B00001")
        assertTrue(check is CloudSyncCheckResult.UpdatesAvailable)
        val pending = (check as CloudSyncCheckResult.UpdatesAvailable).pending

        val applied = manager.applyPendingCloudUpdate(pending, currentUserLegajo = "B00001")
        assertTrue(applied is CloudSyncDownloadResult.Success)
        applied as CloudSyncDownloadResult.Success

        assertEquals(1, applied.conflicts.size)
        val conflict = applied.conflicts.single()
        assertEquals(today, conflict.date)
        assertEquals("B00001", conflict.employeeLegajo)

        assertEquals(LocalTime.of(9, 0), localStore.getShift("B00001", today)?.startTime)
        assertEquals(LocalTime.of(14, 0), localStore.getShift("B00001", yesterday)?.startTime)
        assertEquals(LocalTime.of(14, 0), localStore.getShift("B00001", tomorrow)?.startTime)

        manager.resolveShiftConflict(conflict, useCloudShift = true)
        assertEquals(LocalTime.of(14, 0), localStore.getShift("B00001", today)?.startTime)
        assertFalse(manualStore.isManual("B00001", today))
    }

    @Test
    fun editingFutureShiftAfterDownloadTriggersConflictAndKeepManualAcknowledgesIt() = runBlocking {
        val today = LocalDate.of(2026, 12, 21)
        val tomorrow = LocalDate.of(2026, 12, 22)
        val fakeClient = FakeCloudScheduleClient(
            remoteItems = listOf(
                sampleTwoEmployeeItem(tomorrow, 5_000L, startB1 = "14:00", endB1 = "21:00")
            )
        )
        val syncStore = InMemoryCloudSyncStore(
            CloudSyncSettings(storeId = "TIENDA-01", readerPassword = "pass")
        )
        val localStore = InMemoryCloudLocalStore()
        val manualStore = InMemoryManualShiftStore()
        var clockMs = 1_000_000L

        val manager = CloudSyncManager(
            client = fakeClient,
            store = syncStore,
            localStore = localStore,
            photoPersistence = FakeCloudPhotoPersistence(),
            manualShiftStore = manualStore,
            enforceQuota = false,
            todayProvider = { today },
            nowMillisProvider = { clockMs }
        )

        // 1. Descarga inicial desde Cloudflare (14:00 - 21:00)
        val firstCheck = manager.checkForCloudUpdates(isAuto = false, currentUserLegajo = "B00001")
        assertTrue(firstCheck is CloudSyncCheckResult.UpdatesAvailable)
        manager.applyPendingCloudUpdate(
            (firstCheck as CloudSyncCheckResult.UpdatesAvailable).pending,
            currentUserLegajo = "B00001"
        )

        // 2. El usuario edita manualmente su horario futuro a 09:00 - 16:00
        localStore.saveShift(
            WorkShift(tomorrow, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(16, 0)),
            recordHistory = true
        )
        manualStore.markManual("B00001", tomorrow)

        // 3. Vuelve a actualizar (mismo timestamp en Cloudflare): debe detectar la discrepancia
        clockMs += 10_000L
        val secondCheck = manager.checkForCloudUpdates(isAuto = false, currentUserLegajo = "B00001")
        assertTrue(secondCheck is CloudSyncCheckResult.UpdatesAvailable)
        val pendingConflict = (secondCheck as CloudSyncCheckResult.UpdatesAvailable).pending
        assertTrue(pendingConflict.hasOnlyManualConflicts)

        val secondApply = manager.applyPendingCloudUpdate(pendingConflict, currentUserLegajo = "B00001")
        assertTrue(secondApply is CloudSyncDownloadResult.Success)
        val conflict = (secondApply as CloudSyncDownloadResult.Success).conflicts.single()
        assertEquals(tomorrow, conflict.date)

        // 4. El usuario elige "Mantener Mi Horario Actual": la siguiente actualización ya no molesta
        manager.resolveShiftConflict(conflict, useCloudShift = false)
        assertEquals(LocalTime.of(9, 0), localStore.getShift("B00001", tomorrow)?.startTime)

        clockMs += 10_000L
        val thirdCheck = manager.checkForCloudUpdates(isAuto = false, currentUserLegajo = "B00001")
        assertTrue(thirdCheck is CloudSyncCheckResult.UpToDate)
    }

    @Test
    fun adminFlavorBypassesDailyAndManualWindowLimits() = runBlocking {
        val fakeClient = FakeCloudScheduleClient(remoteItems = emptyList())
        val syncStore = InMemoryCloudSyncStore(
            CloudSyncSettings(storeId = "TIENDA-01", editorPassword = "editor_pass")
        )
        var clockMs = 10_000_000L
        val manager = CloudSyncManager(
            client = fakeClient,
            store = syncStore,
            localStore = InMemoryCloudLocalStore(),
            photoPersistence = FakeCloudPhotoPersistence(),
            enforceQuota = false,
            todayProvider = { LocalDate.of(2026, 12, 22) },
            nowMillisProvider = { clockMs }
        )

        repeat(25) {
            clockMs += 1_000L
            assertTrue(manager.checkForCloudUpdates(isAuto = false) is CloudSyncCheckResult.UpToDate)
        }
        assertEquals(25, fakeClient.fetchCalls)
    }

    @Test
    fun verifyEditorRejectsReaderPassword() = runBlocking {
        val fakeClient = FakeCloudScheduleClient(verifyRole = CloudRole.READER)
        val syncStore = InMemoryCloudSyncStore()
        val manager = CloudSyncManager(
            fakeClient,
            syncStore,
            InMemoryCloudLocalStore(),
            FakeCloudPhotoPersistence()
        )

        val result = manager.verifyAndSaveEditorCredentials("TIENDA-01", "solo_lector")
        assertTrue(result is CloudApiResult.Error)
        assertTrue((result as CloudApiResult.Error).isAuthError)
        assertFalse(syncStore.settings.value.hasEditorConfig)
    }

    @Test
    fun uploadDayPublishesScheduleAndCompressedPhoto() = runBlocking {
        val date = LocalDate.of(2026, 12, 21)
        val fakeClient = FakeCloudScheduleClient()
        val syncStore = InMemoryCloudSyncStore(
            CloudSyncSettings(
                storeId = "TIENDA-01",
                editorPassword = "editor_pass",
                verifiedStoreName = "19 - Local Centro"
            )
        )
        val localStore = InMemoryCloudLocalStore().apply {
            shiftsByDate[date] = mutableListOf(
                TeamShiftEntry(
                    employee = EmployeeProfile("B00001", "PEREZ, JUAN"),
                    shift = WorkShift(
                        date = date,
                        employeeLegajo = "B00001",
                        status = ShiftStatus.WORKING,
                        startTime = LocalTime.of(8, 0),
                        endTime = LocalTime.of(14, 0)
                    )
                )
            )
            metasByDate[date] = DailyScheduleMeta(
                date = date,
                storeName = "19 - Local Centro",
                imageFilePath = "/local/photo.jpg"
            )
        }
        val photoPersistence = FakeCloudPhotoPersistence().apply {
            validPaths.add("/local/photo.jpg")
        }
        val manager = CloudSyncManager(fakeClient, syncStore, localStore, photoPersistence)

        val result = manager.uploadDayToCloud(date)
        assertTrue(result is CloudSyncUploadResult.Success)
        result as CloudSyncUploadResult.Success
        assertTrue(result.uploadedPhoto)
        assertEquals(1, fakeClient.scheduleUploadCalls)
        assertEquals(1, fakeClient.photoUploadCalls)
        assertEquals("uploaded_sha", syncStore.getPhotoSha256(date))
    }

    private fun sampleRemoteItem(
        date: LocalDate,
        photoSha: String,
        updatedAtMs: Long
    ) = CloudScheduleItemDto(
        date = date.toString(),
        payload = CloudDayPayloadDto(
            dailyMeta = CloudDailyMetaDto(storeName = "19 - Local Centro"),
            shifts = listOf(
                CloudEmployeeShiftDto(
                    legajo = "B00001",
                    fullName = "PEREZ, JUAN",
                    status = "WORKING",
                    startTime = "09:00",
                    endTime = "16:00",
                    displayOrder = 1
                )
            )
        ),
        hasPhoto = true,
        photoSha256 = photoSha,
        updatedAtMs = updatedAtMs
    )

    private fun sampleTwoEmployeeItem(
        date: LocalDate,
        updatedAtMs: Long,
        startB1: String,
        endB1: String
    ) = CloudScheduleItemDto(
        date = date.toString(),
        payload = CloudDayPayloadDto(
            dailyMeta = CloudDailyMetaDto(storeName = "19 - Local Centro"),
            shifts = listOf(
                CloudEmployeeShiftDto(
                    legajo = "B00001",
                    fullName = "PEREZ, JUAN",
                    status = "WORKING",
                    startTime = startB1,
                    endTime = endB1,
                    storeName = "19 - Local Centro",
                    displayOrder = 1
                ),
                CloudEmployeeShiftDto(
                    legajo = "B00002",
                    fullName = "GOMEZ, ANA",
                    status = "WORKING",
                    startTime = "10:00",
                    endTime = "16:00",
                    storeName = "19 - Local Centro",
                    displayOrder = 2
                )
            )
        ),
        hasPhoto = false,
        photoSha256 = null,
        updatedAtMs = updatedAtMs
    )

    private class FakeCloudScheduleClient(
        private val verifyRole: CloudRole = CloudRole.EDITOR,
        private val remoteItems: List<CloudScheduleItemDto> = emptyList()
    ) : CloudScheduleClient {
        override val isConfigured: Boolean = true
        var fetchCalls = 0
        var photoDownloadCalls = 0
        var scheduleUploadCalls = 0
        var photoUploadCalls = 0

        override suspend fun verifyCredentials(
            storeId: String,
            password: String
        ): CloudApiResult<CloudVerifiedStore> {
            return CloudApiResult.Success(CloudVerifiedStore(storeId, "19 - Local Centro", verifyRole))
        }

        override suspend fun fetchSchedules(
            storeId: String,
            password: String,
            fromDate: LocalDate,
            sinceEpochMs: Long
        ): CloudApiResult<CloudSchedulesBundle> {
            fetchCalls++
            return CloudApiResult.Success(
                CloudSchedulesBundle(
                    storeId = storeId,
                    storeName = "19 - Local Centro",
                    serverTimeMs = 10_000L,
                    schedules = remoteItems.filter { it.updatedAtMs > sinceEpochMs }
                )
            )
        }

        override suspend fun downloadPhoto(
            storeId: String,
            password: String,
            date: LocalDate
        ): CloudApiResult<ByteArray> {
            photoDownloadCalls++
            return CloudApiResult.Success(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
        }

        override suspend fun uploadSchedule(
            storeId: String,
            editorPassword: String,
            date: LocalDate,
            payload: CloudDayPayloadDto
        ): CloudApiResult<Long> {
            scheduleUploadCalls++
            return CloudApiResult.Success(3_000L)
        }

        override suspend fun uploadPhoto(
            storeId: String,
            editorPassword: String,
            date: LocalDate,
            jpegBytes: ByteArray
        ): CloudApiResult<String> {
            photoUploadCalls++
            return CloudApiResult.Success("uploaded_sha")
        }

        override suspend fun deleteSchedule(
            storeId: String,
            editorPassword: String,
            date: LocalDate
        ): CloudApiResult<Unit> = CloudApiResult.Success(Unit)
    }

    private class InMemoryCloudSyncStore(
        initial: CloudSyncSettings = CloudSyncSettings()
    ) : CloudSyncStore {
        private var activeAccount = "B00001"
        private val _settings = MutableStateFlow(initial)
        override val settings: StateFlow<CloudSyncSettings> = _settings
        private val _connectionStatus = MutableStateFlow(CloudConnectionStatus.UNKNOWN)
        override val connectionStatus: StateFlow<CloudConnectionStatus> = _connectionStatus
        private val photoHashes = mutableMapOf<LocalDate, String>()
        private val dayUpdated = mutableMapOf<LocalDate, Long>()
        private val conflictAcks = mutableMapOf<String, String>()
        private var quotaState = CloudSyncQuotaState()

        override fun getActiveAccountLegajo(): String = activeAccount

        override fun setActiveAccount(legajo: String) {
            activeAccount = legajo.trim().uppercase()
        }

        override fun setConnectionStatus(status: CloudConnectionStatus) {
            _connectionStatus.value = status
        }

        override fun saveReaderCredentials(
            storeId: String,
            readerPassword: String,
            verifiedStoreName: String
        ) {
            _settings.value = _settings.value.copy(
                storeId = storeId,
                readerPassword = readerPassword,
                verifiedStoreName = verifiedStoreName
            )
            _connectionStatus.value = CloudConnectionStatus.CONNECTED
        }

        override fun saveEditorCredentials(
            storeId: String,
            editorPassword: String,
            verifiedStoreName: String
        ) {
            _settings.value = _settings.value.copy(
                storeId = storeId,
                editorPassword = editorPassword,
                verifiedStoreName = verifiedStoreName
            )
            _connectionStatus.value = CloudConnectionStatus.CONNECTED
        }

        override fun updateLastSync(epochMs: Long, summary: String) {
            _settings.value = _settings.value.copy(
                lastSyncEpochMs = epochMs,
                lastSyncSummary = summary
            )
        }

        override fun getPhotoSha256(date: LocalDate): String? = photoHashes[date]

        override fun savePhotoSha256(date: LocalDate, sha256: String) {
            photoHashes[date] = sha256
        }

        override fun getDayUpdatedAtMs(date: LocalDate): Long = dayUpdated[date] ?: 0L

        override fun saveDayUpdatedAtMs(date: LocalDate, updatedAtMs: Long) {
            dayUpdated[date] = updatedAtMs
        }

        override fun getAcknowledgedConflictStamp(legajo: String, date: LocalDate): String? =
            conflictAcks["${legajo.trim().uppercase()}|$date"]

        override fun saveAcknowledgedConflictStamp(legajo: String, date: LocalDate, stamp: String) {
            conflictAcks["${legajo.trim().uppercase()}|$date"] = stamp
        }

        override fun clearAcknowledgedConflictStamp(legajo: String, date: LocalDate) {
            conflictAcks.remove("${legajo.trim().uppercase()}|$date")
        }

        override fun getQuotaState(today: LocalDate): CloudSyncQuotaState {
            val todayIso = today.toString()
            return if (quotaState.dateIso == todayIso) {
                quotaState
            } else {
                quotaState.copy(
                    dateIso = todayIso,
                    dailyTotalCount = 0,
                    dailyAutoCount = 0
                )
            }
        }

        override fun recordSyncRequest(today: LocalDate, nowMs: Long, isAuto: Boolean) {
            val cur = getQuotaState(today)
            val cutoff = nowMs - CloudSyncManager.MANUAL_WINDOW_MS
            val nextManual = if (isAuto) {
                cur.recentManualTimestampsMs.filter { it >= cutoff }
            } else {
                (cur.recentManualTimestampsMs.filter { it >= cutoff } + nowMs).sorted()
            }
            quotaState = CloudSyncQuotaState(
                dateIso = today.toString(),
                dailyTotalCount = cur.dailyTotalCount + 1,
                dailyAutoCount = if (isAuto) cur.dailyAutoCount + 1 else cur.dailyAutoCount,
                lastAutoAttemptMs = if (isAuto) nowMs else cur.lastAutoAttemptMs,
                recentManualTimestampsMs = nextManual
            )
        }

        override fun clearCredentials() {
            photoHashes.clear()
            dayUpdated.clear()
            conflictAcks.clear()
            _settings.value = CloudSyncSettings()
            _connectionStatus.value = CloudConnectionStatus.UNKNOWN
        }
    }

    private class InMemoryCloudLocalStore : CloudLocalScheduleStore {
        val shiftsByDate = mutableMapOf<LocalDate, MutableList<TeamShiftEntry>>()
        val metasByDate = mutableMapOf<LocalDate, DailyScheduleMeta>()

        override suspend fun getShift(legajo: String, date: LocalDate): WorkShift? {
            return shiftsByDate[date]?.firstOrNull { it.employee.legajo == legajo }?.shift
        }

        override suspend fun saveShift(shift: WorkShift, recordHistory: Boolean) {
            val list = shiftsByDate.getOrPut(shift.date) { mutableListOf() }
            list.removeAll { it.employee.legajo == shift.employeeLegajo }
            list.add(
                TeamShiftEntry(
                    EmployeeProfile(shift.employeeLegajo, shift.employeeLegajo),
                    shift
                )
            )
        }

        override suspend fun getTeamShiftsForDate(date: LocalDate): List<TeamShiftEntry> {
            return shiftsByDate[date].orEmpty()
        }

        override suspend fun getDailyMeta(date: LocalDate): DailyScheduleMeta? = metasByDate[date]

        override suspend fun getAllDatesWithSchedules(): List<LocalDate> {
            return (shiftsByDate.keys + metasByDate.keys).distinct().sorted()
        }

        override suspend fun saveTeamScheduleBatch(
            employees: List<EmployeeProfile>,
            shifts: List<WorkShift>,
            dailyMetas: List<DailyScheduleMeta>
        ) {
            val empByLegajo = employees.associateBy { it.legajo }
            shifts.groupBy { it.date }.forEach { (date, dayShifts) ->
                val list = shiftsByDate.getOrPut(date) { mutableListOf() }
                dayShifts.forEach { s ->
                    list.removeAll { it.employee.legajo == s.employeeLegajo }
                    list.add(
                        TeamShiftEntry(
                            empByLegajo[s.employeeLegajo] ?: EmployeeProfile(s.employeeLegajo, s.employeeLegajo),
                            s
                        )
                    )
                }
            }
            dailyMetas.forEach { meta ->
                val prev = metasByDate[meta.date]
                metasByDate[meta.date] = meta.copy(
                    imageFilePath = meta.imageFilePath ?: prev?.imageFilePath
                )
            }
        }
    }

    private class InMemoryManualShiftStore : ManualShiftStore {
        private val keys = mutableSetOf<String>()
        override fun isManual(legajo: String, date: LocalDate): Boolean = "$legajo|$date" in keys
        override fun markManual(legajo: String, date: LocalDate) {
            keys.add("$legajo|$date")
        }

        override fun clearManual(legajo: String, date: LocalDate) {
            keys.remove("$legajo|$date")
        }
    }

    private class FakeCloudPhotoPersistence : CloudPhotoPersistence {
        val validPaths = mutableSetOf<String>()

        override fun hasValidLocalPhoto(path: String?): Boolean = path != null && path in validPaths

        override suspend fun saveDownloadedPhoto(
            date: LocalDate,
            jpegBytes: ByteArray,
            ownerLegajo: String?
        ): String {
            val path = "/saved/grafica_${ownerLegajo.orEmpty()}_$date.jpg"
            validPaths.add(path)
            return path
        }

        override suspend fun compressPhotoForUpload(sourcePath: String): ByteArray {
            return byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        }
    }
}