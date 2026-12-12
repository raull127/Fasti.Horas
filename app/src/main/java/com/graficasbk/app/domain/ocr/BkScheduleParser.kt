package com.graficasbk.app.domain.ocr

import com.graficasbk.app.domain.model.ShiftStatus
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

object BkScheduleParser {

    private val spanishLocale = Locale.forLanguageTag("es-AR")

    private val dateRegex = Regex("""\b([0-3OIl]?[0-9OIlSB])[/\-.]([0-1OIl]?[0-9OIlSB])[/\-.]([0-9OIlSB]{2,4})\b""")
    private val versionRegex = Regex("""VERSI[O0]N\s*:?\s*(\d{1,3})""", RegexOption.IGNORE_CASE)
    private val assignmentsRegex = Regex("""(?:CANTIDAD\s+)?ASIGNACION\w*\s*:?\s*(\d{1,3})""", RegexOption.IGNORE_CASE)
    private val hoursRegex = Regex("""(?:CANTIDAD\s+)?HORAS\s+ASIG\w*\s*:?\s*(\d+(?:[.,]\d+)?)""", RegexOption.IGNORE_CASE)
    private val storeRegex = Regex("""TIENDA\s*:?\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val scheduleDateSegmentRegex = Regex("""FECHA\s+DE\s+GRAF\w*\s*:?\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val gluedStatusRegex = Regex("""^(.{2,}?)(Si|Off|0ff)$""")

    private val forbiddenLegajoWords = setOf(
        "TIENDA", "FECHA", "VERSION", "LEGAJO", "NOMBRE", "APELLIDO",
        "TRABAJA", "ENTRADA", "SALIDA", "CANTIDAD", "ASIGNACIONES",
        "HORAS", "ESPECIFICAS", "TOTAL", "GRAFICA", "IMPRESION"
    )

    private data class VisualRow(
        val avgCenterY: Int,
        val tokens: List<OcrTextLine>
    ) {
        val text: String = tokens.joinToString(" ") { it.text.trim() }
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private data class TableColumnBounds(
        val legajoMaxLeft: Int? = null,
        val rightCutoffLeft: Int? = null
    )

    fun parse(lines: List<OcrTextLine>): ParsedScheduleResult {
        if (lines.isEmpty()) {
            return ParsedScheduleResult(
                detectedDate = null,
                storeName = "",
                scheduleVersion = 1,
                expectedAssignments = null,
                expectedTotalHours = null,
                rows = emptyList(),
                rawLineCount = 0,
                warnings = listOf("No se detectó texto en la imagen.")
            )
        }

        // 0. Enderezar coordenadas Y si la foto tiene inclinación diagonal
        val slope = estimateTableSlope(lines)
        val leveledLines = deskewLines(lines, slope)

        val visualRows = groupIntoVisualRows(leveledLines)

        var detectedDate: LocalDate? = null
        var fallbackHeaderDate: LocalDate? = null
        var storeName = ""
        var scheduleVersion = 1
        var expectedAssignments: Int? = null
        var expectedTotalHours: Double? = null

        val tableHeaderIndex = visualRows.indexOfFirst { isTableHeaderRow(it.text) }
        val headerLimit = if (tableHeaderIndex >= 0) tableHeaderIndex else visualRows.size.coerceAtMost(12)
        val columnBounds = if (tableHeaderIndex >= 0) {
            extractColumnBounds(visualRows[tableHeaderIndex])
        } else {
            TableColumnBounds()
        }

        // 1. Parsear cabecera (Fecha de Gráfica, Tienda, Versión, Checksums)
        for (index in 0 until headerLimit) {
            val rowText = visualRows[index].text
            val asciiUpper = stripAccents(rowText).uppercase(spanishLocale)

            if (storeName.isBlank()) {
                storeRegex.find(asciiUpper)?.let { match ->
                    val rawStore = rowText.substring(match.range.first)
                        .replace(Regex("""(?i)^tienda\s*:?\s*"""), "")
                        .replace(Regex("""(?i)\s+cantidad\s+.*$"""), "")
                        .replace(Regex("""(?i)\s+fecha\s+.*$"""), "")
                        .replace(Regex("""(?i)\s+ventas\s+.*$"""), "")
                        .trim()
                    if (rawStore.isNotBlank()) {
                        storeName = rawStore
                    }
                }
            }

            if (expectedAssignments == null) {
                assignmentsRegex.find(asciiUpper)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                    expectedAssignments = it
                }
            }

            if (expectedTotalHours == null) {
                hoursRegex.find(asciiUpper)?.groupValues?.getOrNull(1)
                    ?.replace(',', '.')
                    ?.toDoubleOrNull()
                    ?.let { expectedTotalHours = it }
            }

            if (versionRegex.containsMatchIn(asciiUpper)) {
                versionRegex.find(asciiUpper)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                    if (it > 0) scheduleVersion = it
                }
            }

            // Prioridad estricta: "Fecha de Gráfica:" (nunca "Gráfica Basada En:" ni "Fecha de Impresión:")
            val isBasedOnLine = asciiUpper.contains("BASADA")
            val isPrintDateLine = asciiUpper.contains("IMPRESION")
            val scheduleDateSegment = scheduleDateSegmentRegex.find(asciiUpper)?.groupValues?.getOrNull(1)

            if (detectedDate == null && scheduleDateSegment != null) {
                val cleanSegment = scheduleDateSegment
                    .substringBefore("BASADA")
                    .substringBefore("IMPRESION")
                detectedDate = extractDateFromText(cleanSegment)
                    ?: visualRows.getOrNull(index + 1)?.let { nextRow ->
                        val nextUpper = stripAccents(nextRow.text).uppercase(spanishLocale)
                        if (!nextUpper.contains("IMPRESION") && !nextUpper.contains("BASADA")) {
                            extractDateFromText(nextUpper)
                        } else {
                            null
                        }
                    }
            } else if (detectedDate == null &&
                asciiUpper.contains("FECHA") &&
                asciiUpper.contains("GRAF") &&
                !isPrintDateLine &&
                !isBasedOnLine
            ) {
                detectedDate = extractDateFromText(asciiUpper)
            } else if (fallbackHeaderDate == null && !isPrintDateLine && !isBasedOnLine) {
                fallbackHeaderDate = extractDateFromText(asciiUpper)
            }
        }

        val finalDate = detectedDate ?: fallbackHeaderDate

        // 2. Parsear filas de empleados hasta encontrar "ESPECIFICAS"
        val startRowIndex = if (tableHeaderIndex >= 0) tableHeaderIndex + 1 else 0
        val parsedRows = mutableListOf<ParsedScheduleRow>()
        val seenLegajos = mutableSetOf<String>()

        for (index in startRowIndex until visualRows.size) {
            val visualRow = visualRows[index]
            val asciiUpper = stripAccents(visualRow.text).uppercase(spanishLocale)

            if (asciiUpper.contains("ESPECIFICAS")) {
                break
            }
            if (isTableHeaderRow(visualRow.text)) {
                continue
            }

            // Descartar anotaciones en columnas Tienda / Firma (a la derecha de Salida)
            val relevantTokens = columnBounds.rightCutoffLeft?.let { cutoff ->
                visualRow.tokens.filter { it.left < cutoff }
            } ?: visualRow.tokens

            if (relevantTokens.isEmpty()) continue

            // Validar que el primer token esté en la columna izquierda de Legajo (si la conocemos)
            val maxLegajoLeft = columnBounds.legajoMaxLeft
            if (maxLegajoLeft != null && relevantTokens.first().left >= maxLegajoLeft) {
                continue
            }

            val rowText = relevantTokens.joinToString(" ") { it.text.trim() }
                .replace(Regex("""\s+"""), " ")
                .trim()

            val parsed = parseEmployeeRow(rowText) ?: continue
            if (seenLegajos.add(parsed.legajo)) {
                parsedRows.add(parsed)
            }
        }

        // 3. Construir advertencias claras para la pantalla de revisión
        val baseResult = ParsedScheduleResult(
            detectedDate = finalDate,
            storeName = storeName,
            scheduleVersion = scheduleVersion,
            expectedAssignments = expectedAssignments,
            expectedTotalHours = expectedTotalHours,
            rows = parsedRows,
            rawLineCount = lines.size
        )

        val warnings = buildList {
            if (finalDate == null) {
                add("No se detectó la Fecha de Gráfica automáticamente. Elegila antes de guardar.")
            }
            if (parsedRows.isEmpty()) {
                add("No se detectaron empleados en la tabla. Probá con una foto más nítida o agregalos manualmente.")
            }
            if (baseResult.assignmentsMatch == false) {
                add(
                    "Asignaciones distintas al papel: detectadas ${baseResult.parsedWorkingCount} vs ${expectedAssignments} esperadas."
                )
            }
            if (baseResult.hoursMatch == false) {
                val calcHours = String.format(Locale.US, "%.1f", baseResult.parsedTotalMinutes / 60.0)
                    .removeSuffix(".0")
                val expHours = String.format(Locale.US, "%.1f", expectedTotalHours ?: 0.0)
                    .removeSuffix(".0")
                add("Horas totales distintas al papel: calculadas ${calcHours}h vs ${expHours}h esperadas.")
            }
            val attentionCount = parsedRows.count { it.needsAttention }
            if (attentionCount > 0) {
                add("Hay $attentionCount fila(s) marcada(s) para revisar.")
            }
        }

        return baseResult.copy(warnings = warnings)
    }

