package com.graficasbk.app.data.remote

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.graficasbk.app.BuildConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

interface AppUpdateClient {
    val isConfigured: Boolean

    suspend fun fetchLatestRelease(
        storeId: String,
        password: String
    ): CloudApiResult<AppUpdateRelease?>

    suspend fun downloadApk(
        storeId: String,
        password: String,
        destinationFile: File,
        expectedSizeBytes: Long,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): CloudApiResult<File>

    fun cancelActiveDownload()
}

object NoOpAppUpdateClient : AppUpdateClient {
    override val isConfigured: Boolean = false

    override suspend fun fetchLatestRelease(
        storeId: String,
        password: String
    ): CloudApiResult<AppUpdateRelease?> {
        return CloudApiResult.Error("Las actualizaciones desde la nube no están configuradas.")
    }

    override suspend fun downloadApk(
        storeId: String,
        password: String,
        destinationFile: File,
        expectedSizeBytes: Long,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): CloudApiResult<File> {
        return CloudApiResult.Error("Las actualizaciones desde la nube no están configuradas.")
    }

    override fun cancelActiveDownload() = Unit
}

class CloudflareAppUpdateClient(
    rawBaseUrl: String
) : AppUpdateClient {

    private val baseUrl: String = rawBaseUrl.trim().trimEnd('/')

    override val isConfigured: Boolean = baseUrl.startsWith("https://") && baseUrl.length > 8

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile
    private var activeDownloadCall: Call? = null

    override suspend fun fetchLatestRelease(
        storeId: String,
        password: String
    ): CloudApiResult<AppUpdateRelease?> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext CloudApiResult.Error("URL del servidor inválida o no configurada.")
        }

        val request = Request.Builder()
            .url("$baseUrl/v1/app/latest?channel=user")
            .get()
            .header("X-Store-Id", storeId)
            .header("X-Store-Password", password)
            .header("Accept", "application/json")
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext mapHttpError(response.code, rawBody)
                }

                val parsed = runCatching {
                    json.decodeFromString<AppLatestReleaseResponseDto>(rawBody)
                }.getOrNull()
                    ?: return@withContext CloudApiResult.Error("Respuesta inválida del servidor.")

                if (!parsed.ok) {
                    return@withContext CloudApiResult.Error(
                        parsed.error ?: "No se pudo consultar actualizaciones."
                    )
                }

                if (!parsed.available || parsed.release == null) {
                    return@withContext CloudApiResult.Success(null)
                }

                val domain = parsed.release.toDomainOrNull()
                    ?: return@withContext CloudApiResult.Error("Los datos de la actualización son inválidos.")

                CloudApiResult.Success(domain)
            }
        } catch (_: IOException) {
            CloudApiResult.Error("Sin conexión con el servidor. Revisá tu internet e intentá de nuevo.")
        } catch (err: Exception) {
            CloudApiResult.Error(err.localizedMessage ?: "Error al buscar actualizaciones.")
        }
    }

    override suspend fun downloadApk(
        storeId: String,
        password: String,
        destinationFile: File,
        expectedSizeBytes: Long,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): CloudApiResult<File> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext CloudApiResult.Error("URL del servidor inválida o no configurada.")
        }

        val request = Request.Builder()
            .url("$baseUrl/v1/app/download?channel=user")
            .get()
            .header("X-Store-Id", storeId)
            .header("X-Store-Password", password)
            .build()

        val parentDir = destinationFile.parentFile
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs()
        }
        val partFile = File(destinationFile.parentFile, "${destinationFile.name}.part")
        if (partFile.exists()) {
            runCatching { partFile.delete() }
        }

        val call = httpClient.newCall(request)
        activeDownloadCall = call

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string().orEmpty()
                    return@withContext mapHttpError(response.code, errorBody)
                }

                val body = response.body
                    ?: return@withContext CloudApiResult.Error("El servidor devolvió un archivo vacío.")

                val headerLen = body.contentLength()
                val totalBytes = when {
                    headerLen > 0L -> headerLen
                    expectedSizeBytes > 0L -> expectedSizeBytes
                    else -> -1L
                }

                var downloaded = 0L
                var lastEmitMs = 0L
                var firstBytesChecked = false
                val buffer = ByteArray(16 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break

                            if (!firstBytesChecked && downloaded == 0L && read >= 4) {
                                firstBytesChecked = true
                                val isZip = buffer[0] == 0x50.toByte() &&
                                        buffer[1] == 0x4B.toByte() &&
                                        buffer[2] == 0x03.toByte() &&
                                        buffer[3] == 0x04.toByte()
                                if (!isZip) {
                                    return@withContext CloudApiResult.Error(
                                        "El archivo descargado no es un paquete APK válido."
                                    )
                                }
                            }

                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                lastEmitMs = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                onProgress(downloaded, totalBytes.takeIf { it > 0L } ?: downloaded)

                if (downloaded <= 0L) {
                    runCatching { partFile.delete() }
                    return@withContext CloudApiResult.Error("La descarga quedó vacía.")
                }

                if (destinationFile.exists()) {
                    runCatching { destinationFile.delete() }
                }
                val moved = partFile.renameTo(destinationFile)
                if (!moved) {
                    partFile.copyTo(destinationFile, overwrite = true)
                    runCatching { partFile.delete() }
                }

                CloudApiResult.Success(destinationFile)
            }
        } catch (_: IOException) {
            runCatching { partFile.delete() }
            if (call.isCanceled()) {
                CloudApiResult.Error("Descarga cancelada.")
            } else {
                CloudApiResult.Error("Se interrumpió la descarga. Revisá tu conexión e intentá de nuevo.")
            }
        } catch (err: Exception) {
            runCatching { partFile.delete() }
            CloudApiResult.Error(err.localizedMessage ?: "No se pudo descargar la actualización.")
        } finally {
            if (activeDownloadCall === call) {
                activeDownloadCall = null
            }
        }
    }

    override fun cancelActiveDownload() {
        activeDownloadCall?.cancel()
    }

    private fun mapHttpError(code: Int, rawBody: String): CloudApiResult.Error {
        val serverMsg = runCatching {
            json.decodeFromString<AppLatestReleaseResponseDto>(rawBody).error
        }.getOrNull()?.takeIf { it.isNotBlank() }

        return when (code) {
            401, 403 -> CloudApiResult.Error(
                message = serverMsg ?: "Revisá el código de tienda y la contraseña en Ajustes.",
                httpCode = code,
                isAuthError = true
            )
            429 -> CloudApiResult.Error(
                message = serverMsg ?: "Demasiados intentos. Esperá unos minutos antes de reintentar.",
                httpCode = code
            )
            404 -> CloudApiResult.Error(
                message = serverMsg ?: "Todavía no hay actualizaciones publicadas en la nube.",
                httpCode = code
            )
            else -> CloudApiResult.Error(
                message = serverMsg ?: "Error del servidor (HTTP $code).",
                httpCode = code
            )
        }
    }

    companion object {
        private const val PROGRESS_EMIT_INTERVAL_MS = 120L
    }
}

