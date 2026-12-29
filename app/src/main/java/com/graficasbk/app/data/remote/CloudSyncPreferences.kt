package com.graficasbk.app.data.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

enum class CloudConnectionStatus {
    UNKNOWN,
    CONNECTED,
    DISCONNECTED
}

data class CloudSyncSettings(
    val storeId: String = "",
    val readerPassword: String = "",
    val editorPassword: String = "",
    val verifiedStoreName: String = "",
    val lastSyncEpochMs: Long = 0L,
    val lastSyncSummary: String = ""
) {
    val hasReaderConfig: Boolean
        get() = storeId.isNotBlank() && (readerPassword.isNotBlank() || editorPassword.isNotBlank())

    val hasEditorConfig: Boolean
        get() = storeId.isNotBlank() && editorPassword.isNotBlank()
}

data class CloudSyncQuotaState(
    val dateIso: String = "",
    val dailyTotalCount: Int = 0,
    val dailyAutoCount: Int = 0,
    val lastAutoAttemptMs: Long = 0L,
    val recentManualTimestampsMs: List<Long> = emptyList()
)

interface CloudSyncStore {
    val settings: StateFlow<CloudSyncSettings>
    val connectionStatus: StateFlow<CloudConnectionStatus>
    fun getActiveAccountLegajo(): String
    fun setActiveAccount(legajo: String)
    fun setConnectionStatus(status: CloudConnectionStatus)
    fun saveReaderCredentials(storeId: String, readerPassword: String, verifiedStoreName: String)
    fun saveEditorCredentials(storeId: String, editorPassword: String, verifiedStoreName: String)
    fun updateLastSync(epochMs: Long, summary: String)
    fun getPhotoSha256(date: LocalDate): String?
    fun savePhotoSha256(date: LocalDate, sha256: String)
    fun getDayUpdatedAtMs(date: LocalDate): Long
    fun saveDayUpdatedAtMs(date: LocalDate, updatedAtMs: Long)
    fun getAcknowledgedConflictStamp(legajo: String, date: LocalDate): String?
    fun saveAcknowledgedConflictStamp(legajo: String, date: LocalDate, stamp: String)
    fun clearAcknowledgedConflictStamp(legajo: String, date: LocalDate)
    fun getQuotaState(today: LocalDate): CloudSyncQuotaState
    fun recordSyncRequest(today: LocalDate, nowMs: Long, isAuto: Boolean)
    fun clearCredentials()
}

class CloudSyncPreferences(context: Context) : CloudSyncStore {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Volatile
    private var activeAccountLegajo: String = ""

    private val _settings = MutableStateFlow(CloudSyncSettings())
    override val settings: StateFlow<CloudSyncSettings> = _settings.asStateFlow()

    private val _connectionStatus = MutableStateFlow(CloudConnectionStatus.UNKNOWN)
    override val connectionStatus: StateFlow<CloudConnectionStatus> = _connectionStatus.asStateFlow()

    override fun getActiveAccountLegajo(): String = activeAccountLegajo

    override fun setActiveAccount(legajo: String) {
        val norm = normalizeAccount(legajo)
        if (norm == activeAccountLegajo && _settings.value == readSettings(norm)) {
            return
        }
        activeAccountLegajo = norm
        _settings.value = readSettings(norm)
        _connectionStatus.value = CloudConnectionStatus.UNKNOWN
    }

    override fun setConnectionStatus(status: CloudConnectionStatus) {
        _connectionStatus.value = status
    }

    override fun saveReaderCredentials(
        storeId: String,
        readerPassword: String,
        verifiedStoreName: String
    ) {
        val owner = activeAccountLegajo
        val normStore = normalizeStoreId(storeId)
        val previousStore = prefs.getString(scopedKey(owner, KEY_STORE_ID), "").orEmpty()
        val storeChanged = previousStore.isNotBlank() && previousStore != normStore

        val editor = prefs.edit()
            .putString(scopedKey(owner, KEY_STORE_ID), normStore)
            .putString(scopedKey(owner, KEY_READER_PASSWORD), readerPassword.trim())
            .putString(scopedKey(owner, KEY_VERIFIED_STORE_NAME), verifiedStoreName.trim())

        if (storeChanged) {
            editor
                .putLong(scopedKey(owner, KEY_LAST_SYNC_MS), 0L)
                .putString(scopedKey(owner, KEY_LAST_SYNC_SUMMARY), "")
                .putString(scopedKey(owner, KEY_EDITOR_PASSWORD), "")
            clearSyncCaches(editor, owner)
        }

        editor.apply()
        _settings.value = readSettings(owner)
        _connectionStatus.value = CloudConnectionStatus.CONNECTED
    }