    private fun estimateTableSlope(lines: List<OcrTextLine>): Double {
        val legajoAnchor = lines.firstOrNull { line ->
            val u = stripAccents(line.text).uppercase(spanishLocale).trim()
            u == "LEGAJO" || u.startsWith("LEGAJO ")
        } ?: return 0.0

        val headerKeywords = listOf("NOMBRE", "TRABAJA", "ENTRADA", "SALIDA", "FIRMA")
        val anchors = mutableListOf(legajoAnchor)

        for (keyword in headerKeywords) {
            val candidate = lines
                .filter { line ->
                    val u = stripAccents(line.text).uppercase(spanishLocale).trim()
                    u == keyword || u.startsWith("$keyword ")
                }
                .minByOrNull { abs(it.centerY - legajoAnchor.centerY) }

            if (candidate != null && abs(candidate.centerY - legajoAnchor.centerY) <= 240) {
                anchors.add(candidate)
            }
        }

        // También sumar "Tienda" solo si está a la altura del encabezado de tabla (no "Tienda: 19...")
        val tableTiendaAnchor = lines
            .filter { line ->
                val u = stripAccents(line.text).uppercase(spanishLocale).trim()
                u == "TIENDA"
            }
            .minByOrNull { abs(it.centerY - legajoAnchor.centerY) }
        if (tableTiendaAnchor != null && abs(tableTiendaAnchor.centerY - legajoAnchor.centerY) <= 240) {
            anchors.add(tableTiendaAnchor)
        }

        if (anchors.size < 2) return 0.0

        val slopes = mutableListOf<Double>()
        for (i in anchors.indices) {
            for (j in i + 1 until anchors.size) {
                val a = anchors[i]
                val b = anchors[j]
                val ax = (a.left + a.right) / 2.0
                val bx = (b.left + b.right) / 2.0
                val dx = bx - ax
                if (abs(dx) >= 150.0) {
                    val m = (b.centerY - a.centerY).toDouble() / dx
                    if (abs(m) <= 0.20) {
                        slopes.add(m)
                    }
                }
            }
        }

        if (slopes.isEmpty()) return 0.0
        slopes.sort()
        return slopes[slopes.size / 2]
    }