interface AppUpdateStore {
    fun getLastAutoCheckMs(): Long
    fun setLastAutoCheckMs(epochMs: Long)
    fun getDismissedVersionCode(): Int
    fun getDismissedAtMs(): Long
    fun saveDismissedVersion(versionCode: Int, epochMs: Long)
    fun clearDismissedVersion()
}

class AndroidAppUpdateStore(context: Context) : AppUpdateStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    override fun getLastAutoCheckMs(): Long = prefs.getLong(KEY_LAST_AUTO_CHECK_MS, 0L)

    override fun setLastAutoCheckMs(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_AUTO_CHECK_MS, epochMs).apply()
    }

    override fun getDismissedVersionCode(): Int = prefs.getInt(KEY_DISMISSED_VERSION_CODE, 0)

    override fun getDismissedAtMs(): Long = prefs.getLong(KEY_DISMISSED_AT_MS, 0L)

    override fun saveDismissedVersion(versionCode: Int, epochMs: Long) {
        prefs.edit()
            .putInt(KEY_DISMISSED_VERSION_CODE, versionCode)
            .putLong(KEY_DISMISSED_AT_MS, epochMs)
            .apply()
    }

    override fun clearDismissedVersion() {
        prefs.edit()
            .remove(KEY_DISMISSED_VERSION_CODE)
            .remove(KEY_DISMISSED_AT_MS)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "app_update_prefs"
        private const val KEY_LAST_AUTO_CHECK_MS = "last_auto_check_ms"
        private const val KEY_DISMISSED_VERSION_CODE = "dismissed_version_code"
        private const val KEY_DISMISSED_AT_MS = "dismissed_at_ms"
    }
}

