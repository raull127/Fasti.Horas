package com.graficasbk.app.ui.screens.team

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.ocr.ParsedScheduleResult
import com.graficasbk.app.domain.ocr.ParsedScheduleRow
import com.graficasbk.app.ui.theme.ShiftOffAccent
import com.graficasbk.app.ui.theme.ShiftWorkingAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class PendingScannedPage(
    val pageId: String = UUID.randomUUID().toString(),
    val stagedImageFile: File,
    val selectedDate: LocalDate?,
    val dateDetectedByOcr: Boolean,
    val parsedResult: ParsedScheduleResult
) {
    val hasIssues: Boolean
        get() = selectedDate == null ||
                parsedResult.hasChecksumMismatch ||
                parsedResult.rows.any { it.needsAttention }
}

data class ScanReviewSession(
    val pages: List<PendingScannedPage>,
    val activePageIndex: Int = 0,
    val originTeamDate: LocalDate,
    val isSaving: Boolean = false
) {
    val activePage: PendingScannedPage?
        get() = pages.getOrNull(activePageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))

    val allPagesHaveDate: Boolean
        get() = pages.isNotEmpty() && pages.all { it.selectedDate != null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanReviewOverlay(
    session: ScanReviewSession,
    onSelectPage: (Int) -> Unit,
    onRemovePage: (Int) -> Unit,
    onUpdatePageDate: (Int, LocalDate) -> Unit,
    onUpdatePageVersion: (Int, Int) -> Unit,
    onUpsertRow: (Int, ParsedScheduleRow) -> Unit,
    onDeleteRow: (Int, String) -> Unit,
    onConfirmSaveAll: () -> Unit,
    onCancelSession: () -> Unit
) {
    val activeIndex = session.activePageIndex.coerceIn(0, (session.pages.size - 1).coerceAtLeast(0))
    val activePage = session.pages.getOrNull(activeIndex) ?: return

    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val fullDateFormatter = remember { DateTimeFormatter.ofPattern("EEEE d 'de' MMM, yyyy", spanishLocale) }
    val chipDateFormatter = remember { DateTimeFormatter.ofPattern("EEE dd/MM", spanishLocale) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    var showDatePicker by remember { mutableStateOf(false) }
    var showPhotoPreview by remember { mutableStateOf(false) }
    var editingRow by remember { mutableStateOf<ParsedScheduleRow?>(null) }
    var creatingNewRow by remember { mutableStateOf(false) }
    var showCancelConfirm by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!session.isSaving) showCancelConfirm = true },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !session.isSaving,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(
                            text = if (session.pages.size == 1) {
                                "Revisar gráfica"
                            } else {
                                "Revisar gráficas (${session.pages.size})"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { showCancelConfirm = true },
                            enabled = !session.isSaving
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Cancelar")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    windowInsets = WindowInsets(0, 0, 0, 0)
                )

                // Chips de lote si hay más de 1 foto escaneada
                if (session.pages.size > 1) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = session.pages,
                            key = { _, page -> page.pageId }
                        ) { index, page ->
                            val dateLabel = page.selectedDate
                                ?.format(chipDateFormatter)
                                ?.replaceFirstChar { it.titlecase(spanishLocale) }
                                ?: "Hoja ${index + 1} (sin fecha)"
                            val statusIcon = if (page.hasIssues) " ⚠️" else " ✓"

                            FilterChip(
                                selected = index == activeIndex,
                                onClick = { onSelectPage(index) },
                                label = { Text("$dateLabel$statusIcon") }
                            )
                        }
                    }
                }

                // Contenido principal scrolleable
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    // 1. Tarjeta de Fecha detectada (+ Editar fecha y Eliminar hoja a la derecha)
                    item {
                        ReviewHeaderCard(
                            page = activePage,
                            originTeamDate = session.originTeamDate,
                            fullDateFormatter = fullDateFormatter,
                            spanishLocale = spanishLocale,
                            canRemovePage = session.pages.size > 1,
                            onChangeDateClick = { showDatePicker = true },
                            onRemovePageClick = { onRemovePage(activeIndex) }
                        )
                    }

                    // 2. Banner de Checksum / Resumen
                    item {
                        ChecksumBannerCard(result = activePage.parsedResult)
                    }

                    // 3. Tarjeta para ver la foto original de la gráfica
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPhotoPreview = true },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ver foto de la gráfica",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Tocar para abrir con zoom y comparar con el papel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 3. Encabezado de filas + botón agregar
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Empleados detectados (${activePage.parsedResult.rows.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = { creatingNewRow = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Agregar fila")
                            }
                        }
                    }

                    if (activePage.parsedResult.rows.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "No se detectaron filas de empleados en esta foto.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Podés tocar el ícono de imagen arriba para revisar la foto, agregar filas manualmente o guardar solo la foto para esta fecha.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = activePage.parsedResult.rows,
                            key = { it.id }
                        ) { row ->
                            ReviewEmployeeRowCard(
                                row = row,
                                timeFormatter = timeFormatter,
                                onEditClick = { editingRow = row },
                                onDeleteClick = { onDeleteRow(activeIndex, row.id) }
                            )
                        }
                    }
                }

                // Barra inferior fija para guardar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!session.allPagesHaveDate) {
                                Text(
                                    text = "Elegí la fecha en todas las gráficas antes de guardar.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = onConfirmSaveAll,
                                enabled = session.allPagesHaveDate && !session.isSaving,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (session.isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Guardando...")
                                } else {
                                    Text(
                                        if (session.pages.size == 1) {
                                            "Guardar gráfica"
                                        } else {
                                            "Guardar todas (${session.pages.size})"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // DatePicker UTC para cambiar la fecha de la hoja activa
    if (showDatePicker) {
        val baseDate = activePage.selectedDate ?: LocalDate.now()
        val initialMillis = baseDate
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onUpdatePageDate(activeIndex, picked)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Visor fullscreen de la foto de esta hoja para comparar con el papel
    if (showPhotoPreview) {
        ScanReviewPhotoDialog(
            imageFile = activePage.stagedImageFile,
            onDismiss = { showPhotoPreview = false }
        )
    }

    // Diálogo de edición o creación de una fila
    val rowToEdit = editingRow
    if (rowToEdit != null || creatingNewRow) {
        EditParsedRowDialog(
            initialRow = rowToEdit,
            onDismiss = {
                editingRow = null
                creatingNewRow = false
            },
            onSave = { updatedRow ->
                onUpsertRow(activeIndex, updatedRow)
                editingRow = null
                creatingNewRow = false
            }
        )
    }

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text("Descartar escaneo") },
            text = { Text("¿Querés salir sin guardar los horarios escaneados?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirm = false
                        onCancelSession()
                    }
                ) {
                    Text("Descartar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) {
                    Text("Seguir revisando")
                }
            }
        )
    }
}

@Composable
private fun ReviewHeaderCard(
    page: PendingScannedPage,
    originTeamDate: LocalDate,
    fullDateFormatter: DateTimeFormatter,
    spanishLocale: Locale,
    canRemovePage: Boolean,
    onChangeDateClick: () -> Unit,
    onRemovePageClick: () -> Unit
) {
    val selectedDate = page.selectedDate
    val isDifferentFromOrigin = selectedDate != null && selectedDate != originTeamDate

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onChangeDateClick)
                    .padding(vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    tint = if (selectedDate != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = selectedDate
                            ?.format(fullDateFormatter)
                            ?.replaceFirstChar { it.titlecase(spanishLocale) }
                            ?: "Fecha no detectada (tocar para elegir)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selectedDate != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                    )
                    val subtitle = when {
                        selectedDate == null -> "El OCR no pudo leer la Fecha de Gráfica"
                        page.dateDetectedByOcr && isDifferentFromOrigin ->
                            "Detectada en el papel · Se cargará en este día"
                        page.dateDetectedByOcr -> "Detectada automáticamente · Tocar para cambiar"
                        else -> "Fecha elegida manualmente · Tocar para cambiar"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDifferentFromOrigin) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onChangeDateClick) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Editar fecha",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canRemovePage) {
                    IconButton(onClick = onRemovePageClick) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Quitar hoja del lote",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecksumBannerCard(result: ParsedScheduleResult) {
    val hasExpectedData = result.expectedAssignments != null || result.expectedTotalHours != null
    val isMismatch = result.hasChecksumMismatch
    val actualHoursLabel = ShiftHoursCalculator.formatDuration(result.parsedTotalMinutes)

    val containerColor = when {
        isMismatch -> MaterialTheme.colorScheme.errorContainer
        hasExpectedData -> ShiftWorkingAccent.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val contentColor = when {
        isMismatch -> MaterialTheme.colorScheme.onErrorContainer
        hasExpectedData -> ShiftWorkingAccent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isMismatch) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = when {
                        isMismatch -> "Revisar diferencias con el papel"
                        hasExpectedData -> "Checksum OK · Coincide con el papel"
                        else -> "Resumen detectado"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
            }

            val summaryLine = buildString {
                append("Trabajan: ${result.parsedWorkingCount}")
                result.expectedAssignments?.let { append(" / $it") }
                append(" · Horas: $actualHoursLabel")
                result.expectedTotalHours?.let { exp ->
                    val clean = String.format(Locale.US, "%.1f", exp).removeSuffix(".0")
                    append(" / ${clean}h")
                }
                if (result.parsedOffCount > 0) {
                    append(" · Off: ${result.parsedOffCount}")
                }
            }

            Text(
                text = summaryLine,
                style = MaterialTheme.typography.bodySmall,
                color = if (isMismatch) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ReviewEmployeeRowCard(
    row: ParsedScheduleRow,
    timeFormatter: DateTimeFormatter,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isWorking = row.status == ShiftStatus.WORKING
    val scheduleText = if (isWorking) {
        val start = row.startTime?.format(timeFormatter) ?: "??:??"
        val end = row.endTime?.format(timeFormatter) ?: "??:??"
        val mins = row.durationMinutes()
        if (row.startTime != null && row.endTime != null) {
            "$start - $end (${ShiftHoursCalculator.formatDuration(mins)})"
        } else {
            "$start - $end"
        }
    } else {
        "Franco (Off)"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEditClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (row.needsAttention) BorderStroke(1.2.dp, MaterialTheme.colorScheme.error) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = row.fullName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Legajo ${row.legajo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = scheduleText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        row.needsAttention -> MaterialTheme.colorScheme.error
                        isWorking -> MaterialTheme.colorScheme.primary
                        else -> ShiftOffAccent
                    }
                )
                if (row.needsAttention && !row.note.isNullOrBlank()) {
                    Text(
                        text = row.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEditClick) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Editar fila",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Quitar fila",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditParsedRowDialog(
    initialRow: ParsedScheduleRow?,
    onDismiss: () -> Unit,
    onSave: (ParsedScheduleRow) -> Unit
) {
    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    var legajo by remember(initialRow?.id) { mutableStateOf(initialRow?.legajo.orEmpty()) }
    var fullName by remember(initialRow?.id) { mutableStateOf(initialRow?.fullName.orEmpty()) }
    var status by remember(initialRow?.id) { mutableStateOf(initialRow?.status ?: ShiftStatus.WORKING) }
    var startTime by remember(initialRow?.id) { mutableStateOf(initialRow?.startTime ?: LocalTime.of(9, 0)) }
    var endTime by remember(initialRow?.id) { mutableStateOf(initialRow?.endTime ?: LocalTime.of(17, 0)) }
    var editingStart by remember { mutableStateOf<Boolean?>(null) }

    val canSave = legajo.isNotBlank() &&
            fullName.isNotBlank() &&
            (status == ShiftStatus.OFF || startTime != endTime)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialRow == null) "Agregar empleado" else "Editar fila") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = legajo,
                    onValueChange = { legajo = it },
                    label = { Text("Legajo *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nombre y Apellido *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = status == ShiftStatus.WORKING,
                        onClick = { status = ShiftStatus.WORKING },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Trabaja (Si)")
                    }
                    SegmentedButton(
                        selected = status == ShiftStatus.OFF,
                        onClick = { status = ShiftStatus.OFF },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Franco (Off)")
                    }
                }

                if (status == ShiftStatus.WORKING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { editingStart = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ent: ${startTime.format(timeFormatter)}")
                        }
                        OutlinedButton(
                            onClick = { editingStart = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sal: ${endTime.format(timeFormatter)}")
                        }
                    }

                    if (startTime == endTime) {
                        Text(
                            text = "Entrada y salida no pueden ser iguales.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        ParsedScheduleRow(
                            id = initialRow?.id ?: UUID.randomUUID().toString(),
                            legajo = legajo.trim().uppercase(spanishLocale),
                            fullName = fullName.trim().uppercase(spanishLocale),
                            status = status,
                            startTime = if (status == ShiftStatus.WORKING) startTime else null,
                            endTime = if (status == ShiftStatus.WORKING) endTime else null,
                            needsAttention = false,
                            note = null
                        )
                    )
                }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )

    editingStart?.let { isStart ->
        val initial = if (isStart) startTime else endTime
        val state = rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = true
        )
        var useKeyboard by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { editingStart = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isStart) "Hora de entrada" else "Hora de salida")
                    IconButton(onClick = { useKeyboard = !useKeyboard }) {
                        Icon(
                            imageVector = if (useKeyboard) Icons.Outlined.AccessTime else Icons.Outlined.Keyboard,
                            contentDescription = null
                        )
                    }
                }
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (useKeyboard) TimeInput(state = state) else TimePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = LocalTime.of(state.hour, state.minute)
                        if (isStart) startTime = picked else endTime = picked
                        editingStart = null
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingStart = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ScanReviewPhotoDialog(
    imageFile: File,
    onDismiss: () -> Unit
) {
    val imageBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = imageFile.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeFile(imageFile.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }
    }

    var scale by remember(imageFile.absolutePath) { mutableFloatStateOf(1f) }
    var offset by remember(imageFile.absolutePath) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
        ) {
            if (imageBitmap == null) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White
                )
            } else {
                Image(
                    bitmap = imageBitmap!!,
                    contentDescription = "Foto escaneada",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(imageFile.absolutePath) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = newScale
                                offset = if (newScale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Cerrar", tint = Color.White)
                }
                Text(
                    text = "Foto original (pellizcá para zoom)",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
        }
    }
}