    private fun deskewLines(lines: List<OcrTextLine>, slope: Double): List<OcrTextLine> {
        if (abs(slope) < 0.001) return lines
        return lines.map { line ->
            val centerX = (line.left + line.right) / 2.0
            val deltaY = (slope * centerX).roundToInt()
            line.copy(
                top = line.top - deltaY,
                bottom = line.bottom - deltaY
            )
        }
    }

    private fun extractColumnBounds(headerRow: VisualRow): TableColumnBounds {
        // Solo extraer límites por columna cuando el encabezado vino separado en múltiples tokens
        if (headerRow.tokens.size < 2) return TableColumnBounds()

        val nombreToken = headerRow.tokens.firstOrNull {
            stripAccents(it.text).uppercase(spanishLocale).contains("NOMBRE")
        }
        val salidaToken = headerRow.tokens.firstOrNull {
            stripAccents(it.text).uppercase(spanishLocale).contains("SALIDA")
        }
        val rightColumnToken = headerRow.tokens
            .filter { token ->
                val u = stripAccents(token.text).uppercase(spanishLocale)
                val isRightCol = u.contains("TIENDA") || u.contains("FIRMA")
                isRightCol && (salidaToken == null || token.left > salidaToken.left)
            }
            .minByOrNull { it.left }

        val legajoMaxLeft = nombreToken?.left?.let { if (it > 30) it - 12 else null }
        val rightCutoffLeft = rightColumnToken?.left?.let { if (it > 100) it - 15 else null }

        return TableColumnBounds(
            legajoMaxLeft = legajoMaxLeft,
            rightCutoffLeft = rightCutoffLeft
        )
    }

