package com.graficasbk.app.data.storage

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.math.min

class ProfilePhotoStorage(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _photoPathsByLegajo = MutableStateFlow(readAllPaths())
    val photoPathsByLegajo: StateFlow<Map<String, String>> = _photoPathsByLegajo.asStateFlow()

    fun getPhotoFile(pathsMap: Map<String, String>, legajo: String): File? {
        val key = legajo.trim().uppercase()
        val path = pathsMap[key] ?: return null
        return File(path).takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun saveProfilePhoto(sourceUri: Uri, legajo: String): File = withContext(Dispatchers.IO) {
        val normLegajo = legajo.trim().uppercase()
        require(normLegajo.isNotEmpty()) { "Legajo inválido." }

        val dir = photosDirectory()
        val stagedRaw = File(dir, ".raw_avatar_${UUID.randomUUID()}.tmp")
        val targetFile = File(dir, "avatar_${normLegajo}_${System.currentTimeMillis()}.jpg")

        try {
            val copiedBytes = openUriInputStream(sourceUri)?.use { input ->
                FileOutputStream(stagedRaw).use { output -> input.copyTo(output) }
            } ?: throw IllegalArgumentException("No se pudo leer la foto seleccionada.")

            require(copiedBytes > 0L) { "La imagen seleccionada está vacía." }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(stagedRaw.absolutePath, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "El archivo seleccionado no es una imagen válida."
            }

            val rotation = readRotationDegrees(stagedRaw)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = SchedulePhotoStorage.computeSubsampleFactor(
                    bounds.outWidth,
                    bounds.outHeight,
                    AVATAR_SIZE_PX
                )
            }

            val decoded = BitmapFactory.decodeFile(stagedRaw.absolutePath, decodeOpts)
                ?: throw IllegalStateException("No se pudo decodificar la imagen.")

            val processed = cropAndScaleSquare(decoded, rotation, AVATAR_SIZE_PX)
            if (processed !== decoded) {
                decoded.recycle()
            }

            try {
                FileOutputStream(targetFile).use { output ->
                    val ok = processed.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                    if (!ok) throw IllegalStateException("No se pudo guardar la foto de perfil.")
                }
            } finally {
                processed.recycle()
            }

            // Eliminar foto anterior del mismo legajo
            val previousPath = _photoPathsByLegajo.value[normLegajo]
            if (previousPath != null && previousPath != targetFile.absolutePath) {
                runCatching { File(previousPath).delete() }
            }

            prefs.edit().putString(KEY_PREFIX + normLegajo, targetFile.absolutePath).apply()
            _photoPathsByLegajo.value = _photoPathsByLegajo.value + (normLegajo to targetFile.absolutePath)
            targetFile
        } catch (error: Throwable) {
            runCatching { targetFile.delete() }
            throw error
        } finally {
            runCatching { stagedRaw.delete() }
        }
    }

    fun removeProfilePhoto(legajo: String) {
        val normLegajo = legajo.trim().uppercase()
        if (normLegajo.isEmpty()) return
        val existingPath = _photoPathsByLegajo.value[normLegajo]
        if (existingPath != null) {
            runCatching { File(existingPath).delete() }
        }
        prefs.edit().remove(KEY_PREFIX + normLegajo).apply()
        _photoPathsByLegajo.value = _photoPathsByLegajo.value - normLegajo
    }

    fun migratePhotoLegajo(oldLegajo: String, newLegajo: String) {
        val oldKey = oldLegajo.trim().uppercase()
        val newKey = newLegajo.trim().uppercase()
        if (oldKey.isEmpty() || newKey.isEmpty() || oldKey == newKey) return
        val currentMap = _photoPathsByLegajo.value
        val existingPath = currentMap[oldKey] ?: return

        prefs.edit()
            .remove(KEY_PREFIX + oldKey)
            .putString(KEY_PREFIX + newKey, existingPath)
            .apply()
        _photoPathsByLegajo.value = (currentMap - oldKey) + (newKey to existingPath)
    }

    private fun photosDirectory(): File {
        val dir = File(appContext.filesDir, PHOTOS_FOLDER)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun readAllPaths(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(KEY_PREFIX) && value is String) {
                val legajo = key.removePrefix(KEY_PREFIX)
                result[legajo] = value
            }
        }
        return result
    }

    private fun openUriInputStream(uri: Uri): InputStream? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val filePath = uri.path ?: return null
            val file = File(filePath)
            if (file.exists() && file.canRead()) return FileInputStream(file)
        }
        val resolver = appContext.contentResolver
        return runCatching { resolver.openInputStream(uri) }.getOrNull()
            ?: runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }.getOrNull()
    }

    private fun readRotationDegrees(imageFile: File): Float {
        return runCatching {
            when (ExifInterface(imageFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
    }

    private fun cropAndScaleSquare(source: Bitmap, rotationDegrees: Float, targetPx: Int): Bitmap {
        val rotated = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val side = min(rotated.width, rotated.height)
        val xOffset = (rotated.width - side) / 2
        val yOffset = (rotated.height - side) / 2
        val cropped = Bitmap.createBitmap(rotated, xOffset, yOffset, side, side)
        if (rotated !== source) {
            rotated.recycle()
        }

        if (cropped.width <= targetPx) {
            return cropped
        }

        val scaled = Bitmap.createScaledBitmap(cropped, targetPx, targetPx, true)
        cropped.recycle()
        return scaled
    }

    companion object {
        private const val PREFS_NAME = "graficasbk_profile_photos"
        private const val KEY_PREFIX = "avatar_"
        private const val PHOTOS_FOLDER = "profile_photos"
        private const val AVATAR_SIZE_PX = 512
        private const val JPEG_QUALITY = 85
    }
}