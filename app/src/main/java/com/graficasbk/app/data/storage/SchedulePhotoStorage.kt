package com.graficasbk.app.data.storage

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object SchedulePhotoStorage {

    private const val PHOTOS_FOLDER = "schedule_photos"
    private const val JPEG_QUALITY = 85
    const val DEFAULT_MAX_EDGE_PX = 2000
    const val EXPORT_MAX_EDGE_PX = 1200
    const val EXPORT_JPEG_QUALITY = 60

    const val LOCAL_PHOTO_RETENTION_DAYS = 60L

    const val EXPORT_PHOTO_MAX_AGE_DAYS = 30L

    private val PHOTO_FILE_DATE_REGEX = Regex(
        """^grafica_(?:[A-Za-z0-9_-]+_)?(\d{4}-\d{2}-\d{2})_.*\.jpg$"""
    )

    fun photosDirectory(context: Context): File {
        val dir = File(context.filesDir, PHOTOS_FOLDER)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun sanitizeOwner(ownerLegajo: String?): String? {
        val clean = ownerLegajo
            ?.trim()
            ?.uppercase()
            ?.replace(Regex("[^A-Z0-9-]"), "")
            ?.takeIf { it.isNotBlank() }
        return clean
    }

    fun buildPhotoFileName(
        date: LocalDate,
        timestampMillis: Long,
        ownerLegajo: String? = null
    ): String {
        val owner = sanitizeOwner(ownerLegajo)
        return if (owner != null) {
            "grafica_${owner}_${date}_$timestampMillis.jpg"
        } else {
            "grafica_${date}_$timestampMillis.jpg"
        }
    }

    fun computeSubsampleFactor(
        rawWidth: Int,
        rawHeight: Int,
        maxEdgePx: Int = DEFAULT_MAX_EDGE_PX
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || maxEdgePx <= 0) return 1
        var factor = 1
        var longest = max(rawWidth, rawHeight)
        while (longest / 2 >= maxEdgePx) {
            factor *= 2
            longest /= 2
        }
        return factor
    }

    fun computeScaledDimensions(
        width: Int,
        height: Int,
        maxEdgePx: Int = DEFAULT_MAX_EDGE_PX
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0 || maxEdgePx <= 0) return width to height
        val longest = max(width, height)
        if (longest <= maxEdgePx) return width to height

        val ratio = maxEdgePx.toDouble() / longest.toDouble()
        val targetWidth = (width * ratio).roundToInt().coerceAtLeast(1)
        val targetHeight = (height * ratio).roundToInt().coerceAtLeast(1)
        return targetWidth to targetHeight
    }

    fun isValidImageFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            bounds.outWidth > 0 && bounds.outHeight > 0
        }.getOrDefault(false)
    }

    fun compressPhotoForExport(
        sourceFile: File,
        outputStream: OutputStream,
        maxEdgePx: Int = EXPORT_MAX_EDGE_PX,
        jpegQuality: Int = EXPORT_JPEG_QUALITY
    ): Boolean {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return false
        }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@runCatching false
            }

            val rotationDegrees = readRotationDegrees(sourceFile)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSubsampleFactor(bounds.outWidth, bounds.outHeight, maxEdgePx)
            }
            val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
                ?: return@runCatching false

            val processed = try {
                normalizeBitmap(decoded, rotationDegrees, maxEdgePx)
            } catch (error: Throwable) {
                decoded.recycle()
                throw error
            }
            if (processed !== decoded) {
                decoded.recycle()
            }

            try {
                processed.compress(Bitmap.CompressFormat.JPEG, jpegQuality, outputStream)
            } finally {
                processed.recycle()
            }
        }.getOrDefault(false)
    }

    suspend fun saveStagedScanPhoto(
        context: Context,
        sourceUri: Uri,
        maxEdgePx: Int = DEFAULT_MAX_EDGE_PX
    ): File = withContext(Dispatchers.IO) {
        val dir = photosDirectory(context)
        val stagedOutput = File(dir, ".pending_scan_${UUID.randomUUID()}.jpg")
        decodeAndCompressToFile(context, sourceUri, stagedOutput, maxEdgePx)
        stagedOutput
    }

    suspend fun promoteStagedPhotoToDate(
        context: Context,
        stagedFile: File,
        date: LocalDate,
        ownerLegajo: String? = null
    ): File = withContext(Dispatchers.IO) {
        val dir = photosDirectory(context)
        val targetFile = File(dir, buildPhotoFileName(date, System.currentTimeMillis(), ownerLegajo))
        if (!stagedFile.renameTo(targetFile)) {
            stagedFile.copyTo(targetFile, overwrite = true)
            runCatching { stagedFile.delete() }
        }
        cleanupOldPhotosForDate(dir, date, keepFileName = targetFile.name, ownerLegajo = ownerLegajo)
        targetFile
    }

    suspend fun importStagedPhotoToDate(
        context: Context,
        stagedFile: File,
        date: LocalDate,
        ownerLegajo: String? = null
    ): File? = withContext(Dispatchers.IO) {
        if (!isValidImageFile(stagedFile)) {
            deleteFileSafely(stagedFile)
            return@withContext null
        }
        promoteStagedPhotoToDate(context, stagedFile, date, ownerLegajo)
    }

    suspend fun saveSchedulePhoto(
        context: Context,
        sourceUri: Uri,
        date: LocalDate,
        maxEdgePx: Int = DEFAULT_MAX_EDGE_PX,
        ownerLegajo: String? = null
    ): File = withContext(Dispatchers.IO) {
        val dir = photosDirectory(context)
        val now = System.currentTimeMillis()
        val tempOutput = File(dir, ".out_${date}_$now.jpg")
        val targetFile = File(dir, buildPhotoFileName(date, now, ownerLegajo))
        try {
            decodeAndCompressToFile(context, sourceUri, tempOutput, maxEdgePx)
            if (!tempOutput.renameTo(targetFile)) {
                tempOutput.copyTo(targetFile, overwrite = true)
                tempOutput.delete()
            }
            cleanupOldPhotosForDate(dir, date, keepFileName = targetFile.name, ownerLegajo = ownerLegajo)
            targetFile
        } catch (error: Throwable) {
            runCatching { tempOutput.delete() }
            throw error
        }
    }

    fun deleteFileSafely(file: File?) {
        if (file != null) {
            runCatching { if (file.exists()) file.delete() }
        }
    }

    fun deleteDirectorySafely(directory: File?) {
        if (directory != null) {
            runCatching {
                if (directory.exists()) {
                    directory.deleteRecursively()
                }
            }
        }
    }

    fun isDateWithinRetention(
        date: LocalDate,
        maxAgeDays: Long,
        referenceDate: LocalDate = LocalDate.now()
    ): Boolean {
        val cutoffDate = referenceDate.minusDays(maxAgeDays.coerceAtLeast(0L))
        return !date.isBefore(cutoffDate)
    }

    fun extractDateFromPhotoFileName(fileName: String): LocalDate? {
        val dateIso = PHOTO_FILE_DATE_REGEX.matchEntire(fileName)?.groupValues?.getOrNull(1)
            ?: return null
        return runCatching { LocalDate.parse(dateIso) }.getOrNull()
    }

    fun purgeExpiredPhotosInDirectory(
        directory: File,
        maxAgeDays: Long = LOCAL_PHOTO_RETENTION_DAYS,
        referenceDate: LocalDate = LocalDate.now()
    ): Int {
        if (!directory.exists() || !directory.isDirectory) return 0
        var deletedCount = 0
        directory.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val photoDate = extractDateFromPhotoFileName(file.name) ?: return@forEach
            if (!isDateWithinRetention(photoDate, maxAgeDays, referenceDate)) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    deletedCount++
                }
            }
        }
        return deletedCount
    }

    private fun decodeAndCompressToFile(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        maxEdgePx: Int
    ) {
        val dir = photosDirectory(context)
        val stagedRaw = File(dir, ".raw_${UUID.randomUUID()}.tmp")

        try {
            val copiedBytes = openUriInputStream(context, sourceUri)?.use { input ->
                FileOutputStream(stagedRaw).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalArgumentException(
                "No se pudo leer la imagen (${sourceUri.scheme ?: "origen desconocido"})."
            )

            require(copiedBytes > 0L) {
                "La imagen seleccionada está vacía."
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(stagedRaw.absolutePath, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "El archivo seleccionado no es una imagen válida."
            }

            val rotationDegrees = readRotationDegrees(stagedRaw)

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSubsampleFactor(bounds.outWidth, bounds.outHeight, maxEdgePx)
            }
            val decoded = BitmapFactory.decodeFile(stagedRaw.absolutePath, decodeOpts)
                ?: throw IllegalStateException("No se pudo decodificar la imagen.")

            val processed = normalizeBitmap(decoded, rotationDegrees, maxEdgePx)
            if (processed !== decoded) {
                decoded.recycle()
            }

            try {
                FileOutputStream(outputFile).use { output ->
                    val ok = processed.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                    if (!ok) throw IllegalStateException("Error al comprimir la imagen en JPEG.")
                }
            } finally {
                processed.recycle()
            }
        } catch (error: Throwable) {
            runCatching { outputFile.delete() }
            throw error
        } finally {
            runCatching { stagedRaw.delete() }
        }
    }

    private fun openUriInputStream(context: Context, uri: Uri): InputStream? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val filePath = uri.path ?: return null
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                return FileInputStream(file)
            }
        }
        val resolver = context.contentResolver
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

    private fun normalizeBitmap(
        source: Bitmap,
        rotationDegrees: Float,
        maxEdgePx: Int
    ): Bitmap {
        val rotated = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val (targetW, targetH) = computeScaledDimensions(rotated.width, rotated.height, maxEdgePx)
        if (targetW == rotated.width && targetH == rotated.height) {
            return rotated
        }

        val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
        if (rotated !== source) {
            rotated.recycle()
        }
        return scaled
    }

    private fun cleanupOldPhotosForDate(
        directory: File,
        date: LocalDate,
        keepFileName: String,
        ownerLegajo: String? = null
    ) {
        val owner = sanitizeOwner(ownerLegajo)
        val prefix = if (owner != null) {
            "grafica_${owner}_${date}_"
        } else {
            "grafica_${date}_"
        }
        directory.listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) && it.name != keepFileName }
            ?.forEach { oldFile -> runCatching { oldFile.delete() } }
    }
}