    override fun saveEditorCredentials(
        storeId: String,
        editorPassword: String,
        verifiedStoreName: String
    ) {
        val owner = activeAccountLegajo
        val normStore = normalizeStoreId(storeId)
        val previousStore = prefs.getString(scopedKey(owner, KEY_STORE_ID), "").orEmpty()
        val storeChanged = previousStore.isNotBlank() && previousStore != normStore

        val editor = prefs.edit()
            .putString(scopedKey(owner, KEY_STORE_ID), normStore)
            .putString(scopedKey(owner, KEY_EDITOR_PASSWORD), editorPassword.trim())
            .putString(scopedKey(owner, KEY_VERIFIED_STORE_NAME), verifiedStoreName.trim())

        if (storeChanged) {
            editor
                .putLong(scopedKey(owner, KEY_LAST_SYNC_MS), 0L)
                .putString(scopedKey(owner, KEY_LAST_SYNC_SUMMARY), "")
                .putString(scopedKey(owner, KEY_READER_PASSWORD), "")
            clearSyncCaches(editor, owner)
        }

        editor.apply()
        _settings.value = readSettings(owner)
        _connectionStatus.value = CloudConnectionStatus.CONNECTED
    }

    override fun updateLastSync(epochMs: Long, summary: String) {
        val owner = activeAccountLegajo
        prefs.edit()
            .putLong(scopedKey(owner, KEY_LAST_SYNC_MS), epochMs.coerceAtLeast(0L))
            .putString(scopedKey(owner, KEY_LAST_SYNC_SUMMARY), summary.trim())
            .apply()
        _settings.value = readSettings(owner)
    }

    override fun getPhotoSha256(date: LocalDate): String? {
        val owner = activeAccountLegajo
        return prefs.getString(scopedKey(owner, "$KEY_PHOTO_SHA_PREFIX$date"), null)
            ?.takeIf { it.isNotBlank() }
    }

    override fun savePhotoSha256(date: LocalDate, sha256: String) {
        val owner = activeAccountLegajo
        prefs.edit()
            .putString(scopedKey(owner, "$KEY_PHOTO_SHA_PREFIX$date"), sha256.trim())
            .apply()
    }

    override fun getDayUpdatedAtMs(date: LocalDate): Long {
        val owner = activeAccountLegajo
        return prefs.getLong(scopedKey(owner, "$KEY_DAY_UPDATED_PREFIX$date"), 0L)
    }

    override fun saveDayUpdatedAtMs(date: LocalDate, updatedAtMs: Long) {
        val owner = activeAccountLegajo
        prefs.edit()
            .putLong(scopedKey(owner, "$KEY_DAY_UPDATED_PREFIX$date"), updatedAtMs.coerceAtLeast(0L))
            .apply()
    }

    override fun getAcknowledgedConflictStamp(legajo: String, date: LocalDate): String? {
        val owner = activeAccountLegajo
        val norm = normalizeAccount(legajo)
        if (norm.isBlank()) return null
        return prefs.getString(scopedKey(owner, "$KEY_CONFLICT_ACK_PREFIX$norm|$date"), null)
            ?.takeIf { it.isNotBlank() }
    }

    override fun saveAcknowledgedConflictStamp(legajo: String, date: LocalDate, stamp: String) {
        val owner = activeAccountLegajo
        val norm = normalizeAccount(legajo)
        if (norm.isBlank()) return
        prefs.edit()
            .putString(scopedKey(owner, "$KEY_CONFLICT_ACK_PREFIX$norm|$date"), stamp)
            .apply()
    }

    override fun clearAcknowledgedConflictStamp(legajo: String, date: LocalDate) {
        val owner = activeAccountLegajo
        val norm = normalizeAccount(legajo)
        if (norm.isBlank()) return
        prefs.edit()
            .remove(scopedKey(owner, "$KEY_CONFLICT_ACK_PREFIX$norm|$date"))
            .apply()
    }

    override fun getQuotaState(today: LocalDate): CloudSyncQuotaState {
        val todayIso = today.toString()
        val storedDate = prefs.getString(KEY_QUOTA_DATE, "").orEmpty()
        val sameDay = storedDate == todayIso

        val rawManual = prefs.getString(KEY_QUOTA_MANUAL_TS, "").orEmpty()
        val manualTimestamps = rawManual
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .sorted()

        return CloudSyncQuotaState(
            dateIso = todayIso,
            dailyTotalCount = if (sameDay) prefs.getInt(KEY_QUOTA_DAILY_TOTAL, 0) else 0,
            dailyAutoCount = if (sameDay) prefs.getInt(KEY_QUOTA_DAILY_AUTO, 0) else 0,
            lastAutoAttemptMs = prefs.getLong(KEY_QUOTA_LAST_AUTO_MS, 0L),
            recentManualTimestampsMs = manualTimestamps
        )
    }

