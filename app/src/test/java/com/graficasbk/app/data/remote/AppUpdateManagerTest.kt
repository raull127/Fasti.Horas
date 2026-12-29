package com.graficasbk.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class AppUpdateManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun verifierDetectsNewerVersionAndValidatesSha256() {
        assertTrue(AppUpdateVerifier.isNewerVersion(remoteVersionCode = 19, currentVersionCode = 18))
        assertFalse(AppUpdateVerifier.isNewerVersion(remoteVersionCode = 18, currentVersionCode = 18))
        assertFalse(AppUpdateVerifier.isNewerVersion(remoteVersionCode = 17, currentVersionCode = 18))

        val payload = "PK\u0003\u0004fake-apk-binary-content".toByteArray()
        val expectedSha = AppUpdateVerifier.sha256Hex(payload)
        val apkFile = tempFolder.newFile("test.apk").apply { writeBytes(payload) }

        assertTrue(AppUpdateVerifier.verifyFileSha256(apkFile, expectedSha))
        assertFalse(AppUpdateVerifier.verifyFileSha256(apkFile, "0".repeat(64)))
    }

    @Test
    fun autoCheckShowsPromptAndRespects12HourCooldown() = runBlocking {
        var nowMs = 1_000_000_000L
        val release = sampleRelease(versionCode = 19, versionName = "3.1", bytes = "PK\u0003\u0004v31".toByteArray())
        val fakeClient = FakeAppUpdateClient(latestResult = CloudApiResult.Success(release))
        val updateStore = InMemoryAppUpdateStore()
        val updatesDir = tempFolder.newFolder("updates")

        val manager = AppUpdateManager(
            client = fakeClient,
            cloudSyncStore = FakeCloudSyncStore(storeId = "TIENDA-01", readerPassword = "clave"),
            updateStore = updateStore,
            updatesDirProvider = { updatesDir },
            isEnabled = true,
            currentVersionCode = 18,
            ioDispatcher = Dispatchers.Unconfined,
            nowMillisProvider = { nowMs }
        )

        // 1er chequeo automático: detecta v3.1 y activa popup
        manager.checkForUpdates(isAuto = true)
        assertEquals(1, fakeClient.fetchCalls)
        assertEquals(AppUpdateState.Available(release), manager.state.value)
        assertEquals(release, manager.startupPromptRelease.value)

        // 1 hora después: bloqueado por cooldown de 12 horas
        nowMs += 60L * 60L * 1000L
        manager.checkForUpdates(isAuto = true)
        assertEquals(1, fakeClient.fetchCalls)

        // 13 horas después: vuelve a consultar
        nowMs += 12L * 60L * 60L * 1000L
        manager.checkForUpdates(isAuto = true)
        assertEquals(2, fakeClient.fetchCalls)
    }

    @Test
    fun dismissStartupPromptSnoozesSameVersionFor24Hours() = runBlocking {
        var nowMs = 2_000_000_000L
        val release = sampleRelease(versionCode = 19, versionName = "3.1", bytes = "PK\u0003\u0004v31".toByteArray())
        val fakeClient = FakeAppUpdateClient(latestResult = CloudApiResult.Success(release))
        val updateStore = InMemoryAppUpdateStore()
        val updatesDir = tempFolder.newFolder("updates_snooze")

        val manager = AppUpdateManager(
            client = fakeClient,
            cloudSyncStore = FakeCloudSyncStore(storeId = "TIENDA-01", readerPassword = "clave"),
            updateStore = updateStore,
            updatesDirProvider = { updatesDir },
            isEnabled = true,
            currentVersionCode = 18,
            ioDispatcher = Dispatchers.Unconfined,
            nowMillisProvider = { nowMs }
        )

        manager.checkForUpdates(isAuto = true)
        assertNotNull(manager.startupPromptRelease.value)

        // Usuario toca "Ahora no"
        manager.dismissStartupPrompt(release.versionCode)
        assertNull(manager.startupPromptRelease.value)

        // 13 horas después (pasa cooldown de 12h, pero sigue dentro de las 24h de snooze)
        nowMs += 13L * 60L * 60L * 1000L
        manager.checkForUpdates(isAuto = true)
        assertEquals(2, fakeClient.fetchCalls)
        assertNull(manager.startupPromptRelease.value)

        // 12 horas más (25h totales desde el descarte): vuelve a aparecer el aviso
        nowMs += 12L * 60L * 60L * 1000L
        manager.checkForUpdates(isAuto = true)
        assertEquals(3, fakeClient.fetchCalls)
        assertEquals(release, manager.startupPromptRelease.value)
    }

    @Test
    fun downloadRejectsCorruptedSha256AndSucceedsWhenValid() = runBlocking {
        val validBytes = "PK\u0003\u0004valid-signed-apk-content".toByteArray()
        val corruptedBytes = "PK\u0003\u0004corrupted-content".toByteArray()
        val release = sampleRelease(versionCode = 19, versionName = "3.1", bytes = validBytes)
        val fakeClient = FakeAppUpdateClient(
            latestResult = CloudApiResult.Success(release),
            downloadBytes = corruptedBytes
        )
        val updatesDir = tempFolder.newFolder("updates_dl")

        val manager = AppUpdateManager(
            client = fakeClient,
            cloudSyncStore = FakeCloudSyncStore(storeId = "TIENDA-01", readerPassword = "clave"),
            updateStore = InMemoryAppUpdateStore(),
            updatesDirProvider = { updatesDir },
            isEnabled = true,
            currentVersionCode = 18,
            ioDispatcher = Dispatchers.Unconfined
        )

        // 1) Archivo corrupto -> error + borrado del archivo inválido
        manager.downloadUpdate(release)
        val errorState = manager.state.value as? AppUpdateState.Error
        assertNotNull(errorState)
        assertEquals(release, errorState?.retryRelease)
        assertTrue(updatesDir.listFiles().orEmpty().isEmpty())

        // 2) Archivo íntegro -> ReadyToInstall
        fakeClient.downloadBytes = validBytes
        manager.downloadUpdate(release)
        val readyState = manager.state.value as? AppUpdateState.ReadyToInstall
        assertNotNull(readyState)
        assertTrue(readyState!!.apkFile.exists())
        assertTrue(AppUpdateVerifier.verifyFileSha256(readyState.apkFile, release.apkSha256))
    }

    @Test
    fun disabledFlavorSkipsAutoCheckAndManualWithoutStoreAsksForSettings() = runBlocking {
        val fakeClient = FakeAppUpdateClient(latestResult = CloudApiResult.Success(null))
        val updatesDir = tempFolder.newFolder("updates_disabled")

        val adminManager = AppUpdateManager(
            client = fakeClient,
            cloudSyncStore = FakeCloudSyncStore(storeId = "TIENDA-01", readerPassword = "clave"),
            updateStore = InMemoryAppUpdateStore(),
            updatesDirProvider = { updatesDir },
            isEnabled = false,
            currentVersionCode = 18,
            ioDispatcher = Dispatchers.Unconfined
        )
        adminManager.checkForUpdates(isAuto = true)
        assertEquals(0, fakeClient.fetchCalls)
        assertEquals(AppUpdateState.Idle, adminManager.state.value)

        val unconfiguredUserManager = AppUpdateManager(
            client = fakeClient,
            cloudSyncStore = FakeCloudSyncStore(storeId = "", readerPassword = ""),
            updateStore = InMemoryAppUpdateStore(),
            updatesDirProvider = { updatesDir },
            isEnabled = true,
            currentVersionCode = 18,
            ioDispatcher = Dispatchers.Unconfined
        )
        unconfiguredUserManager.checkForUpdates(isAuto = false)
        val errorState = unconfiguredUserManager.state.value as? AppUpdateState.Error
        assertNotNull(errorState)
        assertTrue(errorState!!.needsStoreConfig)
    }

    private fun sampleRelease(
        versionCode: Int,
        versionName: String,
        bytes: ByteArray
    ): AppUpdateRelease {
        return AppUpdateRelease(
            channel = "user",
            versionCode = versionCode,
            versionName = versionName,
            changelog = "• Mejoras varias",
            apkSha256 = AppUpdateVerifier.sha256Hex(bytes),
            apkSizeBytes = bytes.size.toLong(),
            publishedAtMs = 1_740_000_000_000L
        )
    }
}

