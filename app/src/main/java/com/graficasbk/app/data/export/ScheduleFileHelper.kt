package com.graficasbk.app.data.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

object ScheduleFileHelper {

    private const val EXPORTS_CACHE_DIR = "exports"
    private const val IMPORT_STAGING_CACHE_DIR = "import_staging"
    private const val STALE_CACHE_MILLIS = 60L * 60L * 1000L // 1 hora

    fun buildSuggestedFileName(
        legajo: String,
        date: LocalDate = LocalDate.now(),
        extension: String = "zip"
    ): String {
        val safeLegajo = legajo.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "")
        val suffix = safeLegajo.ifBlank { "usuario" }
        val dayMonth = "%02d-%02d".format(date.dayOfMonth, date.monthValue)
        val safeExt = extension.trim().trimStart('.').ifBlank { "zip" }
        return "graficas_${dayMonth}_${suffix}.$safeExt"
    }

    suspend fun exportZipToCacheFile(
        context: Context,
        fileName: String,
        employeesWithShifts: List<Pair<EmployeeProfile, List<WorkShift>>>,
        dailyMetas: List<DailyScheduleMeta>,
        storeName: String = ""
    ): Result<Pair<File, ZipExportStats>> = withContext(Dispatchers.IO) {
        runCatching {
            val exportsDir = File(context.cacheDir, EXPORTS_CACHE_DIR).apply { mkdirs() }
            cleanupStaleCacheFiles(exportsDir)
            val exportFile = File(exportsDir, fileName)
            val stats = FileOutputStream(exportFile).use { output ->
                ScheduleZipArchive.writeZipArchive(
                    outputStream = output,
                    employeesWithShifts = employeesWithShifts,
                    dailyMetas = dailyMetas,
                    storeName = storeName
                )
            }
            exportFile to stats
        }
    }

    fun createShareZipIntent(
        context: Context,
        zipFile: File
    ): Intent {
        val contentUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile
        )

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "Horarios - Fasti Horas")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        return Intent.createChooser(sendIntent, "Compartir horarios (.zip)")
    }

    suspend fun writeZipToUri(
        context: Context,
        uri: Uri,
        employeesWithShifts: List<Pair<EmployeeProfile, List<WorkShift>>>,
        dailyMetas: List<DailyScheduleMeta>,
        storeName: String = ""
    ): Result<ZipExportStats> = withContext(Dispatchers.IO) {
        runCatching {
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: error("No se pudo abrir el archivo de destino.")
            outputStream.use { stream ->
                ScheduleZipArchive.writeZipArchive(
                    outputStream = stream,
                    employeesWithShifts = employeesWithShifts,
                    dailyMetas = dailyMetas,
                    storeName = storeName
                )
            }
        }
    }

    suspend fun readImportFromUri(
        context: Context,
        uri: Uri
    ): Result<StagedScheduleImport> = withContext(Dispatchers.IO) {
        runCatching {
            val stagingBase = File(context.cacheDir, IMPORT_STAGING_CACHE_DIR).apply { mkdirs() }
            cleanupStaleCacheFiles(stagingBase)
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: error("No se pudo leer el archivo seleccionado.")
            inputStream.use { stream ->
                ScheduleZipArchive.readArchiveOrJson(
                    inputStream = stream,
                    stagingBaseDir = stagingBase
                ).getOrThrow()
            }
        }
    }

    suspend fun applyStagedImport(
        appContext: Context,
        repository: ScheduleRepository,
        staged: StagedScheduleImport
    ): Result<String> {
        return try {
            val importedPhotoPaths = linkedMapOf<LocalDate, String>()
            for ((date, stagedFile) in staged.stagedPhotosByDate) {
                val savedFile = SchedulePhotoStorage.importStagedPhotoToDate(
                    context = appContext,
                    stagedFile = stagedFile,
                    date = date
                )
                if (savedFile != null) {
                    importedPhotoPaths[date] = savedFile.absolutePath
                }
            }

            val metaByDate = staged.teamResult.dailyMetas.associateBy { it.date }
            val allMetaDates = (metaByDate.keys + importedPhotoPaths.keys).sorted()
            val mergedMetas = allMetaDates.map { date ->
                val existing = metaByDate[date]
                DailyScheduleMeta(
                    date = date,
                    storeName = existing?.storeName.orEmpty().ifBlank { staged.teamResult.storeName },
                    scheduleVersion = existing?.scheduleVersion ?: 1,
                    imageFilePath = importedPhotoPaths[date],
                    expectedAssignments = existing?.expectedAssignments,
                    expectedTotalHours = existing?.expectedTotalHours
                )
            }

            repository.saveTeamScheduleBatch(
                employees = staged.teamResult.employees,
                shifts = staged.teamResult.shifts,
                dailyMetas = mergedMetas,
                recordHistoryForCurrentUser = true
            )

            Result.success(
                buildImportSuccessMessage(
                    shiftsCount = staged.teamResult.shifts.size,
                    employeesCount = staged.teamResult.employees.size,
                    photosCount = importedPhotoPaths.size
                )
            )
        } catch (error: Throwable) {
            Result.failure(error)
        } finally {
            SchedulePhotoStorage.deleteDirectorySafely(staged.stagingDir)
        }
    }

    private fun buildImportSuccessMessage(
        shiftsCount: Int,
        employeesCount: Int,
        photosCount: Int
    ): String {
        val base = if (shiftsCount == 1) {
            "Se cargó 1 horario"
        } else {
            "Se cargaron $shiftsCount horarios"
        }
        val details = mutableListOf<String>()
        if (employeesCount > 1) {
            details.add("$employeesCount empleados")
        }
        if (photosCount == 1) {
            details.add("1 foto")
        } else if (photosCount > 1) {
            details.add("$photosCount fotos")
        }
        return if (details.isEmpty()) {
            "$base."
        } else {
            "$base (${details.joinToString(", ")})."
        }
    }

    private fun cleanupStaleCacheFiles(directory: File) {
        val cutoff = System.currentTimeMillis() - STALE_CACHE_MILLIS
        directory.listFiles()?.forEach { child ->
            if (child.lastModified() < cutoff) {
                runCatching { child.deleteRecursively() }
            }
        }
    }
}