class AppUpdateManager(
    private val client: AppUpdateClient,
    private val cloudSyncStore: CloudSyncStore,
    private val updateStore: AppUpdateStore,
    private val updatesDirProvider: () -> File,
    private val isEnabled: Boolean = BuildConfig.IN_APP_UPDATE_ENABLED,
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowMillisProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private val _startupPromptRelease = MutableStateFlow<AppUpdateRelease?>(null)
    val startupPromptRelease: StateFlow<AppUpdateRelease?> = _startupPromptRelease.asStateFlow()

    @Volatile
    private var downloadCancelledByUser = false

    val isFeatureEnabled: Boolean
        get() = isEnabled && client.isConfigured

    suspend fun checkForUpdates(isAuto: Boolean) = withContext(ioDispatcher) {
        if (!isFeatureEnabled) {
            if (!isAuto) {
                _state.value = AppUpdateState.Error(
                    "Las actualizaciones desde la nube no están habilitadas en esta variante."
                )
            }
            return@withContext
        }

        val current = _state.value
        if (current is AppUpdateState.Checking || current is AppUpdateState.Downloading) {
            return@withContext
        }

        val settings = cloudSyncStore.settings.value
        val activePassword = settings.readerPassword.ifBlank { settings.editorPassword }
        if (settings.storeId.isBlank() || activePassword.isBlank()) {
            if (!isAuto) {
                _state.value = AppUpdateState.Error(
                    message = "Primero conectá tu tienda en Ajustes para buscar actualizaciones.",
                    needsStoreConfig = true
                )
            }
            return@withContext
        }

        val nowMs = nowMillisProvider()
        if (isAuto) {
            val lastCheck = updateStore.getLastAutoCheckMs()
            if (lastCheck > 0L && (nowMs - lastCheck) in 0 until AUTO_CHECK_COOLDOWN_MS) {
                return@withContext
            }
        } else {
            _state.value = AppUpdateState.Checking
        }

        when (val result = client.fetchLatestRelease(settings.storeId, activePassword)) {
            is CloudApiResult.Error -> {
                if (!isAuto) {
                    _state.value = AppUpdateState.Error(
                        message = result.message,
                        needsStoreConfig = result.isAuthError
                    )
                }
            }

            is CloudApiResult.Success -> {
                if (isAuto) {
                    updateStore.setLastAutoCheckMs(nowMs)
                }

                val release = result.data
                if (release == null || !AppUpdateVerifier.isNewerVersion(release.versionCode, currentVersionCode)) {
                    cleanupCachedApksInternal(keepFileName = null)
                    _startupPromptRelease.value = null
                    _state.value = if (isAuto) AppUpdateState.Idle else AppUpdateState.UpToDate(nowMs)
                    return@withContext
                }

                val cachedApk = apkFileForRelease(release)
                val readyAlready = cachedApk.exists() &&
                        AppUpdateVerifier.verifyFileSha256(cachedApk, release.apkSha256)

                _state.value = if (readyAlready) {
                    AppUpdateState.ReadyToInstall(release, cachedApk)
                } else {
                    AppUpdateState.Available(release)
                }

                if (isAuto) {
                    val dismissedCode = updateStore.getDismissedVersionCode()
                    val dismissedAt = updateStore.getDismissedAtMs()
                    val snoozed = dismissedCode == release.versionCode &&
                            dismissedAt > 0L &&
                            (nowMs - dismissedAt) in 0 until DISMISS_SNOOZE_MS
                    if (!snoozed) {
                        _startupPromptRelease.value = release
                    }
                }
            }
        }
    }

    fun dismissStartupPrompt(versionCode: Int) {
        _startupPromptRelease.value = null
        updateStore.saveDismissedVersion(versionCode, nowMillisProvider())
    }

    fun consumeStartupPrompt() {
        _startupPromptRelease.value = null
    }

    suspend fun downloadUpdate(release: AppUpdateRelease) = withContext(ioDispatcher) {
        if (!isFeatureEnabled) return@withContext
        if (_state.value is AppUpdateState.Downloading) return@withContext

        val settings = cloudSyncStore.settings.value
        val activePassword = settings.readerPassword.ifBlank { settings.editorPassword }
        if (settings.storeId.isBlank() || activePassword.isBlank()) {
            _state.value = AppUpdateState.Error(
                message = "Primero conectá tu tienda en Ajustes para descargar actualizaciones.",
                needsStoreConfig = true
            )
            return@withContext
        }

        val targetFile = apkFileForRelease(release)
        if (targetFile.exists() && AppUpdateVerifier.verifyFileSha256(targetFile, release.apkSha256)) {
            _state.value = AppUpdateState.ReadyToInstall(release, targetFile)
            return@withContext
        }

        cleanupCachedApksInternal(keepFileName = null)
        downloadCancelledByUser = false
        _state.value = AppUpdateState.Downloading(
            release = release,
            bytesDownloaded = 0L,
            totalBytes = release.apkSizeBytes
        )

        val result = client.downloadApk(
            storeId = settings.storeId,
            password = activePassword,
            destinationFile = targetFile,
            expectedSizeBytes = release.apkSizeBytes,
            onProgress = { downloaded, total ->
                if (!downloadCancelledByUser) {
                    _state.value = AppUpdateState.Downloading(
                        release = release,
                        bytesDownloaded = downloaded,
                        totalBytes = total
                    )
                }
            }
        )

        when (result) {
            is CloudApiResult.Error -> {
                if (downloadCancelledByUser) {
                    downloadCancelledByUser = false
                    _state.value = AppUpdateState.Available(release)
                } else {
                    _state.value = AppUpdateState.Error(
                        message = result.message,
                        needsStoreConfig = result.isAuthError,
                        retryRelease = release
                    )
                }
            }

            is CloudApiResult.Success -> {
                val downloadedFile = result.data
                if (!AppUpdateVerifier.verifyFileSha256(downloadedFile, release.apkSha256)) {
                    runCatching { downloadedFile.delete() }
                    _state.value = AppUpdateState.Error(
                        message = "El archivo descargado falló la verificación de integridad. Intentá nuevamente.",
                        retryRelease = release
                    )
                } else {
                    updateStore.clearDismissedVersion()
                    _state.value = AppUpdateState.ReadyToInstall(release, downloadedFile)
                }
            }
        }
    }

    fun cancelDownload() {
        downloadCancelledByUser = true
        client.cancelActiveDownload()
    }

    private fun apkFileForRelease(release: AppUpdateRelease): File {
        val dir = updatesDirProvider()
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "fasti-horas-v${safeVersion}-${release.versionCode}.apk")
    }

    private fun cleanupCachedApksInternal(keepFileName: String?) {
        val dir = updatesDirProvider()
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name != keepFileName) {
                runCatching { file.delete() }
            }
        }
    }

    companion object {
        const val AUTO_CHECK_COOLDOWN_MS = 12L * 60L * 60L * 1000L // 12 horas
        const val DISMISS_SNOOZE_MS = 24L * 60L * 60L * 1000L // 24 horas

        fun updatesCacheDir(context: Context): File =
            File(context.applicationContext.cacheDir, "updates")

        fun canRequestPackageInstalls(context: Context): Boolean {
            return context.packageManager.canRequestPackageInstalls()
        }

        fun buildUnknownSourcesSettingsIntent(context: Context): Intent {
            return Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri()
            )
        }

        fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}