private class FakeAppUpdateClient(
    var latestResult: CloudApiResult<AppUpdateRelease?>,
    var downloadBytes: ByteArray = ByteArray(0)
) : AppUpdateClient {
    override val isConfigured: Boolean = true
    var fetchCalls: Int = 0

    override suspend fun fetchLatestRelease(
        storeId: String,
        password: String
    ): CloudApiResult<AppUpdateRelease?> {
        fetchCalls++
        return latestResult
    }

    override suspend fun downloadApk(
        storeId: String,
        password: String,
        destinationFile: File,
        expectedSizeBytes: Long,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): CloudApiResult<File> {
        destinationFile.parentFile?.mkdirs()
        destinationFile.writeBytes(downloadBytes)
        onProgress(downloadBytes.size.toLong(), downloadBytes.size.toLong())
        return CloudApiResult.Success(destinationFile)
    }

    override fun cancelActiveDownload() = Unit
}

private class InMemoryAppUpdateStore : AppUpdateStore {
    private var lastAutoCheckMs = 0L
    private var dismissedVersionCode = 0
    private var dismissedAtMs = 0L

    override fun getLastAutoCheckMs(): Long = lastAutoCheckMs
    override fun setLastAutoCheckMs(epochMs: Long) {
        lastAutoCheckMs = epochMs
    }