    override fun recordSyncRequest(today: LocalDate, nowMs: Long, isAuto: Boolean) {
        val current = getQuotaState(today)
        val nextTotal = current.dailyTotalCount + 1
        val nextAuto = if (isAuto) current.dailyAutoCount + 1 else current.dailyAutoCount
        val nextLastAuto = if (isAuto) nowMs else current.lastAutoAttemptMs

        val windowCutoff = nowMs - MANUAL_WINDOW_RETENTION_MS
        val nextManualTs = if (isAuto) {
            current.recentManualTimestampsMs.filter { it >= windowCutoff }
        } else {
            (current.recentManualTimestampsMs.filter { it >= windowCutoff } + nowMs).sorted()
        }

        prefs.edit()
            .putString(KEY_QUOTA_DATE, today.toString())
            .putInt(KEY_QUOTA_DAILY_TOTAL, nextTotal)
            .putInt(KEY_QUOTA_DAILY_AUTO, nextAuto)
            .putLong(KEY_QUOTA_LAST_AUTO_MS, nextLastAuto)
            .putString(KEY_QUOTA_MANUAL_TS, nextManualTs.joinToString(","))
            .apply()
    }

    override fun clearCredentials() {
        val owner = activeAccountLegajo
        val editor = prefs.edit()
            .remove(scopedKey(owner, KEY_STORE_ID))
            .remove(scopedKey(owner, KEY_READER_PASSWORD))
            .remove(scopedKey(owner, KEY_EDITOR_PASSWORD))
            .remove(scopedKey(owner, KEY_VERIFIED_STORE_NAME))
            .remove(scopedKey(owner, KEY_LAST_SYNC_MS))
            .remove(scopedKey(owner, KEY_LAST_SYNC_SUMMARY))
        clearSyncCaches(editor, owner)
        editor.apply()
        _settings.value = readSettings(owner)
        _connectionStatus.value = CloudConnectionStatus.UNKNOWN
    }

    private fun clearSyncCaches(
        editor: android.content.SharedPreferences.Editor,
        owner: String
    ) {
        val photoPrefix = scopedKey(owner, KEY_PHOTO_SHA_PREFIX)
        val dayPrefix = scopedKey(owner, KEY_DAY_UPDATED_PREFIX)
        val ackPrefix = scopedKey(owner, KEY_CONFLICT_ACK_PREFIX)
        prefs.all.keys
            .filter {
                it.startsWith(photoPrefix) ||
                        it.startsWith(dayPrefix) ||
                        it.startsWith(ackPrefix)
            }
            .forEach { editor.remove(it) }
    }

    private fun scopedKey(owner: String, key: String): String {
        return if (owner.isBlank()) {
            "acc_default_$key"
        } else {
            "acc_${owner}_$key"
        }
    }

    private fun readSettings(owner: String): CloudSyncSettings {
        return CloudSyncSettings(
            storeId = prefs.getString(scopedKey(owner, KEY_STORE_ID), "").orEmpty(),
            readerPassword = prefs.getString(scopedKey(owner, KEY_READER_PASSWORD), "").orEmpty(),
            editorPassword = prefs.getString(scopedKey(owner, KEY_EDITOR_PASSWORD), "").orEmpty(),
            verifiedStoreName = prefs.getString(scopedKey(owner, KEY_VERIFIED_STORE_NAME), "").orEmpty(),
            lastSyncEpochMs = prefs.getLong(scopedKey(owner, KEY_LAST_SYNC_MS), 0L),
            lastSyncSummary = prefs.getString(scopedKey(owner, KEY_LAST_SYNC_SUMMARY), "").orEmpty()
        )
    }

    private fun normalizeAccount(raw: String): String = raw.trim().uppercase()

    companion object {
        private const val PREFS_NAME = "cloud_sync_prefs"
        private const val KEY_STORE_ID = "store_id"
        private const val KEY_READER_PASSWORD = "reader_password"
        private const val KEY_EDITOR_PASSWORD = "editor_password"
        private const val KEY_VERIFIED_STORE_NAME = "verified_store_name"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_LAST_SYNC_SUMMARY = "last_sync_summary"
        private const val KEY_PHOTO_SHA_PREFIX = "photo_sha_"
        private const val KEY_DAY_UPDATED_PREFIX = "day_updated_"
        private const val KEY_CONFLICT_ACK_PREFIX = "conflict_ack_"

        private const val KEY_QUOTA_DATE = "quota_date"
        private const val KEY_QUOTA_DAILY_TOTAL = "quota_daily_total"
        private const val KEY_QUOTA_DAILY_AUTO = "quota_daily_auto"
        private const val KEY_QUOTA_LAST_AUTO_MS = "quota_last_auto_ms"
        private const val KEY_QUOTA_MANUAL_TS = "quota_manual_ts"

        private const val MANUAL_WINDOW_RETENTION_MS = 5 * 60 * 1000L

        fun normalizeStoreId(raw: String): String = raw.trim().uppercase()
    }
}