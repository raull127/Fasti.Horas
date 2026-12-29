package com.graficasbk.app.data.export

import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.graficasbk.app.data.storage.SchedulePhotoStorage



class ScheduleZipArchiveTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun writeAndReadZip_roundTripPreservesShiftsDisplayOrderMetasAndPhotos() {
        val date1 = LocalDate.of(2026, 12, 1)
        val date2 = LocalDate.of(2026, 12, 2)
        val dateMissingPhoto = LocalDate.of(2026, 12, 3)

        val photo1Bytes = "fake-jpeg-day-1".toByteArray()
        val photo2Bytes = "fake-jpeg-day-2-longer-content".toByteArray()
        val photo1File = tempFolder.newFile("grafica_2026-12-01.jpg").apply { writeBytes(photo1Bytes) }
        val photo2File = tempFolder.newFile("grafica_2026-12-02.jpg").apply { writeBytes(photo2Bytes) }
        val missingFile = File(tempFolder.root, "no_existe.jpg")

        val emp1 = EmployeeProfile(legajo = "B00001", fullName = "PEREZ, JUAN", storeName = "19 - BK Demo")
        val emp2 = EmployeeProfile(legajo = "B00002", fullName = "GOMEZ, ANA", storeName = "19 - BK Demo")

        val employeesWithShifts = listOf(
            emp1 to listOf(
                WorkShift(date1, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(15, 0), displayOrder = 1),
                WorkShift(date2, "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0), scheduleVersion = 2, displayOrder = 4)
            ),
            emp2 to listOf(
                WorkShift(date1, "B00002", ShiftStatus.OFF, displayOrder = 2)
            )
        )

        val dailyMetas = listOf(
            DailyScheduleMeta(date1, storeName = "19 - BK Demo", scheduleVersion = 1, imageFilePath = photo1File.absolutePath, expectedAssignments = 2, expectedTotalHours = 6),
            DailyScheduleMeta(date2, storeName = "19 - BK Demo", scheduleVersion = 2, imageFilePath = photo2File.absolutePath, expectedAssignments = 1, expectedTotalHours = 7),
            DailyScheduleMeta(dateMissingPhoto, storeName = "19 - BK Demo", scheduleVersion = 1, imageFilePath = missingFile.absolutePath)
        )

        val zipBytesOut = ByteArrayOutputStream()
        val stats = ScheduleZipArchive.writeZipArchive(
            outputStream = zipBytesOut,
            employeesWithShifts = employeesWithShifts,
            dailyMetas = dailyMetas,
            storeName = "19 - BK Demo",
            exportedAt = LocalDateTime.of(2026, 12, 5, 10, 0),
            photoCompressor = { file, out ->
                file.inputStream().use { it.copyTo(out) }
                true
            }
        )

        val zipBytes = zipBytesOut.toByteArray()
        assertTrue(ScheduleZipArchive.isZipMagicHeader(zipBytes, zipBytes.size))
        assertEquals(2, stats.photoCount) // La foto inexistente se omite sin fallar
        assertEquals(2, stats.employeeCount)
        assertEquals(3, stats.shiftCount)

        val stagingBase = tempFolder.newFolder("staging")
        val imported = ScheduleZipArchive.readArchiveOrJson(
            inputStream = ByteArrayInputStream(zipBytes),
            stagingBaseDir = stagingBase
        ).getOrThrow()

        assertTrue(imported.isZipArchive)
        assertEquals(2, imported.photoCount)
        assertNotNull(imported.stagingDir)
        assertEquals(2, imported.teamResult.employees.size)
        assertEquals(3, imported.teamResult.shifts.size)
        assertEquals(1, imported.teamResult.shifts[0].displayOrder)
        assertEquals(4, imported.teamResult.shifts[1].displayOrder)
        assertEquals(3, imported.teamResult.dailyMetas.size)
        assertEquals(2, imported.teamResult.dailyMetas[0].expectedAssignments)
        assertEquals(7, imported.teamResult.dailyMetas[1].expectedTotalHours)

        val extractedPhoto1 = imported.stagedPhotosByDate[date1]
        val extractedPhoto2 = imported.stagedPhotosByDate[date2]
        assertNotNull(extractedPhoto1)
        assertNotNull(extractedPhoto2)
        assertNull(imported.stagedPhotosByDate[dateMissingPhoto])
        assertArrayEquals(photo1Bytes, extractedPhoto1!!.readBytes())
        assertArrayEquals(photo2Bytes, extractedPhoto2!!.readBytes())
    }