    private fun groupIntoVisualRows(lines: List<OcrTextLine>): List<VisualRow> {
        val sortedByY = lines.sortedWith(compareBy<OcrTextLine> { it.centerY }.thenBy { it.left })
        val heights = sortedByY.map { it.height }.sorted()
        val medianHeight = heights[heights.size / 2]
        val yTolerance = max(10, (medianHeight * 0.55).roundToInt())

        val buckets = mutableListOf<MutableList<OcrTextLine>>()
        val bucketAvgY = mutableListOf<Double>()

        for (line in sortedByY) {
            val lastIndex = buckets.lastIndex
            if (lastIndex >= 0 && abs(line.centerY - bucketAvgY[lastIndex]) <= yTolerance) {
                val bucket = buckets[lastIndex]
                bucket.add(line)
                bucketAvgY[lastIndex] = bucket.map { it.centerY }.average()
            } else {
                buckets.add(mutableListOf(line))
                bucketAvgY.add(line.centerY.toDouble())
            }
        }

        return buckets.mapIndexed { idx, bucket ->
            VisualRow(
                avgCenterY = bucketAvgY[idx].roundToInt(),
                tokens = bucket.sortedBy { it.left }
            )
        }
    }

    private fun isTableHeaderRow(text: String): Boolean {
        val upper = stripAccents(text).uppercase(spanishLocale)
        var hits = 0
        if (upper.contains("LEGAJO")) hits++
        if (upper.contains("NOMBRE")) hits++
        if (upper.contains("TRABAJA")) hits++
        if (upper.contains("ENTRADA")) hits++
        if (upper.contains("SALIDA")) hits++
        return hits >= 2
    }

