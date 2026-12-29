package com.graficasbk.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class CloudflareScheduleClient(
    baseUrl: String,
    private val httpClient: OkHttpClient = defaultHttpClient()
) : CloudScheduleClient {

    private val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/')

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val isConfigured: Boolean
        get() = normalizedBaseUrl.startsWith("https://") &&
                normalizedBaseUrl.toHttpUrlOrNull() != null

    override suspend fun verifyCredentials(
        storeId: String,
        password: String
    ): CloudApiResult<CloudVerifiedStore> = executeSafe {
        val url = buildUrl("v1", "auth", "verify")
            ?: return@executeSafe CloudApiResult.Error("URL de API inválida.")

        val request = Request.Builder()
            .url(url)
            .addAuthHeaders(storeId, password)
            .post("".toRequestBody(null))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return@executeSafe parseError(response.code, bodyText)
            }
            val parsed = json.decodeFromString(CloudVerifyResponse.serializer(), bodyText)
            val role = when (parsed.role.lowercase()) {
                "editor" -> CloudRole.EDITOR
                else -> CloudRole.READER
            }
            CloudApiResult.Success(
                CloudVerifiedStore(
                    storeId = parsed.storeId,
                    storeName = parsed.storeName,
                    role = role
                )
            )
        }
    }

    override suspend fun fetchSchedules(
        storeId: String,
        password: String,
        fromDate: LocalDate,
        sinceEpochMs: Long
    ): CloudApiResult<CloudSchedulesBundle> = executeSafe {
        val base = buildUrl("v1", "schedules")
            ?: return@executeSafe CloudApiResult.Error("URL de API inválida.")

        val url = base.newBuilder()
            .addQueryParameter("from", fromDate.toString())
            .addQueryParameter("since", sinceEpochMs.coerceAtLeast(0L).toString())
            .build()

        val request = Request.Builder()
            .url(url)
            .addAuthHeaders(storeId, password)
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return@executeSafe parseError(response.code, bodyText)
            }
            val parsed = json.decodeFromString(CloudSchedulesResponse.serializer(), bodyText)
            CloudApiResult.Success(
                CloudSchedulesBundle(
                    storeId = parsed.storeId,
                    storeName = parsed.storeName,
                    serverTimeMs = parsed.serverTimeMs,
                    schedules = parsed.schedules
                )
            )
        }
    }

    override suspend fun downloadPhoto(
        storeId: String,
        password: String,
        date: LocalDate
    ): CloudApiResult<ByteArray> = executeSafe {
        val url = buildUrl("v1", "schedules", date.toString(), "photo")
            ?: return@executeSafe CloudApiResult.Error("URL de API inválida.")

        val request = Request.Builder()
            .url(url)
            .addAuthHeaders(storeId, password)
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                return@executeSafe parseError(response.code, errBody)
            }
            val bytes = response.body?.bytes()
            if (bytes == null || bytes.isEmpty()) {
                return@executeSafe CloudApiResult.Error("La foto descargada está vacía.")
            }
            CloudApiResult.Success(bytes)
        }
    }

    override suspend fun uploadSchedule(
        storeId: String,
        editorPassword: String,
        date: LocalDate,
        payload: CloudDayPayloadDto
    ): CloudApiResult<Long> = executeSafe {
        val url = buildUrl("v1", "schedules", date.toString())
            ?: return@executeSafe CloudApiResult.Error("URL de API inválida.")

        val jsonText = json.encodeToString(CloudDayPayloadDto.serializer(), payload)
        val request = Request.Builder()
            .url(url)
            .addAuthHeaders(storeId, editorPassword)
            .put(jsonText.toRequestBody(MEDIA_TYPE_JSON))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return@executeSafe parseError(response.code, bodyText)
            }
            val parsed = json.decodeFromString(CloudUploadScheduleResponse.serializer(), bodyText)
            CloudApiResult.Success(parsed.updatedAtMs)
        }
    }

    override suspend fun uploadPhoto(
        storeId: String,
        editorPassword: String,
        date: LocalDate,
        jpegBytes: ByteArray
    ): CloudApiResult<String> = executeSafe {
        val url = buildUrl("v1", "schedules", date.toString(), "photo")
            ?: return@executeSafe CloudApiResult.Error("URL de API inválida.")

        val request = Request.Builder()
            .url(url)
            .addAuthHeaders(storeId, editorPassword)
            .put(jpegBytes.toRequestBody(MEDIA_TYPE_JPEG))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return@executeSafe parseError(response.code, bodyText)
            }
            val parsed = json.decodeFromString(CloudUploadPhotoResponse.serializer(), bodyText)
            CloudApiResult.Success(parsed.photoSha256)
        }
    }

    override suspend fun deleteSchedule(
        storeId: String,
        editorPassword: String,
        date: LocalDate
    ): CloudApiResult<Unit> = executeSafe {
        val url = buildUrl("v1", "schedules", date.toString())
            ?: return@executeSafe CloudApiResult.Error("URL de API inválida.")

        val request = Request.Builder()
            .url(url)
            .addAuthHeaders(storeId, editorPassword)
            .delete()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val bodyText = response.body?.string().orEmpty()
                return@executeSafe parseError(response.code, bodyText)
            }
            CloudApiResult.Success(Unit)
        }
    }

    private fun buildUrl(vararg segments: String) =
        normalizedBaseUrl.toHttpUrlOrNull()?.newBuilder()?.apply {
            segments.forEach { addPathSegment(it) }
        }?.build()

    private fun Request.Builder.addAuthHeaders(
        storeId: String,
        password: String
    ): Request.Builder {
        return header(HEADER_STORE_ID, CloudSyncPreferences.normalizeStoreId(storeId))
            .header(HEADER_STORE_PASSWORD, password.trim())
    }

    private suspend fun <T> executeSafe(
        block: () -> CloudApiResult<T>
    ): CloudApiResult<T> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext CloudApiResult.Error(
                message = "La URL del servidor en la nube no está configurada."
            )
        }
        try {
            block()
        } catch (_: IOException) {
            CloudApiResult.Error(
                message = "Sin conexión a internet o no se pudo contactar al servidor.",
                isNetworkError = true
            )
        } catch (error: Exception) {
            CloudApiResult.Error(
                message = error.message?.takeIf { it.isNotBlank() }
                    ?: "Error inesperado al procesar la respuesta del servidor."
            )
        }
    }

    private fun parseError(httpCode: Int, bodyText: String): CloudApiResult.Error {
        val serverMessage = runCatching {
            json.decodeFromString(CloudErrorResponse.serializer(), bodyText).error
        }.getOrNull()?.takeIf { it.isNotBlank() }

        val fallback = when (httpCode) {
            401 -> "Código de tienda o contraseña incorrectos."
            403 -> "No tenés permisos de editor para realizar esta acción."
            404 -> "No se encontró el recurso solicitado en la nube."
            413 -> "El archivo o planilla supera el tamaño máximo permitido."
            else -> "El servidor respondió con error HTTP $httpCode."
        }
        return CloudApiResult.Error(
            message = serverMessage ?: fallback,
            httpCode = httpCode,
            isAuthError = httpCode == 401 || httpCode == 403
        )
    }

    companion object {
        private const val HEADER_STORE_ID = "X-Store-Id"
        private const val HEADER_STORE_PASSWORD = "X-Store-Password"
        private val MEDIA_TYPE_JSON = "application/json; charset=utf-8".toMediaType()
        private val MEDIA_TYPE_JPEG = "image/jpeg".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}