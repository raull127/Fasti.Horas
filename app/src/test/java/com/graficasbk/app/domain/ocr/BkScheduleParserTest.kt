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

    @Test
    fun parse_excelCaptureWithTruncatedHeadersAndCoverStore_matchesLocalChecksum() {
        val lines = listOf(
            token("Tienda: 19 - Local Centro", left = 20, top = 20),
            token("Fecha de Gráfica: DOMINGO 20/12/2026", left = 20, top = 55),
            token("Cantidad Asignac 2", left = 680, top = 55),
            token("Versión: 2", left = 20, top = 90),
            token("Cantidad Horas A 11", left = 680, top = 90),

            token("Legajo", left = 20, top = 140),
            token("Nombre y Apellido", left = 150, top = 140),
            token("Trabaja", left = 440, top = 140),
            token("Entrada", left = 540, top = 140),
            token("Salida", left = 640, top = 140),
            token("Tienda", left = 750, top = 140),
            token("Firma", left = 960, top = 140),

            // 2 empleados del local propio (5h + 6h = 11h)
            token("B00001", left = 20, top = 190),
            token("PEREZ, JUAN", left = 150, top = 190),
            token("Si", left = 440, top = 190),
            token("10:00", left = 540, top = 190),
            token("15:00", left = 640, top = 190),

            token("B00002", left = 20, top = 240),
            token("GOMEZ, ANA", left = 150, top = 240),
            token("Si", left = 440, top = 240),
            token("18:00", left = 540, top = 240),
            token("00:00", left = 640, top = 240),

            // 2 empleados cubriendo otra tienda (no suman en Checksum del local propio)
            token("B00003", left = 20, top = 310),
            token("DIAZ, LAURA", left = 150, top = 310),
            token("Si", left = 440, top = 310),
            token("10:00", left = 540, top = 310),
            token("17:00", left = 640, top = 310),
            token("35 - Local Sur", left = 750, top = 310),

            token("19085", left = 20, top = 360),
            token("SOSA, DIEGO", left = 150, top = 360),
            token("Si", left = 440, top = 360),
            token("12:00", left = 540, top = 360),
            token("20:00", left = 640, top = 360),
            token("35 - Local Sur", left = 750, top = 360),

            // Franco y Licencia
            token("B00005", left = 20, top = 430),
            token("RUIZ, SOFIA", left = 150, top = 430),
            token("Off", left = 440, top = 430),

            token("B00006", left = 20, top = 480),
            token("FERREYRA, ANA", left = 150, top = 480),
            token("ADPyN 2.0 - L", left = 440, top = 480)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2026, 12, 20), result.detectedDate)
        assertEquals(2, result.expectedAssignments)
        assertEquals(11.0, result.expectedTotalHours!!, 0.01)
        assertEquals(6, result.rows.size)
        assertEquals(2, result.parsedWorkingCount)
        assertEquals(2, result.parsedCoverStoreCount)
        assertEquals(2, result.parsedOffCount)
        assertEquals(11 * 60L, result.parsedTotalMinutes)
        assertFalse(result.hasChecksumMismatch)
        assertTrue(result.warnings.isEmpty())

        val coverRow = result.rows.first { it.legajo == "B00003" }
        assertTrue(coverRow.isCoveringOtherStore)
        assertEquals("35 - Local Sur", coverRow.coverStore)

        val licenseRow = result.rows.first { it.legajo == "B00006" }
        assertEquals(ShiftStatus.OFF, licenseRow.status)
        assertEquals("FERREYRA, ANA", licenseRow.fullName)
    }

    @Test
    fun parse_recognizesLicensesSingleInitialGluedStatusAndIgnoresObjetivoBox() {
        val lines = listOf(
            token("Tienda: 19 - Local Centro", left = 20, top = 20),
            token("Fecha de Gráfica: MARTES 10/11/2026", left = 20, top = 55),
            token("Legajo", left = 20, top = 110),
            token("Nombre y Apellido", left = 150, top = 110),
            token("Trabaja", left = 440, top = 110),
            token("Entrada", left = 540, top = 110),
            token("Salida", left = 640, top = 110),
            token("Tienda", left = 750, top = 110),
            token("Firma", left = 940, top = 110),

            // Inicial de 1 letra pegada a Si
            token("B00010", left = 20, top = 160),
            token("VARGAS, MARIA MSi", left = 150, top = 160),
            token("10:00", left = 540, top = 160),
            token("15:00", left = 640, top = 160),

            // Borde vertical pegado entre inicial y Si
            token("B00011", left = 20, top = 210),
            token("MENDEZ, LUCAS J|Si", left = 150, top = 210),
            token("14:00", left = 540, top = 210),
            token("20:00", left = 640, top = 210),

            // Off con recuadro OBJETIVO al costado derecho (no debe tomarse como tienda)
            token("B00012", left = 20, top = 260),
            token("LOPEZ, MARTIN", left = 150, top = 260),
            token("Off", left = 440, top = 260),
            token("OBJETIVO: 15 GOOGLE", left = 755, top = 260),

            // Licencia por vacaciones
            token("B00013", left = 20, top = 310),
            token("VALL, CAROLINA", left = 150, top = 310),
            token("Licencia por Va", left = 440, top = 310)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(4, result.rows.size)
        assertEquals("VARGAS, MARIA M", result.rows[0].fullName)
        assertEquals(ShiftStatus.WORKING, result.rows[0].status)
        assertEquals("MENDEZ, LUCAS J", result.rows[1].fullName)
        assertEquals(ShiftStatus.WORKING, result.rows[1].status)
        assertNull(result.rows[2].coverStore)
        assertEquals(ShiftStatus.OFF, result.rows[3].status)
        assertEquals("VALL, CAROLINA", result.rows[3].fullName)
    }

    @Test
    fun parse_rescuesBorderGluedEndTimeAndShiftedOrphanExitTime() {
        val lines = listOf(
            token("Fecha de Gráfica: MIERCOLES 02/12/2026", left = 20, top = 20),
            token("Cantidad Asignaci 2", left = 640, top = 20),
            token("Cantidad Horas As 10", left = 640, top = 55),

            token("Legajo", left = 20, top = 110),
            token("Nombre y Apellido", left = 150, top = 110),
            token("Trabaja", left = 440, top = 110),
            token("Entrada", left = 540, top = 110),
            token("Salida", left = 680, top = 110),

            // Fila 1: borde vertical leído como 'l' pegado a 03:00
            token("B00020", left = 20, top = 160),
            token("PEREZ, JUAN", left = 150, top = 160),
            token("Si", left = 440, top = 160),
            token("22:00", left = 540, top = 160),
            token("l03:00", left = 680, top = 160),

            // Fila 2: última fila WORKING con salida 03:00 desplazada 32px abajo por curvatura del papel
            token("B00021", left = 20, top = 240),
            token("GOMEZ, ANA", left = 150, top = 240),
            token("Si", left = 440, top = 240),
            token("22:00", left = 540, top = 240),
            token("03:00", left = 682, top = 272)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(2, result.rows.size)
        assertEquals(LocalTime.of(3, 0), result.rows[0].endTime)
        assertEquals(LocalTime.of(3, 0), result.rows[1].endTime)
        assertFalse(result.rows[1].needsAttention)
        assertFalse(result.hasChecksumMismatch)
    }

    @Test
    fun isDifferentStore_comparesStoreCodesAndNamesCorrectly() {
        assertTrue(BkScheduleParser.isDifferentStore("35 - Local Sur", "19 - Local Centro"))
        assertFalse(BkScheduleParser.isDifferentStore("19 - Local Centro", "19 - Local Centro"))
        assertFalse(BkScheduleParser.isDifferentStore("19 - Loca1 Centro", "19 - Local Centro"))
        assertFalse(BkScheduleParser.isDifferentStore(null, "19 - Local Centro"))
    }

    @Test
    fun parse_handlesDoubleSlashDateSingleSStatusAndDefensiveOcrArtifacts() {
        val lines = listOf(
            token("Tienda: 19 - Local Centro", left = 20, top = 20),
            token("Fecha de Gráfica: MIERCOLES 09/12//2026", left = 20, top = 55),
            token("Legajo", left = 20, top = 110),
            token("Nombre y Apellido", left = 150, top = 110),
            token("Trabaja", left = 440, top = 110),
            token("Entrada", left = 540, top = 110),
            token("Salida", left = 640, top = 110),
            token("Tienda", left = 750, top = 110),
            token("Firma", left = 960, top = 110),

            // "Si" leído como "S" suelta antes de las 2 horas + hora partida en 2 tokens
            token("B00030", left = 20, top = 160),
            token("PEREZ, JUAN", left = 150, top = 160),
            token("S", left = 440, top = 160),
            token("06:", left = 540, top = 160),
            token("00", left = 576, top = 160),
            token("11:00I", left = 640, top = 160),

            // L7:00 -> 17:00 y 29:00 -> 19:00
            token("B00031", left = 20, top = 210),
            token("GOMEZ, ANA", left = 150, top = 210),
            token("Si", left = 440, top = 210),
            token("12:00", left = 540, top = 210),
            token("L7:00", left = 640, top = 210),

            token("B00032", left = 20, top = 260),
            token("LOPEZ, CARLOS", left = 150, top = 260),
            token("Sl", left = 440, top = 260),
            token("12:00", left = 540, top = 260),
            token("29:00", left = 640, top = 260),

            // 21n0 -> 21:00 y J00:00 -> 00:00
            token("l19085", left = 20, top = 310),
            token("MENDEZ, LUCAS", left = 150, top = 310),
            token("Si", left = 440, top = 310),
            token("21n0", left = 540, top = 310),
            token("J00:00", left = 640, top = 310),

            // Tienda con "I" pegada al código numérico
            token("B00033", left = 20, top = 360),
            token("DIAZ, LAURA", left = 150, top = 360),
            token("Si", left = 440, top = 360),
            token("00:00", left = 540, top = 360),
            token("05:00", left = 640, top = 360),
            token("I37- Local Norte", left = 750, top = 360),

            // "Oft" -> OFF y "Maternidad" -> OFF
            token("B00034", left = 20, top = 410),
            token("SOSA, DIEGO", left = 150, top = 410),
            token("Oft", left = 440, top = 410),

            token("B00035", left = 20, top = 460),
            token("RUIZ, SOFIA", left = 150, top = 460),
            token("Maternidad", left = 440, top = 460)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2026, 12, 9), result.detectedDate)
        assertEquals(7, result.rows.size)
        assertEquals("PEREZ, JUAN", result.rows[0].fullName)
        assertEquals(LocalTime.of(6, 0), result.rows[0].startTime)
        assertEquals(LocalTime.of(11, 0), result.rows[0].endTime)
        assertEquals(LocalTime.of(17, 0), result.rows[1].endTime)
        assertEquals(LocalTime.of(19, 0), result.rows[2].endTime)
        assertEquals("19085", result.rows[3].legajo)
        assertEquals(LocalTime.of(21, 0), result.rows[3].startTime)
        assertEquals(LocalTime.of(0, 0), result.rows[3].endTime)
        assertEquals("37 - Local Norte", result.rows[4].coverStore)
        assertEquals(ShiftStatus.OFF, result.rows[5].status)
        assertEquals(ShiftStatus.OFF, result.rows[6].status)
        assertEquals("RUIZ, SOFIA", result.rows[6].fullName)
    }


    @Test
    fun parse_repairsTruncatedElevenOClockReadAsOneOClock_matchesPaperChecksum() {
        val lines = listOf(
            token("Tienda: 19 - Local Centro", left = 20, top = 20),
            token("Fecha de Gráfica: LUNES 21/12/2026", left = 20, top = 55),
            token("Cantidad Asignac 6", left = 640, top = 55),
            token("Cantidad Horas A 38", left = 640, top = 90),

            token("Legajo", left = 20, top = 140),
            token("Nombre y Apellido", left = 150, top = 140),
            token("Trabaja", left = 440, top = 140),
            token("Entrada", left = 540, top = 140),
            token("Salida", left = 640, top = 140),

            // 8h
            token("B00040", left = 20, top = 190),
            token("PEREZ, JUAN", left = 150, top = 190),
            token("Si", left = 440, top = 190),
            token("06:00", left = 540, top = 190),
            token("14:00", left = 640, top = 190),

            // 11:00 leído como 1:00 (debe rescatarse a 06:00 - 11:00 = 5h)
            token("B00041", left = 20, top = 230),
            token("GOMEZ, ANA", left = 150, top = 230),
            token("Si", left = 440, top = 230),
            token("06:00", left = 540, top = 230),
            token("1:00", left = 640, top = 230),

            // 5h
            token("B00042", left = 20, top = 270),
            token("LOPEZ, CARLOS", left = 150, top = 270),
            token("Si", left = 440, top = 270),
            token("07:00", left = 540, top = 270),
            token("12:00", left = 640, top = 270),

            // 7h
            token("B00043", left = 20, top = 310),
            token("DIAZ, LAURA", left = 150, top = 310),
            token("Si", left = 440, top = 310),
            token("09:00", left = 540, top = 310),
            token("16:00", left = 640, top = 310),

            // 11:00 leído como 01:00 (debe rescatarse a 11:00 - 19:00 = 8h)
            token("B00044", left = 20, top = 350),
            token("SOSA, DIEGO", left = 150, top = 350),
            token("Si", left = 440, top = 350),
            token("01:00", left = 540, top = 350),
            token("19:00", left = 640, top = 350),

            // 5h
            token("B00045", left = 20, top = 390),
            token("RUIZ, SOFIA", left = 150, top = 390),
            token("Si", left = 440, top = 390),
            token("12:00", left = 540, top = 390),
            token("17:00", left = 640, top = 390)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(6, result.rows.size)
        assertEquals(LocalTime.of(6, 0), result.rows[1].startTime)
        assertEquals(LocalTime.of(11, 0), result.rows[1].endTime)
        assertEquals(LocalTime.of(11, 0), result.rows[4].startTime)
        assertEquals(LocalTime.of(19, 0), result.rows[4].endTime)
        assertEquals(38 * 60L, result.parsedTotalMinutes)
        assertFalse(result.hasChecksumMismatch)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun parse_doesNotAlterValidNightShiftsEndingAtOneOrLongTwelveHourShifts() {
        val lines = listOf(
            token("Fecha de Gráfica: MARTES 22/12/2026", left = 20, top = 20),
            token("Legajo Nombre Trabaja Entrada Salida", left = 20, top = 70),
            token("B00050 PEREZ, JUAN Si 08:00 20:00", left = 20, top = 120),
            token("B00051 GOMEZ, ANA Si 20:00 01:00", left = 20, top = 170)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(2, result.rows.size)
        assertEquals(LocalTime.of(8, 0), result.rows[0].startTime)
        assertEquals(LocalTime.of(20, 0), result.rows[0].endTime)
        assertEquals(LocalTime.of(20, 0), result.rows[1].startTime)
        assertEquals(LocalTime.of(1, 0), result.rows[1].endTime)
    }




    @Test
    fun parse_recoversTruncatedDayUsingWeekdayAndPrioritizesAssignedTimesOverOff() {
        val lines = listOf(
            token("Tienda: 19 - Local Centro", left = 20, top = 20),
            // "21/12/2026" con el "1" leído como "/" -> debe rescatar 21/12/2026 porque es LUNES
            token("Fecha de Gráfica: LUNES 2//12/2026", left = 20, top = 55),

            token("Legajo", left = 20, top = 110),
            token("Nombre y Apellido", left = 150, top = 110),
            token("Trabaja", left = 440, top = 110),
            token("Entrada", left = 540, top = 110),
            token("Salida", left = 640, top = 110),
            token("Tienda", left = 750, top = 110),
            token("Firma", left = 960, top = 110),

            // Papel dice "Off" pero tiene 12:00 - 19:30 y cubre otra tienda -> debe priorizar horario asignado
            token("B00060", left = 20, top = 160),
            token("PEREZ, MARIA", left = 150, top = 160),
            token("Off", left = 440, top = 160),
            token("12:00", left = 540, top = 160),
            token("19:30", left = 640, top = 160),
            token("35 - Local Sur", left = 750, top = 160)
        )

        val result = BkScheduleParser.parse(lines)

        assertEquals(LocalDate.of(2026, 12, 21), result.detectedDate)
        assertEquals(1, result.rows.size)
        assertEquals(ShiftStatus.WORKING, result.rows[0].status)
        assertEquals(LocalTime.of(12, 0), result.rows[0].startTime)
        assertEquals(LocalTime.of(19, 30), result.rows[0].endTime)
        assertEquals("35 - Local Sur", result.rows[0].coverStore)
    }


}