package com.graficasbk.app

import android.app.Application
import com.graficasbk.app.data.local.AppDatabase
import com.graficasbk.app.data.ocr.MlKitScheduleRecognizer
import com.graficasbk.app.data.preferences.DayNotesPreferences
import com.graficasbk.app.data.preferences.ManualShiftPreferences
import com.graficasbk.app.data.preferences.NotificationPreferences
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.SalaryPreferences
import com.graficasbk.app.data.preferences.ThemePreferences
import com.graficasbk.app.data.remote.AndroidAppUpdateStore
import com.graficasbk.app.data.remote.AndroidCloudPhotoPersistence
import com.graficasbk.app.data.remote.AppUpdateClient
import com.graficasbk.app.data.remote.AppUpdateManager
import com.graficasbk.app.data.remote.CloudScheduleClient
import com.graficasbk.app.data.remote.CloudSyncManager
import com.graficasbk.app.data.remote.CloudSyncPreferences
import com.graficasbk.app.data.remote.CloudflareAppUpdateClient
import com.graficasbk.app.data.remote.CloudflareScheduleClient
import com.graficasbk.app.data.remote.NoOpAppUpdateClient
import com.graficasbk.app.data.remote.NoOpCloudScheduleClient
import com.graficasbk.app.data.remote.RepositoryCloudLocalStore
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.data.storage.ProfilePhotoStorage
import com.graficasbk.app.domain.ocr.ScheduleImageRecognizer
import com.graficasbk.app.notifications.ShiftNotificationHelper

class GraficasBKApp : Application() {

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }

    val repository: ScheduleRepository by lazy {
        ScheduleRepository(database)
    }

    val notificationPreferences: NotificationPreferences by lazy {
        NotificationPreferences(this)
    }

    val themePreferences: ThemePreferences by lazy {
        ThemePreferences(this)
    }

    val onboardingPreferences: OnboardingPreferences by lazy {
        OnboardingPreferences(this)
    }

    val salaryPreferences: SalaryPreferences by lazy {
        SalaryPreferences(this)
    }

    val dayNotesPreferences: DayNotesPreferences by lazy {
        DayNotesPreferences(this)
    }

    val manualShiftPreferences: ManualShiftPreferences by lazy {
        ManualShiftPreferences(this)
    }

    val profilePhotoStorage: ProfilePhotoStorage by lazy {
        ProfilePhotoStorage(this)
    }

    val scheduleRecognizer: ScheduleImageRecognizer by lazy {
        MlKitScheduleRecognizer()
    }

    val cloudSyncPreferences: CloudSyncPreferences by lazy {
        CloudSyncPreferences(this)
    }

    val cloudScheduleClient: CloudScheduleClient by lazy {
        if (BuildConfig.CLOUD_SYNC_ENABLED && BuildConfig.CLOUD_API_BASE_URL.isNotBlank()) {
            CloudflareScheduleClient(BuildConfig.CLOUD_API_BASE_URL)
        } else {
            NoOpCloudScheduleClient
        }
    }

    val cloudSyncManager: CloudSyncManager by lazy {
        CloudSyncManager(
            client = cloudScheduleClient,
            store = cloudSyncPreferences,
            localStore = RepositoryCloudLocalStore(repository),
            photoPersistence = AndroidCloudPhotoPersistence(this),
            manualShiftStore = manualShiftPreferences,
            enforceQuota = !BuildConfig.CLOUD_UPLOAD_ENABLED && !BuildConfig.DEBUG
        )
    }

    val appUpdateClient: AppUpdateClient by lazy {
        if (BuildConfig.IN_APP_UPDATE_ENABLED && BuildConfig.CLOUD_API_BASE_URL.isNotBlank()) {
            CloudflareAppUpdateClient(BuildConfig.CLOUD_API_BASE_URL)
        } else {
            NoOpAppUpdateClient
        }
    }

    val appUpdateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            client = appUpdateClient,
            cloudSyncStore = cloudSyncPreferences,
            updateStore = AndroidAppUpdateStore(this),
            updatesDirProvider = { AppUpdateManager.updatesCacheDir(this) },
            isEnabled = BuildConfig.IN_APP_UPDATE_ENABLED,
            currentVersionCode = BuildConfig.VERSION_CODE
        )
    }

    override fun onCreate() {
        super.onCreate()
        ShiftNotificationHelper.createChannels(this)
    }
}