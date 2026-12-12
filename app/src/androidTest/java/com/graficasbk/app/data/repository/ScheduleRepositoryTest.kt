package com.graficasbk.app.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.graficasbk.app.data.local.AppDatabase
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import com.graficasbk.app.domain.model.DailyScheduleMeta

@RunWith(AndroidJUnit4::class)
class ScheduleRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: ScheduleRepository

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = ScheduleRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun saveAndReadCurrentUser_normalizesLegajoToUppercase() = runBlocking {
        repository.saveCurrentUser(
            EmployeeProfile(
                legajo = " b00001 ",
                fullName = "PEREZ, JUAN",
                storeName = "19 - BK Demo"
            )
        )

        val saved = repository.getCurrentUser()
        assertNotNull(saved)
        assertEquals("B00001", saved?.legajo)
        assertEquals("PEREZ, JUAN", saved?.fullName)
        assertEquals("19 - BK Demo", saved?.storeName)
    }

    @Test
    fun saveAndEditShift_updatesWithoutDuplicatesAndLogsHistory() = runBlocking {
        val date = LocalDate.of(2026, 12, 2)

        // 1. Cargamos turno inicial (09:00 a 16:00)
        repository.saveShift(
            WorkShift(
                date = date,
                employeeLegajo = "B00001",
                status = ShiftStatus.WORKING,
                startTime = LocalTime.of(9, 0),
                endTime = LocalTime.of(16, 0)
            )
        )

        // 2. Modificamos el mismo día a turno nocturno (20:00 a 03:00)
        repository.saveShift(
            WorkShift(
                date = date,
                employeeLegajo = "B00001",
                status = ShiftStatus.WORKING,
                startTime = LocalTime.of(20, 0),
                endTime = LocalTime.of(3, 0)
            )
        )

        // Debe haber solo 1 turno guardado (actualizado, no duplicado)
        val shifts = repository.observeShiftsForEmployee("B00001").first()
        assertEquals(1, shifts.size)
        assertEquals(LocalTime.of(20, 0), shifts.first().startTime)
        assertEquals(LocalTime.of(3, 0), shifts.first().endTime)

        // Debe haber 2 registros en el historial (el más reciente primero)
        val logs = repository.observeModificationLogs().first()
        assertEquals(2, logs.size)
        assertEquals("09:00 - 16:00 (7h)", logs[0].previousSummary)
        assertEquals("20:00 - 03:00 (7h)", logs[0].newSummary)
        assertEquals("Sin datos", logs[1].previousSummary)
        assertEquals("09:00 - 16:00 (7h)", logs[1].newSummary)
    }

    @Test
    fun savingIdenticalShift_doesNotCreateDuplicateHistoryLog() = runBlocking {
        val shift = WorkShift(
            date = LocalDate.of(2026, 12, 3),
            employeeLegajo = "B00001",
            status = ShiftStatus.WORKING,
            startTime = LocalTime.of(11, 0),
            endTime = LocalTime.of(16, 0)
        )

        repository.saveShift(shift)
        repository.saveShift(shift)

        val logs = repository.observeModificationLogs().first()
        assertEquals(1, logs.size)
    }

    @Test
    fun deleteShift_removesRecordAndLogsDeletion() = runBlocking {
        val date = LocalDate.of(2026, 12, 4)

        repository.saveShift(
            WorkShift(
                date = date,
                employeeLegajo = "B00001",
                status = ShiftStatus.OFF
            )
        )

        repository.deleteShift("B00001", date)

        assertNull(repository.getShift("B00001", date))
        val logs = repository.observeModificationLogs().first()
        assertEquals(2, logs.size)
        assertEquals("Off (Franco)", logs[0].previousSummary)
        assertEquals("Eliminado", logs[0].newSummary)
    }

    @Test
    fun saveTeamSchedule_preservesCurrentUserAndSavesMeta() = runBlocking {
        val date = LocalDate.of(2026, 12, 2)
        repository.saveCurrentUser(EmployeeProfile("B00001", "perez, juan", "19 - BK Demo"))

        val employees = listOf(
            EmployeeProfile("B00001", "perez, juan", isCurrentUser = false),
            EmployeeProfile("B00002", "gomez, ana", isCurrentUser = false)
        )
        val shifts = listOf(
            WorkShift(date, "B00001", ShiftStatus.WORKING, LocalTime.of(20, 0), LocalTime.of(3, 0)),
            WorkShift(date, "B00002", ShiftStatus.OFF)
        )
        val meta = DailyScheduleMeta(
            date = date,
            storeName = "19 - BK Demo",
            scheduleVersion = 1,
            imageFilePath = "/fake/schedule_2026-12-02.jpg",
            expectedAssignments = 1,
            expectedTotalHours = 7
        )

        repository.saveTeamSchedule(employees, shifts, meta)

        // El usuario actual sigue siendo B00001 y los nombres están en mayúsculas
        val currentUser = repository.getCurrentUser()
        assertEquals("B00001", currentUser?.legajo)
        assertEquals("PEREZ, JUAN", currentUser?.fullName)

        // La vista del equipo del día trae ambos compañeros
        val teamEntries = repository.observeTeamShiftsForDate(date).first()
        assertEquals(2, teamEntries.size)

        // Los metadatos y la ruta de la foto se guardaron correctamente
        val savedMeta = repository.getDailyMeta(date)
        assertNotNull(savedMeta)
        assertEquals("/fake/schedule_2026-12-02.jpg", savedMeta?.imageFilePath)

        // El historial personal solo registró el turno de B00001 (no el de B00002)
        val logs = repository.observeModificationLogs().first()
        assertEquals(1, logs.size)
        assertEquals("B00001", logs[0].employeeLegajo)
    }


    @Test
    fun saveTeamScheduleBatch_preservesExistingPhotoWhenNullAndUpdatesWhenProvided() = runBlocking {
        val day1 = LocalDate.of(2026, 12, 1)
        val day2 = LocalDate.of(2026, 12, 2)

        repository.saveCurrentUser(EmployeeProfile("B00001", "MI NOMBRE ELEGIDO", "19 - Mi Local"))
        repository.saveDailyMeta(
            DailyScheduleMeta(
                date = day1,
                storeName = "19 - Mi Local",
                scheduleVersion = 1,
                imageFilePath = "/local/foto_dia1.jpg"
            )
        )
        repository.saveDailyMeta(
            DailyScheduleMeta(
                date = day2,
                storeName = "19 - Mi Local",
                scheduleVersion = 1,
                imageFilePath = "/local/foto_vieja_dia2.jpg"
            )
        )

        val importedEmployees = listOf(
            EmployeeProfile("B00001", "OTRO NOMBRE DEL ZIP", storeName = "99 - Otro Local", isCurrentUser = false),
            EmployeeProfile("B00002", "GOMEZ, ANA", storeName = "99 - Otro Local", isCurrentUser = false)
        )
        val importedShifts = listOf(
            WorkShift(day1, "B00001", ShiftStatus.WORKING, LocalTime.of(9, 0), LocalTime.of(15, 0), displayOrder = 1),
            WorkShift(day2, "B00002", ShiftStatus.OFF, displayOrder = 2)
        )
        val importedMetas = listOf(
            DailyScheduleMeta(date = day1, storeName = "", scheduleVersion = 2, imageFilePath = null),
            DailyScheduleMeta(date = day2, storeName = "99 - Otro Local", scheduleVersion = 2, imageFilePath = "/imported/foto_nueva_dia2.jpg")
        )

        repository.saveTeamScheduleBatch(
            employees = importedEmployees,
            shifts = importedShifts,
            dailyMetas = importedMetas
        )

        // Prioridad del usuario registrado intacta
        val currentUser = repository.getCurrentUser()
        assertEquals("MI NOMBRE ELEGIDO", currentUser?.fullName)
        assertEquals("19 - Mi Local", currentUser?.storeName)

        // Día 1 conservó su foto local; Día 2 actualizó a la nueva foto importada
        val allMetas = repository.getAllDailyMetas()
        assertEquals(2, allMetas.size)
        assertEquals(day1, allMetas[0].date)
        assertEquals("/local/foto_dia1.jpg", allMetas[0].imageFilePath)
        assertEquals(day2, allMetas[1].date)
        assertEquals("/imported/foto_nueva_dia2.jpg", allMetas[1].imageFilePath)
    }

}