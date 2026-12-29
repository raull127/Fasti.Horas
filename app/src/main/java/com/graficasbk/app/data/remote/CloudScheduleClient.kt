package com.graficasbk.app.data.remote

import java.time.LocalDate

enum class CloudRole {
    READER,
    EDITOR
}

data class CloudVerifiedStore(
    val storeId: String,
    val storeName: String,
    val role: CloudRole
)

data class CloudSchedulesBundle(
    val storeId: String,
    val storeName: String,
    val serverTimeMs: Long,
    val schedules: List<CloudScheduleItemDto>
)

sealed class CloudApiResult<out T> {
    data class Success<T>(val data: T) : CloudApiResult<T>()
    data class Error(
        val message: String,
        val httpCode: Int? = null,
        val isAuthError: Boolean = false,
        val isNetworkError: Boolean = false
    ) : CloudApiResult<Nothing>()
}

interface CloudScheduleClient {
    val isConfigured: Boolean

    suspend fun verifyCredentials(
        storeId: String,
        password: String
    ): CloudApiResult<CloudVerifiedStore>

    suspend fun fetchSchedules(
        storeId: String,
        password: String,
        fromDate: LocalDate,
        sinceEpochMs: Long
    ): CloudApiResult<CloudSchedulesBundle>

    suspend fun downloadPhoto(
        storeId: String,
        password: String,
        date: LocalDate
    ): CloudApiResult<ByteArray>

    suspend fun uploadSchedule(
        storeId: String,
        editorPassword: String,
        date: LocalDate,
        payload: CloudDayPayloadDto
    ): CloudApiResult<Long>

    suspend fun uploadPhoto(
        storeId: String,
        editorPassword: String,
        date: LocalDate,
        jpegBytes: ByteArray
    ): CloudApiResult<String>

    suspend fun deleteSchedule(
        storeId: String,
        editorPassword: String,
        date: LocalDate
    ): CloudApiResult<Unit>
}

object NoOpCloudScheduleClient : CloudScheduleClient {
    override val isConfigured: Boolean = false

    private fun notConfigured() = CloudApiResult.Error(
        message = "La sincronización en la nube no está configurada en esta compilación."
    )

    override suspend fun verifyCredentials(storeId: String, password: String) = notConfigured()
    override suspend fun fetchSchedules(
        storeId: String,
        password: String,
        fromDate: LocalDate,
        sinceEpochMs: Long
    ) = notConfigured()

    override suspend fun downloadPhoto(
        storeId: String,
        password: String,
        date: LocalDate
    ) = notConfigured()

    override suspend fun uploadSchedule(
        storeId: String,
        editorPassword: String,
        date: LocalDate,
        payload: CloudDayPayloadDto
    ) = notConfigured()

    override suspend fun uploadPhoto(
        storeId: String,
        editorPassword: String,
        date: LocalDate,
        jpegBytes: ByteArray
    ) = notConfigured()

    override suspend fun deleteSchedule(
        storeId: String,
        editorPassword: String,
        date: LocalDate
    ) = notConfigured()
}