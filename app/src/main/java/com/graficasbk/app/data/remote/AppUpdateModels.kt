package com.graficasbk.app.data.remote

import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

@Serializable
data class AppLatestReleaseResponseDto(
    val ok: Boolean = false,
    val available: Boolean = false,
    val release: AppReleaseInfoDto? = null,
    val error: String? = null
)

@Serializable
data class AppReleaseInfoDto(
    val channel: String = "user",
    val versionCode: Int = 0,
    val versionName: String = "",
    val changelog: String = "",
    val apkSha256: String = "",
    val apkSizeBytes: Long = 0L,
    val publishedAtMs: Long = 0L
) {
    fun toDomainOrNull(): AppUpdateRelease? {
        val cleanName = versionName.trim()
        val cleanSha = apkSha256.trim().lowercase(Locale.US)
        if (versionCode <= 0 || cleanName.isBlank() || apkSizeBytes <= 0L) return null
        if (!SHA256_REGEX.matches(cleanSha)) return null
        return AppUpdateRelease(
            channel = channel.trim().ifBlank { "user" },
            versionCode = versionCode,
            versionName = cleanName,
            changelog = changelog.trim(),
            apkSha256 = cleanSha,
            apkSizeBytes = apkSizeBytes,
            publishedAtMs = publishedAtMs.coerceAtLeast(0L)
        )
    }

    companion object {
        private val SHA256_REGEX = Regex("^[a-f0-9]{64}$")
    }
}

data class AppUpdateRelease(
    val channel: String,
    val versionCode: Int,
    val versionName: String,
    val changelog: String,
    val apkSha256: String,
    val apkSizeBytes: Long,
    val publishedAtMs: Long
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val checkedAtMs: Long) : AppUpdateState
    data class Available(val release: AppUpdateRelease) : AppUpdateState
    data class Downloading(
        val release: AppUpdateRelease,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : AppUpdateState {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class ReadyToInstall(
        val release: AppUpdateRelease,
        val apkFile: File
    ) : AppUpdateState

    data class Error(
        val message: String,
        val needsStoreConfig: Boolean = false,
        val retryRelease: AppUpdateRelease? = null
    ) : AppUpdateState
}

object AppUpdateVerifier {

    fun isNewerVersion(remoteVersionCode: Int, currentVersionCode: Int): Boolean {
        return remoteVersionCode > currentVersionCode
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.toHexString()
    }

    fun sha256Hex(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().toHexString()
        }.getOrNull()
    }

    fun verifyFileSha256(file: File, expectedSha256Hex: String): Boolean {
        val expected = expectedSha256Hex.trim().lowercase(Locale.US)
        if (expected.length != 64) return false
        val actual = sha256Hex(file) ?: return false
        return actual == expected
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        val locale = Locale.forLanguageTag("es-AR")
        return if (mb >= 1.0) {
            String.format(locale, "%.1f MB", mb)
        } else {
            val kb = (bytes / 1024L).coerceAtLeast(1L)
            "$kb KB"
        }
    }

    private fun ByteArray.toHexString(): String {
        val out = StringBuilder(size * 2)
        for (byte in this) {
            val v = byte.toInt() and 0xFF
            out.append(HEX_CHARS[v ushr 4])
            out.append(HEX_CHARS[v and 0x0F])
        }
        return out.toString()
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}