    override fun getDismissedVersionCode(): Int = dismissedVersionCode
    override fun getDismissedAtMs(): Long = dismissedAtMs
    override fun saveDismissedVersion(versionCode: Int, epochMs: Long) {
        dismissedVersionCode = versionCode
        dismissedAtMs = epochMs
    }

    override fun clearDismissedVersion() {
        dismissedVersionCode = 0
        dismissedAtMs = 0L
    }
}

private class FakeCloudSyncStore(
    storeId: String,
    readerPassword: String
) : CloudSyncStore {
    override val settings: StateFlow<CloudSyncSettings> = MutableStateFlow(
        CloudSyncSettings(
            storeId = storeId,
            readerPassword = readerPassword,
            verifiedStoreName = if (storeId.isNotBlank()) "Local Centro" else ""
        )
    )
    override val connectionStatus: StateFlow<CloudConnectionStatus> =
        MutableStateFlow(CloudConnectionStatus.CONNECTED)

    override fun getActiveAccountLegajo(): String = "B00001"
    override fun setActiveAccount(legajo: String) = Unit
    override fun setConnectionStatus(status: CloudConnectionStatus) = Unit
    override fun saveReaderCredentials(storeId: String, readerPassword: String, verifiedStoreName: String) = Unit
    override fun saveEditorCredentials(storeId: String, editorPassword: String, verifiedStoreName: String) = Unit
    override fun updateLastSync(epochMs: Long, summary: String) = Unit
    override fun getPhotoSha256(date: LocalDate): String? = null
    override fun savePhotoSha256(date: LocalDate, sha256: String) = Unit
    override fun getDayUpdatedAtMs(date: LocalDate): Long = 0L
    override fun saveDayUpdatedAtMs(date: LocalDate, updatedAtMs: Long) = Unit
    override fun getAcknowledgedConflictStamp(legajo: String, date: LocalDate): String? = null
    override fun saveAcknowledgedConflictStamp(legajo: String, date: LocalDate, stamp: String) = Unit
    override fun clearAcknowledgedConflictStamp(legajo: String, date: LocalDate) = Unit
    override fun getQuotaState(today: LocalDate): CloudSyncQuotaState = CloudSyncQuotaState()
    override fun recordSyncRequest(today: LocalDate, nowMs: Long, isAuto: Boolean) = Unit
    override fun clearCredentials() = Unit
}