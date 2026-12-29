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
import java.time.DayOfWeek

object BkScheduleParser {

    private val spanishLocale = Locale.forLanguageTag("es-AR")

    private val dateRegex = Regex(
        """\b([0-3OIlL]?[0-9OIlLSB|])\s*[/\-.]{1,2}\s*([0-1OIlL]?[0-9OIlLSB])\s*[/\-.]{1,2}\s*([0-9OIlLSB]{2,4})\b"""
    )
    private val versionRegex = Regex("""VERSI[O0]N\s*:?\s*([0-9OIlLSB]{1,3})""", RegexOption.IGNORE_CASE)
    private val assignmentsLabelRegex = Regex("""(?:CANTIDAD\s+ASIGN[A-Z]*|ASIGNACION[A-Z]*)""", RegexOption.IGNORE_CASE)
    private val assignmentsRegex = Regex(
        """(?:CANTIDAD\s+ASIGN[A-Z]*|ASIGNACION[A-Z]*)\s*:?\s*([0-9OIlLSB]{1,3})\b""",
        RegexOption.IGNORE_CASE
    )
    private val hoursLabelRegex = Regex("""(?:CANTIDAD\s+)?HORAS\s+A[A-Z]*""", RegexOption.IGNORE_CASE)
    private val hoursRegex = Regex(
        """(?:CANTIDAD\s+)?HORAS\s+A[A-Z]*\s*:?\s*([0-9OIlLSB]+(?:[.,][0-9OIlLSB]+)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val storeRegex = Regex("""TIENDA\s*:?\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val scheduleDateSegmentRegex = Regex(
        """FECHA\s+DE\s+(?:GRAF\w*|GR[A4]?[FTIL]IC\w*)\s*:?\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val gluedBorderStatusRegex = Regex("""^(.+?)[|/\\(\[]+(Si|SI|S1|Sl|Off|OFF|0ff|Oft|0ft|Ofl)$""")
    private val gluedCapsStatusRegex = Regex("""^([A-ZÑÁÉÍÓÚ,]+)(Si|Off|0ff|Oft|0ft|Ofl)$""")
    private val leadingStoreCodeRegex = Regex("""^(\d{1,4})\b""")

    private val forbiddenLegajoWords = setOf(
        "TIENDA", "FECHA", "VERSION", "LEGAJO", "NOMBRE", "APELLIDO",
        "TRABAJA", "ENTRADA", "SALIDA", "CANTIDAD", "ASIGNACIONES",
        "HORAS", "ESPECIFICAS", "TOTAL", "GRAFICA", "IMPRESION", "OBJETIVO"
    )

    private val offKeywordPrefixes = listOf(
        "LICENC", "LIC.", "ADPYN", "VACAC", "ENFERM", "AUSENT",
        "CARPET", "PERMIS", "SUSP", "FERIAD", "MEDIC", "ESTUDI",
        "MATER", "PATER", "DUELO", "EXAM", "MUDAN", "MATRIM",
        "COMPENS", "CERTIF", "REPOSO", "INJUST", "FALTA"
    )

    private val storeNoiseKeywords = listOf(
        "OBJETIVO", "GOOGLE", "EVALUA", "FIRMA", "ESPECIFICAS", "FINEPRINT"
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
        val salidaLeft: Int? = null,
        val tiendaLeft: Int? = null,
        val firmaLeft: Int? = null
    ) {
        val rightCutoffLeft: Int?
            get() = tiendaLeft ?: firmaLeft
    }

    private data class ParsedEmployeeCandidate(
        val row: ParsedScheduleRow,
        val startWasSingleDigit: Boolean = false,
        val endWasSingleDigit: Boolean = false
    )

    private data class ParsedRowWithY(
        val centerY: Int,
        val row: ParsedScheduleRow,
        val startWasSingleDigit: Boolean = false,
        val endWasSingleDigit: Boolean = false
    )

    private data class OrphanTimeCandidate(
        val centerY: Int,
        val left: Int,
        val time: LocalTime,
        val wasSingleDigit: Boolean = false
    )

    fun isDifferentStore(rowStore: String?, mainStore: String?): Boolean {
        val normRow = normalizeStoreForComparison(rowStore) ?: return false
        val normMain = normalizeStoreForComparison(mainStore) ?: return true
        if (normRow == normMain) return false

        val rowCode = leadingStoreCodeRegex.find(normRow)?.groupValues?.getOrNull(1)
        val mainCode = leadingStoreCodeRegex.find(normMain)?.groupValues?.getOrNull(1)
        if (rowCode != null && mainCode != null) {
            return rowCode != mainCode
        }

        if (normRow.contains(normMain) || normMain.contains(normRow)) {
            return false
        }
        return true
    }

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

        val heights = leveledLines.map { it.height }.sorted()
        val medianHeight = heights[heights.size / 2]
        val yTolerance = max(10, (medianHeight * 0.55).roundToInt())

        val visualRows = groupIntoVisualRows(leveledLines, yTolerance)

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
            val currentVisualRow = visualRows[index]
            val rowText = currentVisualRow.text
            val asciiUpper = stripAccents(rowText).uppercase(spanishLocale)

            if (storeName.isBlank()) {
                storeRegex.find(asciiUpper)?.let { match ->
                    val rawStore = rowText.substring(match.range.first)
                        .replace(Regex("""(?i)^tienda\s*:?\s*"""), "")
                        .replace(Regex("""(?i)\s+cantidad\s+.*$"""), "")
                        .replace(Regex("""(?i)\s+fecha\s+.*$"""), "")
                        .replace(Regex("""(?i)\s+ventas\s+.*$"""), "")
                        .replace(Regex("""(?i)\s+labor\s+.*$"""), "")
                        .trim()
                    if (rawStore.isNotBlank()) {
                        storeName = rawStore
                    }
                }
            }

            if (expectedAssignments == null) {
                expectedAssignments = assignmentsRegex.find(asciiUpper)?.groupValues?.getOrNull(1)
                    ?.let { fixOcrDigits(it).toIntOrNull() }
                    ?: findNearbyHeaderNumber(
                        visualRows = visualRows,
                        headerLimit = headerLimit,
                        labelRowIndex = index,
                        labelRegex = assignmentsLabelRegex,
                        maxVerticalDistance = max(18, (medianHeight * 1.5).roundToInt())
                    )?.toInt()
            }

            if (expectedTotalHours == null) {
                expectedTotalHours = hoursRegex.find(asciiUpper)?.groupValues?.getOrNull(1)
                    ?.replace(',', '.')
                    ?.let { fixOcrDigits(it).toDoubleOrNull() }
                    ?: findNearbyHeaderNumber(
                        visualRows = visualRows,
                        headerLimit = headerLimit,
                        labelRowIndex = index,
                        labelRegex = hoursLabelRegex,
                        maxVerticalDistance = max(18, (medianHeight * 1.5).roundToInt())
                    )
            }

            if (versionRegex.containsMatchIn(asciiUpper)) {
                versionRegex.find(asciiUpper)?.groupValues?.getOrNull(1)
                    ?.let { fixOcrDigits(it).toIntOrNull() }
                    ?.let { if (it > 0) scheduleVersion = it }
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

        // 2. Parsear filas de empleados hasta encontrar "ESPECIFICAS" o pie "FINEPRINT"
        val startRowIndex = if (tableHeaderIndex >= 0) tableHeaderIndex + 1 else 0
        val parsedWithY = mutableListOf<ParsedRowWithY>()
        val orphanTimes = mutableListOf<OrphanTimeCandidate>()
        val seenLegajos = mutableSetOf<String>()

        for (index in startRowIndex until visualRows.size) {
            val visualRow = visualRows[index]
            val asciiUpper = stripAccents(visualRow.text).uppercase(spanishLocale)

            if (asciiUpper.contains("ESPECIFICAS") || asciiUpper.contains("FINEPRINT")) {
                break
            }
            if (isTableHeaderRow(visualRow.text)) {
                continue
            }

            // Separar columnas principales (Legajo..Salida) y columna Tienda (descartando Firma)
            val mainTokens = columnBounds.rightCutoffLeft?.let { cutoff ->
                visualRow.tokens.filter { it.left < cutoff }
            } ?: visualRow.tokens

            val storeColumnTokens = columnBounds.tiendaLeft?.let { tiendaStart ->
                visualRow.tokens.filter { token ->
                    token.left >= tiendaStart &&
                            (columnBounds.firmaLeft == null || token.left < columnBounds.firmaLeft)
                }
            }.orEmpty()

            if (mainTokens.isEmpty()) continue

            // Si el primer token no está en la columna Legajo, chequear si es una hora de salida huérfana
            val maxLegajoLeft = columnBounds.legajoMaxLeft
            if (maxLegajoLeft != null && mainTokens.first().left >= maxLegajoLeft) {
                collectOrphanTimeIfAny(mainTokens, visualRow.avgCenterY, columnBounds)?.let {
                    orphanTimes.add(it)
                }
                continue
            }

            val rowText = mainTokens.joinToString(" ") { it.text.trim() }
                .replace(Regex("""\s+"""), " ")
                .trim()

            val parsedCandidate = parseEmployeeRow(rowText)
            if (parsedCandidate == null) {
                collectOrphanTimeIfAny(mainTokens, visualRow.avgCenterY, columnBounds)?.let {
                    orphanTimes.add(it)
                }
                continue
            }

            val parsedBase = parsedCandidate.row

            // Determinar si la fila cubre otra tienda (solo aplica a filas WORKING)
            val rawRowStore = if (storeColumnTokens.isNotEmpty()) {
                storeColumnTokens.joinToString(" ") { it.text.trim() }
                    .replace(Regex("""\s+"""), " ")
                    .trim()
            } else {
                parsedBase.coverStore
            }

            val cleanRowStore = if (parsedBase.status == ShiftStatus.WORKING) {
                cleanCoverStoreCandidate(rawRowStore)
            } else {
                null
            }

            val finalCoverStore = if (cleanRowStore != null && isDifferentStore(cleanRowStore, storeName)) {
                cleanRowStore
            } else {
                null
            }

            val finalRow = parsedBase.copy(coverStore = finalCoverStore)

            if (seenLegajos.add(finalRow.legajo)) {
                parsedWithY.add(
                    ParsedRowWithY(
                        centerY = visualRow.avgCenterY,
                        row = finalRow,
                        startWasSingleDigit = parsedCandidate.startWasSingleDigit,
                        endWasSingleDigit = parsedCandidate.endWasSingleDigit
                    )
                )
            }
        }

        // 2b. Rescatar horas de salida huérfanas (ej. última fila 22:00 - 03:00 levemente desplazada en Y)
        val rescuedEntries = rescueOrphanEndTimes(
            rowsWithY = parsedWithY,
            orphanTimes = orphanTimes,
            maxVerticalDistance = max(24, (medianHeight * 2.2).roundToInt())
        )

        // 2c. Reparar "11:00" (u otras horas 10..19) leídas como "1:00"/"01:00" cuando producen jornadas >= 13h
        val repairedRows = repairTruncatedLeadingOneHours(rescuedEntries)

        // 3. Construir advertencias claras para la pantalla de revisión
        val baseResult = ParsedScheduleResult(
            detectedDate = finalDate,
            storeName = storeName,
            scheduleVersion = scheduleVersion,
            expectedAssignments = expectedAssignments,
            expectedTotalHours = expectedTotalHours,
            rows = repairedRows,
            rawLineCount = lines.size
        )

        val warnings = buildList {
            if (finalDate == null) {
                add("No se detectó la Fecha de Gráfica automáticamente. Elegila antes de guardar.")
            }
            if (repairedRows.isEmpty()) {
                add("No se detectaron empleados en la tabla. Probá con una foto más nítida o agregalos manualmente.")
            }
            if (baseResult.assignmentsMatch == false) {
                add(
                    "Asignaciones distintas al papel: detectadas ${baseResult.parsedWorkingCount} vs $expectedAssignments esperadas."
                )
            }
            if (baseResult.hoursMatch == false) {
                val calcHours = String.format(Locale.US, "%.1f", baseResult.parsedTotalMinutes / 60.0)
                    .removeSuffix(".0")
                val expHours = String.format(Locale.US, "%.1f", expectedTotalHours ?: 0.0)
                    .removeSuffix(".0")
                add("Horas totales distintas al papel: calculadas ${calcHours}h vs ${expHours}h esperadas.")
            }
            val attentionCount = repairedRows.count { it.needsAttention }
            if (attentionCount > 0) {
                add("Hay $attentionCount fila(s) marcada(s) para revisar.")
            }
        }

        return baseResult.copy(warnings = warnings)
    }

    /**
     * Si la etiqueta de un total del encabezado ("Cantidad Asignac..." / "Cantidad Horas A...")
     * quedó separada de su número por una leve inclinación, busca el número suelto más cercano a su derecha.
     */
    private fun findNearbyHeaderNumber(
        visualRows: List<VisualRow>,
        headerLimit: Int,
        labelRowIndex: Int,
        labelRegex: Regex,
        maxVerticalDistance: Int
    ): Double? {
        val labelRow = visualRows[labelRowIndex]
        val labelToken = labelRow.tokens.firstOrNull { token ->
            val u = stripAccents(token.text).uppercase(spanishLocale)
            labelRegex.containsMatchIn(u)
        } ?: return null

        val candidateIndices = listOf(labelRowIndex - 1, labelRowIndex + 1)
            .filter { it in 0 until headerLimit }

        var bestValue: Double? = null
        var bestDy = Int.MAX_VALUE

        for (idx in candidateIndices) {
            val row = visualRows[idx]
            val dy = abs(row.avgCenterY - labelRow.avgCenterY)
            if (dy > maxVerticalDistance) continue

            // Solo considerar tokens numéricos puros a la derecha de la etiqueta (evita confundir con filas que tienen su propia etiqueta)
            val hasOwnRightLabel = row.tokens.any { token ->
                token.left >= labelToken.left - 30 &&
                        token.text.count { it.isLetter() } >= 4
            }
            if (hasOwnRightLabel) continue

            for (token in row.tokens) {
                if (token.left < labelToken.right - 20) continue
                val cleanNum = fixOcrDigits(token.text.trim().replace(',', '.'))
                val parsed = cleanNum.toDoubleOrNull() ?: continue
                if (parsed in 1.0..500.0 && dy < bestDy) {
                    bestDy = dy
                    bestValue = parsed
                }
            }
        }

        return bestValue
    }

    private fun collectOrphanTimeIfAny(
        tokens: List<OcrTextLine>,
        centerY: Int,
        columnBounds: TableColumnBounds
    ): OrphanTimeCandidate? {
        if (tokens.size != 1) return null
        val single = tokens.first()
        val parsedTime = parseTimeToken(single.text, allowFourDigits = false) ?: return null
        val minExpectedLeft = columnBounds.salidaLeft?.let { it - 45 }
        if (minExpectedLeft != null && single.left < minExpectedLeft) return null
        return OrphanTimeCandidate(
            centerY = centerY,
            left = single.left,
            time = parsedTime,
            wasSingleDigit = isSingleDigitHourToken(single.text)
        )
    }

    private fun rescueOrphanEndTimes(
        rowsWithY: List<ParsedRowWithY>,
        orphanTimes: List<OrphanTimeCandidate>,
        maxVerticalDistance: Int
    ): List<ParsedRowWithY> {
        if (orphanTimes.isEmpty()) return rowsWithY
        val usedOrphans = mutableSetOf<Int>()

        return rowsWithY.map { entry ->
            val row = entry.row
            if (row.status == ShiftStatus.WORKING && row.startTime != null && row.endTime == null) {
                val bestIndex = orphanTimes.indices
                    .filter { it !in usedOrphans }
                    .filter { abs(orphanTimes[it].centerY - entry.centerY) <= maxVerticalDistance }
                    .minByOrNull { abs(orphanTimes[it].centerY - entry.centerY) }

                if (bestIndex != null) {
                    usedOrphans.add(bestIndex)
                    val orphan = orphanTimes[bestIndex]
                    val sameTime = row.startTime == orphan.time
                    entry.copy(
                        row = row.copy(
                            endTime = orphan.time,
                            needsAttention = sameTime || row.fullName == row.legajo,
                            note = when {
                                sameTime -> "Entrada y salida iguales"
                                row.fullName == row.legajo -> "Verificar nombre"
                                else -> null
                            }
                        ),
                        endWasSingleDigit = orphan.wasSingleDigit
                    )
                } else {
                    entry
                }
            } else {
                entry
            }
        }
    }

    /**
     * En capturas Excel con bordes negros verticales, el primer "1" de "11:00" (o "10:00..19:00")
     * puede perderse o confundirse con "0", generando "1:00"/"01:00" y jornadas imposibles (>= 13h).
     * Nunca altera turnos nocturnos reales (ej. 20:00-01:00 = 5h) ni jornadas válidas <= 12h.
     */
    private fun repairTruncatedLeadingOneHours(
        entries: List<ParsedRowWithY>
    ): List<ParsedScheduleRow> {
        val rows = entries.map { it.row }.toMutableList()

        fun shiftDurationMinutes(start: LocalTime, end: LocalTime): Long {
            val s = start.hour * 60L + start.minute
            val e = end.hour * 60L + end.minute
            val diff = e - s
            return if (diff > 0L) diff else (24L * 60L) + diff
        }

        fun findNeighborStartMinutes(index: Int, step: Int): Int? {
            val targetIsCover = rows[index].isCoveringOtherStore
            var i = index + step
            while (i in rows.indices) {
                val r = rows[i]
                val s = r.startTime
                val e = r.endTime
                if (r.status == ShiftStatus.WORKING &&
                    r.isCoveringOtherStore == targetIsCover &&
                    s != null &&
                    e != null
                ) {
                    val dur = shiftDurationMinutes(s, e)
                    if (dur in 180L..720L && s.hour >= 5) {
                        return s.hour * 60 + s.minute
                    }
                }
                i += step
            }
            return null
        }

        for (i in rows.indices) {
            val row = rows[i]
            if (row.status != ShiftStatus.WORKING) continue
            val start = row.startTime ?: continue
            val end = row.endTime ?: continue

            val currentDuration = shiftDurationMinutes(start, end)
            if (currentDuration < 13L * 60L) continue

            val startSingle = entries[i].startWasSingleDigit
            val endSingle = entries[i].endWasSingleDigit

            val fixStartCandidate = if (start.hour in 0..9) {
                val newStart = start.plusHours(10)
                val newDur = shiftDurationMinutes(newStart, end)
                if (newDur in 240L..600L) newStart to end else null
            } else {
                null
            }

            val fixEndCandidate = if (end.hour in 0..9) {
                val newEnd = end.plusHours(10)
                val newDur = shiftDurationMinutes(start, newEnd)
                if (newDur in 240L..600L) start to newEnd else null
            } else {
                null
            }

            if (fixStartCandidate == null && fixEndCandidate == null) continue

            val chosen: Pair<LocalTime, LocalTime>? = when {
                fixStartCandidate != null && fixEndCandidate == null -> fixStartCandidate
                fixEndCandidate != null && fixStartCandidate == null -> fixEndCandidate
                else -> {
                    val prevStart = findNeighborStartMinutes(i, -1)
                    val nextStart = findNeighborStartMinutes(i, +1)

                    fun scoreCandidate(
                        candidateStart: LocalTime,
                        candidateEnd: LocalTime,
                        fixedWasStart: Boolean
                    ): Int {
                        var score = 0
                        if (fixedWasStart && startSingle && !endSingle) score += 100
                        if (!fixedWasStart && endSingle && !startSingle) score += 100

                        val sMin = candidateStart.hour * 60 + candidateStart.minute
                        val fitsPrev = prevStart == null || sMin >= prevStart - 60
                        val fitsNext = nextStart == null || sMin <= nextStart + 60
                        if (prevStart != null || nextStart != null) {
                            score += if (fitsPrev && fitsNext) 50 else -50
                        }

                        val originalFixedHour = if (fixedWasStart) start.hour else end.hour
                        if (originalFixedHour == 1) score += 20

                        val dur = shiftDurationMinutes(candidateStart, candidateEnd)
                        if (dur in 240L..480L) score += 10

                        return score
                    }

                    val startScore = scoreCandidate(
                        candidateStart = fixStartCandidate!!.first,
                        candidateEnd = fixStartCandidate.second,
                        fixedWasStart = true
                    )
                    val endScore = scoreCandidate(
                        candidateStart = fixEndCandidate!!.first,
                        candidateEnd = fixEndCandidate.second,
                        fixedWasStart = false
                    )
                    when {
                        startScore > endScore -> fixStartCandidate
                        endScore > startScore -> fixEndCandidate
                        else -> null
                    }
                }
            }

            if (chosen != null) {
                rows[i] = row.copy(
                    startTime = chosen.first,
                    endTime = chosen.second
                )
            }
        }

        return rows
    }

    private fun estimateTableSlope(lines: List<OcrTextLine>): Double {
        val legajoAnchor = lines.firstOrNull { line ->
            val u = stripAccents(line.text).uppercase(spanishLocale).trim().trim('|', '[', ']', '/')
            u == "LEGAJO" || u.startsWith("LEGAJO ")
        } ?: return 0.0

        val headerKeywords = listOf("NOMBRE", "TRABAJA", "ENTRADA", "SALIDA", "FIRMA")
        val anchors = mutableListOf(legajoAnchor)

        for (keyword in headerKeywords) {
            val candidate = lines
                .filter { line ->
                    val u = stripAccents(line.text).uppercase(spanishLocale).trim().trim('|', '[', ']', '/')
                    u == keyword || u.startsWith("$keyword ")
                }
                .minByOrNull { abs(it.centerY - legajoAnchor.centerY) }

            if (candidate != null && abs(candidate.centerY - legajoAnchor.centerY) <= 240) {
                anchors.add(candidate)
            }
        }

        val tableTiendaAnchor = lines
            .filter { line ->
                val u = stripAccents(line.text).uppercase(spanishLocale).trim().trim('|', '[', ']', '/')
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
        if (headerRow.tokens.size < 2) return TableColumnBounds()

        val nombreToken = headerRow.tokens.firstOrNull {
            stripAccents(it.text).uppercase(spanishLocale).contains("NOMBRE")
        }
        val salidaToken = headerRow.tokens.firstOrNull {
            stripAccents(it.text).uppercase(spanishLocale).contains("SALIDA")
        }
        val tiendaToken = headerRow.tokens.firstOrNull { token ->
            val u = stripAccents(token.text).uppercase(spanishLocale)
            u.contains("TIENDA") && (salidaToken == null || token.left > salidaToken.left)
        }
        val firmaToken = headerRow.tokens.firstOrNull { token ->
            val u = stripAccents(token.text).uppercase(spanishLocale)
            u.contains("FIRMA") && (salidaToken == null || token.left > salidaToken.left)
        }

        val legajoMaxLeft = nombreToken?.left?.let { if (it > 30) it - 12 else null }
        val tiendaLeft = tiendaToken?.left?.let { if (it > 100) it - 15 else null }
        val firmaLeft = firmaToken?.left?.let { if (it > 100) it - 15 else null }

        return TableColumnBounds(
            legajoMaxLeft = legajoMaxLeft,
            salidaLeft = salidaToken?.left,
            tiendaLeft = tiendaLeft,
            firmaLeft = firmaLeft
        )
    }

    private fun groupIntoVisualRows(lines: List<OcrTextLine>, yTolerance: Int): List<VisualRow> {
        val sortedByY = lines.sortedWith(compareBy<OcrTextLine> { it.centerY }.thenBy { it.left })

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
        val rawDayStr = fixOcrDigits(match.groupValues[1])
        val day = rawDayStr.toIntOrNull() ?: return null
        val month = fixOcrDigits(match.groupValues[2]).toIntOrNull() ?: return null
        val rawYear = fixOcrDigits(match.groupValues[3]).toIntOrNull() ?: return null
        val year = if (rawYear < 100) 2000 + rawYear else rawYear
        val initialDate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null

        // Si el día de la semana impreso (ej. "LUNES") no coincide con un día leído de 1 dígito ("2"),
        // rescatar el dígito perdido (ej. "21/12/2026" leído como "2//12/2026" o "2/12/2026")
        val expectedDow = extractExpectedDayOfWeek(text.substring(0, match.range.first))
        if (expectedDow != null && initialDate.dayOfWeek != expectedDow && rawDayStr.length == 1) {
            val candidateDays = listOf(
                day * 10 + 1,
                10 + day,
                20 + day,
                day * 10
            ).distinct()

            val matchingDates = candidateDays.mapNotNull { candidateDay ->
                runCatching { LocalDate.of(year, month, candidateDay) }
                    .getOrNull()
                    ?.takeIf { it.dayOfWeek == expectedDow }
            }
            if (matchingDates.size == 1) {
                return matchingDates.first()
            }
        }

        return initialDate
    }

    private fun extractExpectedDayOfWeek(prefixText: String): DayOfWeek? {
        val upper = stripAccents(prefixText).uppercase(spanishLocale)
        return when {
            upper.contains("LUNES") -> DayOfWeek.MONDAY
            upper.contains("MARTES") -> DayOfWeek.TUESDAY
            upper.contains("MIERCOLES") -> DayOfWeek.WEDNESDAY
            upper.contains("JUEVES") -> DayOfWeek.THURSDAY
            upper.contains("VIERNES") -> DayOfWeek.FRIDAY
            upper.contains("SABADO") -> DayOfWeek.SATURDAY
            upper.contains("DOMINGO") -> DayOfWeek.SUNDAY
            else -> null
        }
    }

    internal fun parseTimeToken(rawToken: String, allowFourDigits: Boolean = false): LocalTime? {
        var cleaned = rawToken.trim().trim('|', ',', ';', '.', '-', '[', ']', '(', ')', '/', '\\')
        if (cleaned.isEmpty()) return null

        // Limpiar línea vertical de celda pegada a la izquierda (ej. "l03:00", "J00:00", "103:00")
        val leftBorderMatch = Regex(
            """^[Il|1J]([0-2O][0-9OIlLSBDQ][:.;,hH'][0-5OIlS][0-9OIlSBDQ][Il|1J]?)$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        if (leftBorderMatch != null) {
            cleaned = leftBorderMatch.groupValues[1]
        }

        // Limpiar línea vertical de celda pegada a la derecha (ej. "03:00I", "17:001", "22:00J")
        val rightBorderMatch = Regex(
            """^([0-9OIlLSBDQ]{1,2}[:.;,hH'][0-5OIlS][0-9OIlSBDQ])[Il|1J]$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        if (rightBorderMatch != null) {
            cleaned = rightBorderMatch.groupValues[1]
        }

        // Artefacto de baja resolución donde ":0" se funde en "n"/"m" (ej. "21n0" -> "21:00")
        val fusedColonZero = Regex("""^([0-2O][0-9OIlLSB])[nm]([0-9OIlSBDQ])$""")
            .matchEntire(cleaned)
        if (fusedColonZero != null) {
            val hour = fixOcrDigits(fusedColonZero.groupValues[1]).toIntOrNull()
            val minUnit = fixOcrDigits(fusedColonZero.groupValues[2]).toIntOrNull()
            if (hour != null && minUnit != null) {
                return buildNormalizedTime(hour, minUnit)
            }
        }

        val sepMatch = Regex(
            """^([0-9OIlLSBDQ]{1,2})[:.;,hH']([0-5OIlS][0-9OIlSBDQ])$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        if (sepMatch != null) {
            val hour = fixOcrDigits(sepMatch.groupValues[1]).toIntOrNull() ?: return null
            val minute = fixOcrDigits(sepMatch.groupValues[2]).toIntOrNull() ?: return null
            return buildNormalizedTime(hour, minute)
        }

        if (allowFourDigits) {
            val digitsOnly = fixOcrDigits(cleaned)
            if (digitsOnly.length == 4 && digitsOnly.all { it.isDigit() }) {
                val hour = digitsOnly.substring(0, 2).toInt()
                val minute = digitsOnly.substring(2, 4).toInt()
                return buildNormalizedTime(hour, minute)
            }
        }

        return null
    }

    private fun isSingleDigitHourToken(rawToken: String): Boolean {
        var cleaned = rawToken.trim().trim('|', ',', ';', '.', '-', '[', ']', '(', ')', '/', '\\')
        if (cleaned.isEmpty()) return false

        val rightBorderMatch = Regex(
            """^([0-9OIlLSBDQ]{1,2}[:.;,hH'][0-5OIlS][0-9OIlSBDQ])[Il|1J]$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        if (rightBorderMatch != null) {
            cleaned = rightBorderMatch.groupValues[1]
        }

        val sepMatch = Regex(
            """^([0-9OIlLSBDQ]{1,2})[:.;,hH'][0-5OIlS][0-9OIlSBDQ]$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        return sepMatch != null && sepMatch.groupValues[1].length == 1
    }

    private fun buildNormalizedTime(rawHour: Int, minute: Int): LocalTime? {
        if (minute !in 0..59) return null
        val normalizedHour = when (rawHour) {
            in 0..23 -> rawHour
            24 -> if (minute == 0) 0 else return null
            // En planillas de baja resolución, "15..19" a veces se lee como "25..29" (ej. "29:00" -> "19:00")
            in 25..29 -> rawHour - 10
            else -> return null
        }
        return LocalTime.of(normalizedHour, minute)
    }

    private fun parseEmployeeRow(rowText: String): ParsedEmployeeCandidate? {
        val initialTokens = rowText.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val rawTokens = mergeSplitTimeTokens(splitGluedStatusTokens(initialTokens))
        if (rawTokens.size < 2) return null

        val legajoIndex = when {
            isLegajoCandidate(rawTokens[0]) -> 0
            rawTokens.size >= 3 && rawTokens[0].length <= 2 && isLegajoCandidate(rawTokens[1]) -> 1
            else -> return null
        }

        val legajo = normalizeLegajo(rawTokens[legajoIndex])
        val restTokens = rawTokens.drop(legajoIndex + 1)
        if (restTokens.isEmpty()) return null

        // Buscar hasta 2 horas (Entrada y Salida) guardando si vinieron de un solo dígito
        val foundTimes = mutableListOf<Triple<Int, LocalTime, Boolean>>()
        for (i in restTokens.indices) {
            val isNearEnd = i >= restTokens.size - 2
            val parsedTime = parseTimeToken(
                restTokens[i],
                allowFourDigits = isNearEnd && foundTimes.size < 2
            )
            if (parsedTime != null) {
                foundTimes.add(Triple(i, parsedTime, isSingleDigitHourToken(restTokens[i])))
                if (foundTimes.size == 2) break
            }
        }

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

        // Si ML Kit leyó "Si" como una sola "S"/"5"/"$" justo antes de las 2 horas, reconocerla y excluirla del nombre
        if (detectedStatus == null && foundTimes.size >= 2 && firstTimeIndex >= 2) {
            val beforeTime = stripAccents(restTokens[firstTimeIndex - 1])
                .trim('|', ':', '.', ',', '-')
                .uppercase(spanishLocale)
            if (beforeTime == "S" || beforeTime == "5" || beforeTime == "$") {
                statusIndex = firstTimeIndex - 1
                detectedStatus = ShiftStatus.WORKING
            }
        }

        // Reconocer licencias / ausentismos sin horario (ej. "Licencia por Va", "ADPyN 2.0 - L", "Maternidad")
        if (detectedStatus == null && foundTimes.isEmpty()) {
            for (i in 1 until restTokens.size) {
                if (isOffKeywordToken(restTokens[i])) {
                    statusIndex = i
                    detectedStatus = ShiftStatus.OFF
                    break
                }
            }
        }

        if (detectedStatus == null && foundTimes.isEmpty()) {
            return null
        }

        val finalStatus = when {
            foundTimes.size >= 2 -> ShiftStatus.WORKING
            detectedStatus != null -> detectedStatus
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
            .replace(Regex("""^[|\-:.\s(\[/\\]+|[|\-:.\s(\[/\\]+$"""), "")
            .trim()
            .uppercase(spanishLocale)

        val finalName = rawName.ifBlank { legajo }

        // Si hubo tokens después de la segunda hora (caso 1 sola línea OCR con Tienda incluida)
        val inlineCoverStore = if (finalStatus == ShiftStatus.WORKING && foundTimes.size >= 2) {
            val trailingStart = foundTimes[1].first + 1
            if (trailingStart < restTokens.size) {
                restTokens.drop(trailingStart).joinToString(" ").trim()
            } else {
                null
            }
        } else {
            null
        }

        var startTime: LocalTime? = null
        var endTime: LocalTime? = null
        var startWasSingleDigit = false
        var endWasSingleDigit = false
        var needsAttention = rawName.isBlank()
        var note: String? = if (rawName.isBlank()) "Verificar nombre" else null

        if (finalStatus == ShiftStatus.WORKING) {
            if (foundTimes.size >= 2) {
                startTime = foundTimes[0].second
                endTime = foundTimes[1].second
                startWasSingleDigit = foundTimes[0].third
                endWasSingleDigit = foundTimes[1].third
                if (startTime == endTime) {
                    needsAttention = true
                    note = "Entrada y salida iguales"
                }
            } else {
                startTime = foundTimes.firstOrNull()?.second
                startWasSingleDigit = foundTimes.firstOrNull()?.third ?: false
                needsAttention = true
                note = "Falta horario de entrada o salida"
            }
        }

        return ParsedEmployeeCandidate(
            row = ParsedScheduleRow(
                id = UUID.randomUUID().toString(),
                legajo = legajo,
                fullName = finalName,
                status = finalStatus,
                startTime = startTime,
                endTime = endTime,
                coverStore = inlineCoverStore,
                needsAttention = needsAttention,
                note = note
            ),
            startWasSingleDigit = startWasSingleDigit,
            endWasSingleDigit = endWasSingleDigit
        )
    }

    /** Une horas partidas en dos tokens adyacentes por ML Kit (ej. "08:" + "00" o "08" + ":00"). */
    private fun mergeSplitTimeTokens(tokens: List<String>): List<String> {
        if (tokens.size < 2) return tokens
        val result = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val current = tokens[i]
            val next = tokens.getOrNull(i + 1)
            if (next != null) {
                val currentEndsWithSep = Regex("""^[0-9OIlLSBDQ]{1,2}[:.;,]$""", RegexOption.IGNORE_CASE).matches(current) &&
                        Regex("""^[0-5OIlS][0-9OIlSBDQ]$""", RegexOption.IGNORE_CASE).matches(next)
                val nextStartsWithSep = Regex("""^[0-9OIlLSBDQ]{1,2}$""", RegexOption.IGNORE_CASE).matches(current) &&
                        Regex("""^[:.;,][0-5OIlS][0-9OIlSBDQ]$""", RegexOption.IGNORE_CASE).matches(next)
                if (currentEndsWithSep || nextStartsWithSep) {
                    result.add(current + next)
                    i += 2
                    continue
                }
            }
            result.add(current)
            i++
        }
        return result
    }

    private fun splitGluedStatusTokens(tokens: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (token in tokens) {
            val borderMatch = gluedBorderStatusRegex.matchEntire(token)
            if (borderMatch != null) {
                val prefix = borderMatch.groupValues[1].trimEnd('|', '/', '\\', '(', '[')
                val suffix = borderMatch.groupValues[2]
                if (prefix.isNotBlank()) {
                    result.add(prefix)
                    result.add(suffix)
                    continue
                }
            }

            val capsMatch = gluedCapsStatusRegex.matchEntire(token)
            if (capsMatch != null) {
                val prefix = capsMatch.groupValues[1]
                val suffix = capsMatch.groupValues[2]
                if (prefix.any { it.isLetter() }) {
                    result.add(prefix)
                    result.add(suffix)
                    continue
                }
            }

            result.add(token)
        }
        return result
    }

    private fun cleanCoverStoreCandidate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var cleaned = raw.trim()
            .trim('|', ':', '.', ',', '-', '[', ']', '(', ')', '/', '\\')
            .replace(Regex("""\s+"""), " ")
            .trim()
        cleaned = cleaned.replace(Regex("""^[IlJ|](\d)"""), "$1")
        cleaned = cleaned.replace(Regex("""^(\d{1,4})\s*[-–—]\s*"""), "$1 - ")
        if (cleaned.length < 3) return null
        val upper = stripAccents(cleaned).uppercase(spanishLocale)
        if (storeNoiseKeywords.any { upper.contains(it) }) return null
        if (cleaned.count { it.isLetter() } < 2) return null
        return cleaned
    }

    private fun normalizeStoreForComparison(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val normalized = stripAccents(raw)
            .uppercase(spanishLocale)
            .replace(Regex("""[^A-Z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return normalized.ifBlank { null }
    }

    private fun isOffKeywordToken(rawToken: String): Boolean {
        val cleaned = stripAccents(rawToken)
            .trim()
            .trim('|', ':', ',', '-')
            .uppercase(spanishLocale)
        if (cleaned == "ART") return true
        return offKeywordPrefixes.any { cleaned.startsWith(it) }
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
        val stripped = rawToken.trim()
            .trim('|', ':', '.', ',', '-', '_', '[', ']', '(', ')', '/', '\\')
            // Quitar línea vertical de borde leída como "l" minúscula delante del legajo (ej. "l19085", "lB19035")
            .replace(Regex("""^l(?=[A-Z]?\d{4,})"""), "")
        return stripped.uppercase(spanishLocale)
    }

    private fun parseStatusToken(rawToken: String): ShiftStatus? {
        val cleaned = stripAccents(rawToken)
            .trim()
            .trim('|', ':', '.', ',', '-')
            .uppercase(spanishLocale)
        return when (cleaned) {
            "SI", "S1", "5I", "S!", "SL", "SJ", "51", "\$I" -> ShiftStatus.WORKING
            "OFF", "0FF", "OFE", "OFT", "0FT", "OFL", "0FL", "OF", "0F", "DFF", "QFF", "NO", "FRANCO" -> ShiftStatus.OFF
            else -> null
        }
    }

    private fun fixOcrDigits(input: String): String {
        return input
            .replace('O', '0')
            .replace('o', '0')
            .replace('D', '0')
            .replace('Q', '0')
            .replace('I', '1')
            .replace('l', '1')
            .replace('L', '1')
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