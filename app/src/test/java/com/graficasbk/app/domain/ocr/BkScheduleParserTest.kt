package com.graficasbk.app.domain.ocr

import com.graficasbk.app.domain.model.ShiftStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class BkScheduleParserTest {

    private fun token(text: String, left: Int, top: Int, height: Int = 24): OcrTextLine {
        return OcrTextLine(
            text = text,
            left = left,
            top = top,
            right = left + (text.length * 12),
            bottom = top + height
        )
    }

    @Test
    fun parse_fullPrintedScheduleWithSeparateColumns_matchesChecksumAndStopsAtEspecificas() {
        val lines = listOf(
            // Cabecera (izquierda + checksum a la derecha)
            token("Tienda: 19 - BK Ejemplo", left = 20, top = 20),
            token("Cantidad Asignaciones: 3", left = 600, top = 22),
            token("Fecha de Gráfica: MIERCOLES 02/12/2026", left = 20, top = 60),
            token("Cantidad Horas Asigr: 23", left = 600, top = 62),
            token("Fecha de Impresión: 01/12/2026 14:30", left = 20, top = 100),
            token("Versión: 2", left = 360, top = 100),

            // Encabezado de tabla
            token("Legajo", left = 20, top = 160),
            token("Nombre y Apellido", left = 140, top = 160),
            token("Trabaja", left = 460, top = 160),
            token("Entrada", left = 560, top = 160),
            token("Salida", left = 680, top = 160),

            // Fila 1: turno diurno 8h
            token("B00001", left = 20, top = 210),
            token("PEREZ, JUAN", left = 140, top = 212),
            token("Si", left = 465, top = 211),
            token("08:00", left = 560, top = 210),
            token("16:00", left = 680, top = 211),

            // Fila 2: turno diurno 8h
            token("73208", left = 20, top = 260),
            token("GOMEZ, ANA", left = 140, top = 260),
            token("Si", left = 465, top = 262),
            token("12:00", left = 560, top = 261),
            token("20:00", left = 680, top = 260),

            // Fila 3: turno nocturno 7h (20:00 -> 03:00)
            token("B00003", left = 20, top = 310),
            token("LOPEZ, CARLOS", left = 140, top = 311),
            token("Si", left = 465, top = 310),
            token("20:00", left = 560, top = 312),
            token("03:00", left = 680, top = 310),

            // Fila 4: Franco / Off
            token("B00004", left = 20, top = 360),
            token("DIAZ, LAURA", left = 140, top = 360),
            token("Off", left = 465, top = 361),

            // Recuadro inferior que debe ignorarse por completo
            token("ESPECIFICAS DE TURNO", left = 20, top = 430),
            token("B99999 IGNORAR, ESTO Si 10:00 18:00", left = 20, top = 480)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2026, 12, 2), result.detectedDate)
        assertEquals("19 - BK Ejemplo", result.storeName)
        assertEquals(2, result.scheduleVersion)
        assertEquals(3, result.expectedAssignments)
        assertEquals(23.0, result.expectedTotalHours!!, 0.01)

        assertEquals(4, result.rows.size)
        assertEquals(3, result.parsedWorkingCount)
        assertEquals(1, result.parsedOffCount)
        assertEquals(23 * 60L, result.parsedTotalMinutes)
        assertEquals(true, result.assignmentsMatch)
        assertEquals(true, result.hoursMatch)
        assertFalse(result.hasChecksumMismatch)
        assertTrue(result.warnings.isEmpty())

        // Verificar que B99999 (debajo de ESPECIFICAS) no fue incluido
        assertTrue(result.rows.none { it.legajo == "B99999" })

        val nightRow = result.rows.first { it.legajo == "B00003" }
        assertEquals(LocalTime.of(20, 0), nightRow.startTime)
        assertEquals(LocalTime.of(3, 0), nightRow.endTime)

        val offRow = result.rows.first { it.legajo == "B00004" }
        assertEquals(ShiftStatus.OFF, offRow.status)
        assertNull(offRow.startTime)
        assertNull(offRow.endTime)
    }

    @Test
    fun parse_fixesCommonOcrTyposInTimesAndStatus() {
        val lines = listOf(
            token("Fecha de Grafica: 15/01/2027", left = 20, top = 20),
            token("Legajo Nombre Trabaja Entrada Salida", left = 20, top = 70),
            token("B00010 RUIZ, SOFIA S1 O8.00 16;30", left = 20, top = 120),
            token("B00011 SOSA, DIEGO 0ff", left = 20, top = 170)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2027, 1, 15), result.detectedDate)
        assertEquals(2, result.rows.size)

        val first = result.rows[0]
        assertEquals("B00010", first.legajo)
        assertEquals("RUIZ, SOFIA", first.fullName)
        assertEquals(ShiftStatus.WORKING, first.status)
        assertEquals(LocalTime.of(8, 0), first.startTime)
        assertEquals(LocalTime.of(16, 30), first.endTime)

        val second = result.rows[1]
        assertEquals(ShiftStatus.OFF, second.status)
    }

    @Test
    fun parse_detectsChecksumMismatchAndGeneratesWarnings() {
        val lines = listOf(
            token("Fecha de Gráfica: 05/12/2026", left = 20, top = 20),
            token("Cantidad Asignaciones: 5", left = 500, top = 20),
            token("Cantidad Horas Asigr: 40", left = 500, top = 60),
            token("Legajo Nombre Trabaja Entrada Salida", left = 20, top = 110),
            token("B00001 PEREZ, JUAN Si 08:00 16:00", left = 20, top = 160)
        )

        val result = BkScheduleParser.parse(lines)

        assertTrue(result.hasChecksumMismatch)
        assertEquals(false, result.assignmentsMatch)
        assertEquals(false, result.hoursMatch)
        assertTrue(result.warnings.any { it.contains("Asignaciones") })
        assertTrue(result.warnings.any { it.contains("Horas totales") })
    }

    @Test
    fun parse_doesNotConfusePrintDateWithScheduleDate() {
        val lines = listOf(
            token("Fecha de Impresión: 01/12/2026 09:00", left = 20, top = 20),
            token("Fecha de Gráfica: JUEVES 03/12/2026", left = 20, top = 60),
            token("B00001 PEREZ, JUAN Si 09:00 17:00", left = 20, top = 130)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2026, 12, 3), result.detectedDate)
    }

    @Test
    fun parse_infersWorkingStatusWhenOcrSkipsSiWordButReadsBothTimes() {
        val lines = listOf(
            token("Fecha de Gráfica: 10/12/2026", left = 20, top = 20),
            token("B00022 TORRES, LUIS 14:00 22:00", left = 20, top = 90)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(1, result.rows.size)
        val row = result.rows.first()
        assertEquals(ShiftStatus.WORKING, row.status)
        assertEquals("TORRES, LUIS", row.fullName)
        assertNotNull(row.startTime)
        assertEquals(LocalTime.of(14, 0), row.startTime)
        assertEquals(LocalTime.of(22, 0), row.endTime)
    }

    @Test
    fun parse_ignoresGraficaBasadaEnAndReadsTruncatedAssignmentsAndGluedStatus() {
        val lines = listOf(
            token("Horarios", left = 20, top = 20),
            token("Gráfica Basada En: 4/11/2026", left = 560, top = 20),
            token("Tienda: 19 - BK Ejemplo", left = 20, top = 80),
            token("Cantidad de Tickets: 784", left = 560, top = 80),
            token("Fecha de Gráfica: MIERCOLES 02/12/2026", left = 20, top = 110),
            token("Cantidad Excesos: 7", left = 560, top = 110),
            token("Fecha de Impresión: 28/11/26 05:25", left = 20, top = 140),
            token("Cantidad Asignacione 2", left = 560, top = 140),
            token("Versión: 1", left = 20, top = 170),
            token("Cantidad Horas Asigr 10", left = 560, top = 170),

            token("Legajo Nombre y Apellido Trabaja Entrada Salida", left = 20, top = 220),
            token("B00001 ROSSI,MARIA JERESi 06:00 11:00", left = 20, top = 260),
            token("B00002 HOFF,JUAN Si 11:00 16:00", left = 20, top = 300),
            token("19085 LOPEZ,CARLOS J(Off", left = 20, top = 340)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2026, 12, 2), result.detectedDate)
        assertEquals("19 - BK Ejemplo", result.storeName)
        assertEquals(2, result.expectedAssignments)
        assertEquals(10.0, result.expectedTotalHours!!, 0.01)
        assertFalse(result.hasChecksumMismatch)
        assertEquals(3, result.rows.size)
        assertEquals("ROSSI, MARIA JERE", result.rows[0].fullName)
        assertEquals(ShiftStatus.WORKING, result.rows[0].status)
        assertEquals("HOFF, JUAN", result.rows[1].fullName)
        assertEquals(ShiftStatus.OFF, result.rows[2].status)
    }

    @Test
    fun parse_deskewsTiltedPhotoAndIgnoresNotesInFirmaColumn() {
        // Simula una foto inclinada ~2.5° hacia arriba a la derecha (pendiente -0.045)
        fun tilted(text: String, left: Int, baseTop: Int): OcrTextLine {
            val deltaY = (-0.045 * left).toInt()
            return token(text, left = left, top = baseTop + deltaY, height = 22)
        }

        val lines = listOf(
            tilted("Fecha de Gráfica: VIERNES 11/12/2026", left = 20, baseTop = 80),
            tilted("Cantidad Asignacione 2", left = 700, baseTop = 110),
            tilted("Cantidad Horas Asigr 10", left = 700, baseTop = 140),

            tilted("Legajo", left = 20, baseTop = 200),
            tilted("Nombre y Apellido", left = 160, baseTop = 200),
            tilted("Trabaja", left = 460, baseTop = 200),
            tilted("Entrada", left = 560, baseTop = 200),
            tilted("Salida", left = 680, baseTop = 200),
            tilted("Tienda", left = 800, baseTop = 200),
            tilted("Firma", left = 920, baseTop = 200),

            // Dos filas nocturnas seguidas (sin deskew, el 03:00 de abajo se mezcla con la fila de arriba)
            tilted("B00001", left = 20, baseTop = 240),
            tilted("PEREZ, JUAN", left = 160, baseTop = 240),
            tilted("Si", left = 460, baseTop = 240),
            tilted("22:00", left = 560, baseTop = 240),
            tilted("03:00", left = 680, baseTop = 240),
            tilted("38", left = 930, baseTop = 240),

            tilted("116000", left = 20, baseTop = 280),
            tilted("GOMEZ, ANA", left = 160, baseTop = 280),
            tilted("Si", left = 460, baseTop = 280),
            tilted("22:00", left = 560, baseTop = 280),
            tilted("03:00", left = 680, baseTop = 280),

            tilted("B00003", left = 20, baseTop = 320),
            tilted("LOPEZ, LUIS", left = 160, baseTop = 320),
            tilted("Off", left = 460, baseTop = 320)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2026, 12, 11), result.detectedDate)
        assertEquals(3, result.rows.size)
        assertEquals(2, result.parsedWorkingCount)
        assertEquals(1, result.parsedOffCount)
        assertFalse(result.hasChecksumMismatch)

        val second = result.rows[1]
        assertEquals("116000", second.legajo)
        assertEquals(LocalTime.of(22, 0), second.startTime)
        assertEquals(LocalTime.of(3, 0), second.endTime)
    }



}