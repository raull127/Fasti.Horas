package com.graficasbk.app.data.export

import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.WorkShift
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipExportStats(
    val photoCount: Int,
    val employeeCount: Int,
    val shiftCount: Int
)

data class StagedScheduleImport(
    val teamResult: ImportedTeamScheduleResult,
    val stagedPhotosByDate: Map<LocalDate, File>,
    val stagingDir: File?,
    val isZipArchive: Boolean
) {
    val photoCount: Int get() = stagedPhotosByDate.size
}

object ScheduleZipArchive {

    const val JSON_ENTRY_NAME = "horarios.json"
    const val PHOTOS_DIR_PREFIX = "photos/"

    private const val MAX_JSON_BYTES = 10L * 1024L * 1024L   // 10 MB
    private const val MAX_PHOTO_BYTES = 10L * 1024L * 1024L  // 10 MB por foto
    private const val MAX_PHOTOS_COUNT = 500
    private val PHOTO_ENTRY_REGEX = Regex("^photos/(\\d{4}-\\d{2}-\\d{2})\\.jpg$")

    fun buildPhotoEntryName(date: LocalDate): String = "$PHOTOS_DIR_PREFIX$date.jpg"

    fun isZipMagicHeader(header: ByteArray, length: Int): Boolean {
        if (length < 4) return false
        val isLocalFile = header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        val isEmptyArchive = header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x05.toByte() &&
                header[3] == 0x06.toByte()
        return isLocalFile || isEmptyArchive
    }

    fun writeZipArchive(
        outputStream: OutputStream,
        employeesWithShifts: List<Pair<EmployeeProfile, List<WorkShift>>>,
        dailyMetas: List<DailyScheduleMeta>,
        storeName: String = "",
        exportedAt: LocalDateTime = LocalDateTime.now(),
        maxPhotoAgeDays: Long? = SchedulePhotoStorage.EXPORT_PHOTO_MAX_AGE_DAYS,
        photoCompressor: (File, OutputStream) -> Boolean = { file, out ->
            SchedulePhotoStorage.compressPhotoForExport(file, out)
        }
    ): ZipExportStats {
        val uniqueMetasByDate = dailyMetas.associateBy { it.date }.values.sortedBy { it.date }
        val includedPhotos = linkedMapOf<LocalDate, String>()
        val exportDate = exportedAt.toLocalDate()

        ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
            // 1) Recomprimir y agregar de a una foto por vez (solo fotos <= 30 días + futuras)
            for (meta in uniqueMetasByDate) {
                if (maxPhotoAgeDays != null &&
                    !SchedulePhotoStorage.isDateWithinRetention(
                        date = meta.date,
                        maxAgeDays = maxPhotoAgeDays,
                        referenceDate = exportDate
                    )
                ) {
                    continue
                }
                val path = meta.imageFilePath?.trim().orEmpty()
                if (path.isBlank()) continue
                val sourceFile = File(path)
                if (!sourceFile.exists() || !sourceFile.isFile) continue

                val photoBuffer = ByteArrayOutputStream(64 * 1024)
                val ok = runCatching { photoCompressor(sourceFile, photoBuffer) }.getOrDefault(false)
                if (ok && photoBuffer.size() > 0) {
                    val entryName = buildPhotoEntryName(meta.date)
                    zipOut.putNextEntry(ZipEntry(entryName))
                    photoBuffer.writeTo(zipOut)
                    zipOut.closeEntry()
                    includedPhotos[meta.date] = entryName
                }
            }

            // 2) Escribir horarios.json referenciando solo las fotos realmente incluidas
            val jsonText = ScheduleJsonCodec.encodeTeamSchedule(
                employeesWithShifts = employeesWithShifts,
                storeName = storeName,
                exportedAt = exportedAt,
                dailyMetas = uniqueMetasByDate,
                photoEntryNamesByDate = includedPhotos
            )
            zipOut.putNextEntry(ZipEntry(JSON_ENTRY_NAME))
            zipOut.write(jsonText.toByteArray(Charsets.UTF_8))
            zipOut.closeEntry()
            zipOut.finish()
        }

