package com.graficasbk.app.data.export

import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import com.graficasbk.app.domain.model.DailyScheduleMeta



class ScheduleJsonCodecTest {

    @Test
    fun encodeAndDecode_roundTripPreservesProfileAndShifts() {
        val profile = EmployeeProfile(
            legajo = "B00001",
            fullName = "PEREZ, JUAN",
            storeName = "19 - BK Demo"
        )
        val shifts = listOf(
            WorkShift(
                date = LocalDate.of(2026, 12, 1),
                employeeLegajo = "B00001",
                status = ShiftStatus.WORKING,
                startTime = LocalTime.of(9, 0),
                endTime = LocalTime.of(14, 0),
                scheduleVersion = 1
            ),
            WorkShift(
                date = LocalDate.of(2026, 12, 2),
                employeeLegajo = "B00001",
                status = ShiftStatus.WORKING,
                startTime = LocalTime.of(20, 0),
                endTime = LocalTime.of(3, 0),
                scheduleVersion = 2
            ),
            WorkShift(
                date = LocalDate.of(2026, 12, 3),
                employeeLegajo = "B00001",
                status = ShiftStatus.OFF,
                scheduleVersion = 1
            )
        )

        val jsonText = ScheduleJsonCodec.encodeEmployeeSchedule(
            profile = profile,
            shifts = shifts,
            exportedAt = LocalDateTime.of(2026, 12, 5, 18, 30)
        )

        assertTrue(jsonText.contains("GraficasBK"))
        assertTrue(jsonText.contains("B00001"))
        assertTrue(jsonText.contains("PEREZ, JUAN"))
        assertTrue(jsonText.contains("20:00"))
        assertTrue(jsonText.contains("03:00"))

        val decodedDoc = ScheduleJsonCodec.decodeDocument(jsonText).getOrThrow()
        assertEquals("19 - BK Demo", decodedDoc.storeName)
        assertEquals(1, decodedDoc.employees.size)
        assertEquals(720L, decodedDoc.employees.first().totalMinutes) // 12h
        assertEquals("12h", decodedDoc.employees.first().totalFormatted)
        assertEquals(2, decodedDoc.employees.first().workedDays)
        assertEquals(1, decodedDoc.employees.first().offDays)

        val extracted = ScheduleJsonCodec.extractShiftsForEmployee(decodedDoc, "b00001").getOrThrow()
        assertTrue(extracted.matchedCurrentUser)
        assertEquals(3, extracted.shifts.size)
        assertEquals(LocalTime.of(20, 0), extracted.shifts[1].startTime)
        assertEquals(LocalTime.of(3, 0), extracted.shifts[1].endTime)
        assertEquals(2, extracted.shifts[1].scheduleVersion)
        assertEquals(ShiftStatus.OFF, extracted.shifts[2].status)
    }