    @Test
    fun readArchiveOrJson_legacyV135JsonFile_decodesWithoutPhotos() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "app": "GraficasBK",
              "exportedAtIso": "2026-12-05T10:00:00",
              "storeName": "19 - BK Demo",
              "employees": [
                {
                  "legajo": "B00001",
                  "fullName": "PEREZ, JUAN",
                  "totalMinutes": 360,
                  "totalFormatted": "6h",
                  "workedDays": 1,
                  "offDays": 0,
                  "shifts": [
                    { "dateIso": "2026-12-05", "status": "WORKING", "startTime": "09:00", "endTime": "15:00" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val stagingBase = tempFolder.newFolder("staging_legacy")
        val imported = ScheduleZipArchive.readArchiveOrJson(
            inputStream = ByteArrayInputStream(legacyJson.toByteArray(Charsets.UTF_8)),
            stagingBaseDir = stagingBase
        ).getOrThrow()

        assertFalse(imported.isZipArchive)
        assertEquals(0, imported.photoCount)
        assertNull(imported.stagingDir)
        assertEquals(1, imported.teamResult.employees.size)
        assertEquals("PEREZ, JUAN", imported.teamResult.employees.first().fullName)
        assertEquals(1, imported.teamResult.shifts.size)
        assertNull(imported.teamResult.shifts.first().displayOrder)
    }

    @Test
    fun readArchiveOrJson_zipWithZipSlipAndInvalidEntries_ignoresMaliciousEntriesSafely() {
        val validJson = ScheduleJsonCodec.encodeEmployeeSchedule(
            profile = EmployeeProfile("B00001", "PEREZ, JUAN"),
            shifts = listOf(WorkShift(LocalDate.of(2026, 12, 2), "B00001", ShiftStatus.OFF))
        )

        val zipOutBytes = ByteArrayOutputStream()
        ZipOutputStream(zipOutBytes).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil.txt"))
            zos.write("malicioso".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("photos/../../escape.jpg"))
            zos.write("malicioso".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("photos/no-es-fecha.jpg"))
            zos.write("invalido".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("photos/2026-12-02.jpg"))
            zos.write("foto-valida".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry(ScheduleZipArchive.JSON_ENTRY_NAME))
            zos.write(validJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val stagingBase = tempFolder.newFolder("staging_sec")
        val imported = ScheduleZipArchive.readArchiveOrJson(
            inputStream = ByteArrayInputStream(zipOutBytes.toByteArray()),
            stagingBaseDir = stagingBase
        ).getOrThrow()

        assertEquals(1, imported.photoCount)
        assertTrue(imported.stagedPhotosByDate.containsKey(LocalDate.of(2026, 12, 2)))
        assertFalse(File(tempFolder.root, "evil.txt").exists())
        assertFalse(File(stagingBase, "escape.jpg").exists())
    }

    @Test
    fun readArchiveOrJson_zipWithoutHorariosJson_returnsFailureAndCleansStaging() {
        val zipOutBytes = ByteArrayOutputStream()
        ZipOutputStream(zipOutBytes).use { zos ->
            zos.putNextEntry(ZipEntry("photos/2026-12-01.jpg"))
            zos.write("solo-foto".toByteArray())
            zos.closeEntry()
        }

        val stagingBase = tempFolder.newFolder("staging_fail")
        val result = ScheduleZipArchive.readArchiveOrJson(
            inputStream = ByteArrayInputStream(zipOutBytes.toByteArray()),
            stagingBaseDir = stagingBase
        )

        assertTrue(result.isFailure)
        assertTrue(stagingBase.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun writeAndReadZip_withZeroPhotos_succeedsAndLeavesNoStagingDir() {
        val emp = EmployeeProfile("B00001", "PEREZ, JUAN")
        val shift = WorkShift(LocalDate.of(2026, 12, 1), "B00001", ShiftStatus.OFF)

        val zipBytesOut = ByteArrayOutputStream()
        val stats = ScheduleZipArchive.writeZipArchive(
            outputStream = zipBytesOut,
            employeesWithShifts = listOf(emp to listOf(shift)),
            dailyMetas = emptyList()
        )
        assertEquals(0, stats.photoCount)

        val stagingBase = tempFolder.newFolder("staging_empty_photos")
        val imported = ScheduleZipArchive.readArchiveOrJson(
            inputStream = ByteArrayInputStream(zipBytesOut.toByteArray()),
            stagingBaseDir = stagingBase
        ).getOrThrow()

        assertTrue(imported.isZipArchive)
        assertEquals(0, imported.photoCount)
        assertNull(imported.stagingDir)
        assertTrue(stagingBase.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun readArchiveOrJson_emptyStream_returnsFailure() {
        val stagingBase = tempFolder.newFolder("staging_empty")
        val result = ScheduleZipArchive.readArchiveOrJson(
            inputStream = ByteArrayInputStream(ByteArray(0)),
            stagingBaseDir = stagingBase
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun writeZipArchive_onlyIncludesPhotosWithin30DaysAndKeepsAllShifts() {
        val exportDate = LocalDate.of(2026, 12, 20)
        val tooOldDate = LocalDate.of(2026, 11, 19)    // 31 días -> excluir foto, conservar horario
        val boundaryDate = LocalDate.of(2026, 11, 20)  // 30 días exactos -> incluir foto
        val recentDate = LocalDate.of(2026, 12, 18)    // 2 días -> incluir foto
        val futureDate = LocalDate.of(2026, 12, 25)    // futura -> incluir foto

        val oldPhoto = tempFolder.newFile("grafica_2026-11-19_1.jpg").apply { writeBytes("old".toByteArray()) }
        val boundaryPhoto = tempFolder.newFile("grafica_2026-11-20_1.jpg").apply { writeBytes("bound".toByteArray()) }
        val recentPhoto = tempFolder.newFile("grafica_2026-12-18_1.jpg").apply { writeBytes("recent".toByteArray()) }
        val futurePhoto = tempFolder.newFile("grafica_2026-12-25_1.jpg").apply { writeBytes("future".toByteArray()) }

        val emp = EmployeeProfile("B00001", "PEREZ, JUAN", "19 - Local Centro")
        val shifts = listOf(
            WorkShift(tooOldDate, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(14, 0)),
            WorkShift(boundaryDate, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(14, 0)),
            WorkShift(recentDate, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(14, 0)),
            WorkShift(futureDate, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(14, 0))
        )
        val metas = listOf(
            DailyScheduleMeta(tooOldDate, "19 - Local Centro", 1, oldPhoto.absolutePath),
            DailyScheduleMeta(boundaryDate, "19 - Local Centro", 1, boundaryPhoto.absolutePath),
            DailyScheduleMeta(recentDate, "19 - Local Centro", 1, recentPhoto.absolutePath),
            DailyScheduleMeta(futureDate, "19 - Local Centro", 1, futurePhoto.absolutePath)
        )

        val zipOut = ByteArrayOutputStream()
        val stats = ScheduleZipArchive.writeZipArchive(
            outputStream = zipOut,
            employeesWithShifts = listOf(emp to shifts),
            dailyMetas = metas,
            storeName = "19 - Local Centro",
            exportedAt = exportDate.atTime(10, 0),
            photoCompressor = { file, out ->
                file.inputStream().use { it.copyTo(out) }
                true
            }
        )

        assertEquals(3, stats.photoCount)
        assertEquals(4, stats.shiftCount)

        val stagingBase = tempFolder.newFolder("staging_30d")
        val imported = ScheduleZipArchive.readArchiveOrJson(
            inputStream = ByteArrayInputStream(zipOut.toByteArray()),
            stagingBaseDir = stagingBase
        ).getOrThrow()

        assertEquals(4, imported.teamResult.shifts.size)
        assertNull(imported.stagedPhotosByDate[tooOldDate])
        assertNotNull(imported.stagedPhotosByDate[boundaryDate])
        assertNotNull(imported.stagedPhotosByDate[recentDate])
        assertNotNull(imported.stagedPhotosByDate[futureDate])
    }

    @Test
    fun purgeExpiredPhotosInDirectory_deletesOnlyPhotosOlderThan60Days() {
        val dir = tempFolder.newFolder("retention_60d")
        val referenceDate = LocalDate.of(2026, 12, 20)

        val expired = File(dir, SchedulePhotoStorage.buildPhotoFileName(referenceDate.minusDays(61), 1L)).apply {
            writeBytes("expired".toByteArray())
        }
        val boundary = File(dir, SchedulePhotoStorage.buildPhotoFileName(referenceDate.minusDays(60), 1L)).apply {
            writeBytes("boundary".toByteArray())
        }
        val recent = File(dir, SchedulePhotoStorage.buildPhotoFileName(referenceDate.minusDays(10), 1L)).apply {
            writeBytes("recent".toByteArray())
        }
        val future = File(dir, SchedulePhotoStorage.buildPhotoFileName(referenceDate.plusDays(5), 1L)).apply {
            writeBytes("future".toByteArray())
        }

        val deleted = SchedulePhotoStorage.purgeExpiredPhotosInDirectory(
            directory = dir,
            maxAgeDays = SchedulePhotoStorage.LOCAL_PHOTO_RETENTION_DAYS,
            referenceDate = referenceDate
        )

        assertEquals(1, deleted)
        assertFalse(expired.exists())
        assertTrue(boundary.exists())
        assertTrue(recent.exists())
        assertTrue(future.exists())
    }
}