        return ZipExportStats(
            photoCount = includedPhotos.size,
            employeeCount = employeesWithShifts.size,
            shiftCount = employeesWithShifts.sumOf { it.second.size }
        )
    }

    fun readArchiveOrJson(
        inputStream: InputStream,
        stagingBaseDir: File
    ): Result<StagedScheduleImport> {
        return runCatching {
            val pushback = PushbackInputStream(BufferedInputStream(inputStream), 4)
            val header = ByteArray(4)
            val readCount = readUpTo(pushback, header)
            require(readCount > 0) { "El archivo seleccionado está vacío." }
            pushback.unread(header, 0, readCount)

            if (isZipMagicHeader(header, readCount)) {
                readZipStream(pushback, stagingBaseDir)
            } else {
                readLegacyJsonStream(pushback)
            }
        }
    }

    private fun readLegacyJsonStream(inputStream: InputStream): StagedScheduleImport {
        val bytes = readLimitedBytes(inputStream, MAX_JSON_BYTES)
            ?: error("El archivo .json supera el tamaño máximo permitido.")
        val rawJson = bytes.toString(Charsets.UTF_8)
        val document = ScheduleJsonCodec.decodeDocument(rawJson).getOrThrow()
        val team = ScheduleJsonCodec.extractAllTeamSchedules(document).getOrThrow()
        return StagedScheduleImport(
            teamResult = team,
            stagedPhotosByDate = emptyMap(),
            stagingDir = null,
            isZipArchive = false
        )
    }

    private fun readZipStream(
        inputStream: InputStream,
        stagingBaseDir: File
    ): StagedScheduleImport {
        if (!stagingBaseDir.exists()) {
            stagingBaseDir.mkdirs()
        }
        val stagingDir = File(stagingBaseDir, "import_${UUID.randomUUID()}").apply { mkdirs() }
        val stagedPhotos = linkedMapOf<LocalDate, File>()
        var rawJson: String? = null

        try {
            ZipInputStream(inputStream).use { zipIn ->
                var entry = zipIn.nextEntry
                while (entry != null) {
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    val isSuspicious = entry.isDirectory || normalizedName.contains("..")

                    if (!isSuspicious) {
                        when {
                            normalizedName == JSON_ENTRY_NAME -> {
                                val jsonBytes = readLimitedBytes(zipIn, MAX_JSON_BYTES)
                                    ?: error("El archivo horarios.json dentro del .zip es demasiado grande.")
                                rawJson = jsonBytes.toString(Charsets.UTF_8)
                            }

                            stagedPhotos.size < MAX_PHOTOS_COUNT -> {
                                val match = PHOTO_ENTRY_REGEX.matchEntire(normalizedName)
                                val date = match?.groupValues?.getOrNull(1)?.let { iso ->
                                    runCatching { LocalDate.parse(iso) }.getOrNull()
                                }
                                if (date != null) {
                                    // Nombre generado por nosotros (nunca desde entry.name) -> inmune a Zip Slip
                                    val safeFile = File(stagingDir, "photo_$date.jpg")
                                    val written = FileOutputStream(safeFile).use { out ->
                                        copyStreamWithLimit(zipIn, out, MAX_PHOTO_BYTES)
                                    }
                                    if (written > 0L) {
                                        stagedPhotos[date] = safeFile
                                    } else {
                                        SchedulePhotoStorage.deleteFileSafely(safeFile)
                                    }
                                }
                            }
                        }
                    }

                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }

            val jsonContent = requireNotNull(rawJson) {
                "El archivo .zip no contiene horarios.json válido."
            }
            val document = ScheduleJsonCodec.decodeDocument(jsonContent).getOrThrow()
            val team = ScheduleJsonCodec.extractAllTeamSchedules(document).getOrThrow()

            val effectiveStagingDir = if (stagedPhotos.isEmpty()) {
                SchedulePhotoStorage.deleteDirectorySafely(stagingDir)
                null
            } else {
                stagingDir
            }

            return StagedScheduleImport(
                teamResult = team,
                stagedPhotosByDate = stagedPhotos,
                stagingDir = effectiveStagingDir,
                isZipArchive = true
            )
        } catch (error: Throwable) {
            SchedulePhotoStorage.deleteDirectorySafely(stagingDir)
            throw error
        }
    }

    private fun readUpTo(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val count = input.read(buffer, total, buffer.size - total)
            if (count == -1) break
            total += count
        }
        return total
    }

    private fun readLimitedBytes(input: InputStream, maxBytes: Long): ByteArray? {
        val output = ByteArrayOutputStream()
        val written = copyStreamWithLimit(input, output, maxBytes)
        return if (written < 0L) null else output.toByteArray()
    }

    private fun copyStreamWithLimit(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long
    ): Long {
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            total += count
            if (total > maxBytes) {
                return -1L
            }
            output.write(buffer, 0, count)
        }
        return total
    }
}