    @Test
    fun decodeMultiEmployeeDocument_extractsOnlyMatchingLegajo() {
        val multiEmployeeJson = """
            {
              "schemaVersion": 1,
              "app": "GraficasBK",
              "exportedAtIso": "2026-12-05T10:00:00",
              "storeName": "19 - BK Demo",
              "employees": [
                {
                  "legajo": "B00001",
                  "fullName": "PEREZ, JUAN",
                  "totalMinutes": 300,
                  "totalFormatted": "5h",
                  "workedDays": 1,
                  "offDays": 0,
                  "shifts": [
                    { "dateIso": "2026-12-05", "status": "WORKING", "startTime": "06:00", "endTime": "11:00" }
                  ]
                },
                {
                  "legajo": "B00002",
                  "fullName": "GOMEZ, ANA",
                  "totalMinutes": 420,
                  "totalFormatted": "7h",
                  "workedDays": 1,
                  "offDays": 0,
                  "shifts": [
                    { "dateIso": "2026-12-05", "status": "WORKING", "startTime": "20:00", "endTime": "03:00" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val doc = ScheduleJsonCodec.decodeDocument(multiEmployeeJson).getOrThrow()
        val extracted = ScheduleJsonCodec.extractShiftsForEmployee(doc, "B00002").getOrThrow()

        assertTrue(extracted.matchedCurrentUser)
        assertEquals("GOMEZ, ANA", extracted.sourceEmployeeName)
        assertEquals(1, extracted.shifts.size)
        assertEquals(LocalTime.of(20, 0), extracted.shifts.first().startTime)
    }

    @Test
    fun decodeSingleOtherEmployee_fallsBackAndFlagsMismatch() {
        val profile = EmployeeProfile(legajo = "B99999", fullName = "LOPEZ, MARIA")
        val shift = WorkShift(
            date = LocalDate.of(2026, 12, 10),
            employeeLegajo = "B99999",
            status = ShiftStatus.WORKING,
            startTime = LocalTime.of(12, 0),
            endTime = LocalTime.of(18, 0)
        )

        val jsonText = ScheduleJsonCodec.encodeEmployeeSchedule(profile, listOf(shift))
        val doc = ScheduleJsonCodec.decodeDocument(jsonText).getOrThrow()
        val extracted = ScheduleJsonCodec.extractShiftsForEmployee(doc, "B00001").getOrThrow()

        assertFalse(extracted.matchedCurrentUser)
        assertEquals("B99999", extracted.sourceLegajo)
        assertEquals("B00001", extracted.shifts.first().employeeLegajo)
    }

    @Test
    fun decodeInvalidJson_returnsFailureWithoutCrashing() {
        val result = ScheduleJsonCodec.decodeDocument("{ esto no es un json valido }")
        assertTrue(result.isFailure)
    }

    @Test
    fun decodeForeignJson_returnsFailure() {
        val result = ScheduleJsonCodec.decodeDocument("""{"app": "OtraApp", "employees": []}""")
        assertTrue(result.isFailure)
    }

    @Test
    fun encodeAndExtractTeamSchedule_preservesAllEmployeesAndShifts() {
        val emp1 = EmployeeProfile(legajo = "b00001", fullName = "perez, juan", storeName = "19 - BK Demo")
        val emp2 = EmployeeProfile(legajo = "b00002", fullName = "gomez, ana", storeName = "19 - BK Demo")
        val date = LocalDate.of(2026, 12, 2)

        val jsonText = ScheduleJsonCodec.encodeTeamSchedule(
            employeesWithShifts = listOf(
                emp1 to listOf(
                    WorkShift(date, "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0))
                ),
                emp2 to listOf(
                    WorkShift(date, "B00002", ShiftStatus.OFF)
                )
            ),
            storeName = "19 - BK Demo"
        )

        val doc = ScheduleJsonCodec.decodeDocument(jsonText).getOrThrow()
        val team = ScheduleJsonCodec.extractAllTeamSchedules(doc).getOrThrow()

        assertEquals(2, team.employees.size)
        assertEquals("PEREZ, JUAN", team.employees[0].fullName)
        assertEquals("GOMEZ, ANA", team.employees[1].fullName)
        assertEquals(2, team.shifts.size)
        assertEquals(ShiftStatus.OFF, team.shifts[1].status)
    }

    @Test
    fun encodeAndExtractTeamSchedule_preservesDisplayOrderAndDailyMetas() {
        val date = LocalDate.of(2026, 12, 4)
        val emp = EmployeeProfile(legajo = "B00001", fullName = "PEREZ, JUAN", storeName = "19 - BK Demo")
        val shift = WorkShift(
            date = date,
            employeeLegajo = "B00001",
            status = ShiftStatus.WORKING,
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(16, 0),
            scheduleVersion = 2,
            displayOrder = 3
        )
        val meta = DailyScheduleMeta(
            date = date,
            storeName = "19 - BK Demo",
            scheduleVersion = 2,
            imageFilePath = "/ruta/privada/que/no/debe/exportarse.jpg",
            expectedAssignments = 14,
            expectedTotalHours = 92
        )

        val jsonText = ScheduleJsonCodec.encodeTeamSchedule(
            employeesWithShifts = listOf(emp to listOf(shift)),
            storeName = "19 - BK Demo",
            dailyMetas = listOf(meta),
            photoEntryNamesByDate = mapOf(date to "photos/2026-12-04.jpg")
        )

        // Nunca deben filtrarse rutas privadas del teléfono en el JSON exportado
        assertFalse(jsonText.contains("/ruta/privada/"))
        assertTrue(jsonText.contains("photos/2026-12-04.jpg"))

        val doc = ScheduleJsonCodec.decodeDocument(jsonText).getOrThrow()
        assertEquals(2, doc.schemaVersion)
        assertEquals(1, doc.dailyMetas.size)
        assertEquals("photos/2026-12-04.jpg", doc.dailyMetas.first().photoEntryName)

        val team = ScheduleJsonCodec.extractAllTeamSchedules(doc).getOrThrow()
        assertEquals(3, team.shifts.first().displayOrder)
        assertEquals(1, team.dailyMetas.size)
        assertEquals(14, team.dailyMetas.first().expectedAssignments)
        assertEquals(92, team.dailyMetas.first().expectedTotalHours)
    }

    @Test
    fun decodeLegacyV1JsonWithoutNewFields_keepsBackwardCompatibility() {
        val v1Json = """
            {
              "schemaVersion": 1,
              "app": "GraficasBK",
              "exportedAtIso": "2026-12-01T08:00:00",
              "storeName": "19 - BK Demo",
              "employees": [
                {
                  "legajo": "B00001",
                  "fullName": "PEREZ, JUAN",
                  "totalMinutes": 300,
                  "totalFormatted": "5h",
                  "workedDays": 1,
                  "offDays": 0,
                  "shifts": [
                    { "dateIso": "2026-12-01", "status": "WORKING", "startTime": "08:00", "endTime": "13:00" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val doc = ScheduleJsonCodec.decodeDocument(v1Json).getOrThrow()
        val team = ScheduleJsonCodec.extractAllTeamSchedules(doc).getOrThrow()

        assertEquals(1, doc.schemaVersion)
        assertTrue(team.dailyMetas.isEmpty())
        assertEquals(1, team.shifts.size)
        assertEquals(null, team.shifts.first().displayOrder)
    }


}