    internal fun extractDateFromText(text: String): LocalDate? {
        val match = dateRegex.find(text) ?: return null
        val day = fixOcrDigits(match.groupValues[1]).toIntOrNull() ?: return null
        val month = fixOcrDigits(match.groupValues[2]).toIntOrNull() ?: return null
        val rawYear = fixOcrDigits(match.groupValues[3]).toIntOrNull() ?: return null
        val year = if (rawYear < 100) 2000 + rawYear else rawYear
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    internal fun parseTimeToken(rawToken: String, allowFourDigits: Boolean = false): LocalTime? {
        val cleaned = rawToken.trim().trim('|', ',', ';', '.', '-')
        if (cleaned.isEmpty()) return null

        val sepMatch = Regex("""^([0-9OIlSB]{1,2})[:.;,]([0-5OIlS][0-9OIlSB])$""", RegexOption.IGNORE_CASE)
            .matchEntire(cleaned)
        if (sepMatch != null) {
            val hour = fixOcrDigits(sepMatch.groupValues[1]).toIntOrNull() ?: return null
            val minute = fixOcrDigits(sepMatch.groupValues[2]).toIntOrNull() ?: return null
            if (hour in 0..23 && minute in 0..59) {
                return LocalTime.of(hour, minute)
            }
        }

        if (allowFourDigits) {
            val digitsOnly = fixOcrDigits(cleaned)
            if (digitsOnly.length == 4 && digitsOnly.all { it.isDigit() }) {
                val hour = digitsOnly.substring(0, 2).toInt()
                val minute = digitsOnly.substring(2, 4).toInt()
                if (hour in 0..23 && minute in 0..59) {
                    return LocalTime.of(hour, minute)
                }
            }
        }

        return null
    }

    private fun parseEmployeeRow(rowText: String): ParsedScheduleRow? {
        val rawTokens = splitGluedStatusTokens(
            rowText.split(Regex("""\s+""")).filter { it.isNotBlank() }
        )
        if (rawTokens.size < 2) return null

        val legajoIndex = when {
            isLegajoCandidate(rawTokens[0]) -> 0
            rawTokens.size >= 3 && rawTokens[0].length <= 2 && isLegajoCandidate(rawTokens[1]) -> 1
            else -> return null
        }

        val legajo = normalizeLegajo(rawTokens[legajoIndex])
        val restTokens = rawTokens.drop(legajoIndex + 1)
        if (restTokens.isEmpty()) return null

        // Buscar horas desde la derecha
        val foundTimes = mutableListOf<Pair<Int, LocalTime>>()
        for (i in restTokens.indices.reversed()) {
            val parsedTime = parseTimeToken(
                restTokens[i],
                allowFourDigits = foundTimes.size < 2 && i >= restTokens.size - 2
            )
            if (parsedTime != null) {
                foundTimes.add(i to parsedTime)
                if (foundTimes.size == 2) break
            }
        }
        foundTimes.reverse()

        val firstTimeIndex = foundTimes.firstOrNull()?.first ?: restTokens.size

        // Buscar indicador Trabaja (Si / Off) antes de las horas (o al final si es Off)
        var statusIndex = -1
        var detectedStatus: ShiftStatus? = null
        val searchLimit = firstTimeIndex.coerceAtMost(restTokens.size)
        for (i in (searchLimit - 1) downTo 0) {
            val statusCandidate = parseStatusToken(restTokens[i])
            if (statusCandidate != null) {
                statusIndex = i
                detectedStatus = statusCandidate
                break
            }
        }

        if (detectedStatus == null && foundTimes.isEmpty()) {
            return null
        }

        val finalStatus = when {
            detectedStatus != null -> detectedStatus
            foundTimes.size >= 2 -> ShiftStatus.WORKING
            else -> ShiftStatus.OFF
        }

        val nameEndIndex = when {
            statusIndex >= 0 -> statusIndex
            firstTimeIndex < restTokens.size -> firstTimeIndex
            else -> restTokens.size
        }

        val rawName = restTokens.take(nameEndIndex)
            .joinToString(" ")
            .replace(Regex("""\s*,\s*"""), ", ")
            .replace(Regex("""^[|\-:.\s(]+|[|\-:.\s(]+$"""), "")
            .trim()
            .uppercase(spanishLocale)

        val finalName = rawName.ifBlank { legajo }

        var startTime: LocalTime? = null
        var endTime: LocalTime? = null
        var needsAttention = rawName.isBlank()
        var note: String? = if (rawName.isBlank()) "Verificar nombre" else null

        if (finalStatus == ShiftStatus.WORKING) {
            if (foundTimes.size >= 2) {
                startTime = foundTimes[0].second
                endTime = foundTimes[1].second
                if (startTime == endTime) {
                    needsAttention = true
                    note = "Entrada y salida iguales"
                }
            } else {
                startTime = foundTimes.firstOrNull()?.second
                needsAttention = true
                note = "Falta horario de entrada o salida"
            }
        }

        return ParsedScheduleRow(
            id = UUID.randomUUID().toString(),
            legajo = legajo,
            fullName = finalName,
            status = finalStatus,
            startTime = startTime,
            endTime = endTime,
            needsAttention = needsAttention,
            note = note
        )
    }

    private fun splitGluedStatusTokens(tokens: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (token in tokens) {
            val match = gluedStatusRegex.matchEntire(token)
            if (match != null) {
                val prefix = match.groupValues[1]
                val suffix = match.groupValues[2]
                if (prefix.any { it.isUpperCase() } && prefix == prefix.uppercase(spanishLocale)) {
                    result.add(prefix)
                    result.add(suffix)
                    continue
                }
            }
            result.add(token)
        }
        return result
    }

    private fun isLegajoCandidate(rawToken: String): Boolean {
        val cleaned = normalizeLegajo(rawToken)
        if (cleaned.length !in 4..9) return false
        if (cleaned in forbiddenLegajoWords) return false
        if (cleaned.any { !it.isLetterOrDigit() }) return false
        val digitCount = cleaned.count { it.isDigit() }
        if (digitCount < 3) return false
        return Regex("""^[A-Z]{0,2}\d{3,8}$""").matches(cleaned)
    }

    private fun normalizeLegajo(rawToken: String): String {
        return rawToken.trim()
            .trim('|', ':', '.', ',', '-', '_')
            .uppercase(spanishLocale)
    }

    private fun parseStatusToken(rawToken: String): ShiftStatus? {
        val cleaned = stripAccents(rawToken)
            .trim()
            .trim('|', ':', '.', ',', '-')
            .uppercase(spanishLocale)
        return when (cleaned) {
            "SI", "S1", "5I", "S!" -> ShiftStatus.WORKING
            "OFF", "0FF", "OFE", "NO", "FRANCO" -> ShiftStatus.OFF
            else -> null
        }
    }

    private fun fixOcrDigits(input: String): String {
        return input
            .replace('O', '0')
            .replace('o', '0')
            .replace('I', '1')
            .replace('l', '1')
            .replace('|', '1')
            .replace('S', '5')
            .replace('s', '5')
            .replace('B', '8')
    }

    private fun stripAccents(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
    }
}