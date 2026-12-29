package com.graficasbk.app.ui.screens.team

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.graficasbk.app.R
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.ocr.ParsedScheduleResult
import com.graficasbk.app.domain.ocr.ParsedScheduleRow
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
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
    val stagedImageFile: File?,
    val selectedDate: LocalDate?,
    val dateDetectedByOcr: Boolean,
    val parsedResult: ParsedScheduleResult,
    val isStagedTempFile: Boolean = true,
    val replaceExistingDateShifts: Boolean = false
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
    currentUserLegajo: String = "",
    recentEmployees: List<EmployeeProfile> = emptyList(),
    onSelectPage: (Int) -> Unit,
    onRemovePage: (Int) -> Unit,
    onUpdatePageDate: (Int, LocalDate) -> Unit,
    @Suppress("UNUSED_PARAMETER") onUpdatePageVersion: (Int, Int) -> Unit,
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

    val existingLegajosInActivePage = remember(activePage.parsedResult.rows) {
        activePage.parsedResult.rows
            .map { it.legajo.trim().uppercase(spanishLocale) }
            .toSet()
    }
    val availableRecentEmployees = remember(recentEmployees, existingLegajosInActivePage) {
        recentEmployees.filter { emp ->
            emp.legajo.trim().uppercase(spanishLocale) !in existingLegajosInActivePage
        }
    }

    val isDark = FastiTheme.colors.isDark
    val photoButtonContainer = MaterialTheme.colorScheme.primaryContainer
    val photoButtonBorder = MaterialTheme.colorScheme.primary.copy(
        alpha = if (isDark) 0.60f else 0.45f
    )
    val photoButtonContent = if (isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        FastiTheme.colors.onWorkedContainer
    }

    Dialog(
        onDismissRequest = { if (!session.isSaving) showCancelConfirm = true },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !session.isSaving,
            dismissOnClickOutside = false
        )
    ) {
        AtmosphericGlowBox(
            origin = GlowOrigin.TOP_RIGHT,
            intensity = GlowIntensity.SUBTLE,
            modifier = Modifier.fillMaxSize(),
            forceLocalGlow = true
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(
                            text = if (session.pages.size == 1) {
                                "Revisar planilla"
                            } else {
                                "Revisar planillas (${session.pages.size})"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                    actions = {
                        Button(
                            onClick = onConfirmSaveAll,
                            enabled = session.allPagesHaveDate && !session.isSaving,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .height(38.dp)
                        ) {
                            if (session.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Guardando",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Text(
                                    text = if (session.pages.size == 1) {
                                        "Guardar"
                                    } else {
                                        "Guardar (${session.pages.size})"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    ),
                    windowInsets = WindowInsets(0, 0, 0, 0)
                )

                if (!session.allPagesHaveDate) {
                    Text(
                        text = "Elegí la fecha en todas las planillas antes de guardar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }

                // Chips de lote si hay más de 1 hoja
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

                // Contenido principal scrolleable + botón flotante de foto
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(
                            top = 6.dp,
                            bottom = if (activePage.stagedImageFile != null) 88.dp else 20.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Tarjeta de Fecha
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

                        // 2. Tarjeta de Checksum / Estado con píldoras semánticas
                        item {
                            ChecksumSummaryCard(
                                result = activePage.parsedResult
                            )
                        }

                        // 3. Encabezado Empleados + botón píldora "+ Agregar"
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Empleados (${activePage.parsedResult.rows.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                Surface(
                                    onClick = { creatingNewRow = true },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Agregar",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Tarjeta unificada con filas compactas divididas
                        if (activePage.parsedResult.rows.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "No hay empleados en esta planilla.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Tocá '+ Agregar' arriba para sumar filas manualmente o revisá la foto original.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        activePage.parsedResult.rows.forEachIndexed { index, row ->
                                            val isCurrentUser = currentUserLegajo.isNotBlank() &&
                                                    row.legajo.equals(currentUserLegajo, ignoreCase = true)

                                            ReviewEmployeeCompactRow(
                                                row = row,
                                                isCurrentUser = isCurrentUser,
                                                timeFormatter = timeFormatter,
                                                onEditClick = { editingRow = row },
                                                onDeleteClick = { onDeleteRow(activeIndex, row.id) }
                                            )

                                            if (index < activePage.parsedResult.rows.lastIndex) {
                                                HorizontalDivider(
                                                    color = FastiTheme.colors.outlineVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Botón flotante para ver la foto escaneada
                    if (activePage.stagedImageFile != null) {
                        Surface(
                            onClick = { showPhotoPreview = true },
                            shape = RoundedCornerShape(999.dp),
                            color = photoButtonContainer,
                            border = BorderStroke(1.dp, photoButtonBorder),
                            tonalElevation = 0.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = photoButtonContent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Ver Foto de Planilla Papel Escaneada",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = photoButtonContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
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
        val cleanDatePickerColors = DatePickerDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surface
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = cleanDatePickerColors,
            tonalElevation = 0.dp,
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
                    Text("Aceptar", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = cleanDatePickerColors
            )
        }
    }

    // Visor fullscreen de la foto de esta hoja
    val previewFile = activePage.stagedImageFile
    if (showPhotoPreview && previewFile != null) {
        ScanReviewPhotoDialog(
            imageFile = previewFile,
            onDismiss = { showPhotoPreview = false }
        )
    }

    // Modal renovado de edición / creación de fila
    val rowToEdit = editingRow
    if (rowToEdit != null || creatingNewRow) {
        EditParsedRowDialog(
            initialRow = rowToEdit,
            availableRecentEmployees = availableRecentEmployees,
            hasAnyRecentEmployees = recentEmployees.isNotEmpty(),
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
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "Descartar cambios",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "¿Querés salir sin guardar los cambios de esta planilla?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirm = false
                        onCancelSession()
                    }
                ) {
                    Text(
                        text = "Descartar",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onChangeDateClick)
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selectedDate != null) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                FastiTheme.colors.dangerContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = if (selectedDate != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            FastiTheme.colors.onDangerContainer
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = selectedDate
                            ?.format(fullDateFormatter)
                            ?.replaceFirstChar { it.titlecase(spanishLocale) }
                            ?: "Fecha no detectada",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selectedDate != null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            FastiTheme.colors.onDangerContainer
                        }
                    )
                    val subtitle = when {
                        selectedDate == null -> "Tocá para elegir la fecha de la planilla"
                        page.dateDetectedByOcr && isDifferentFromOrigin -> "Se cargará en este día"
                        else -> "Se cargará en este día"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

private enum class ChecksumPillTone {
    ERROR,
    SUCCESS,
    NEUTRAL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChecksumSummaryCard(
    result: ParsedScheduleResult
) {
    val colors = FastiTheme.colors
    val hasExpectedData = result.expectedAssignments != null || result.expectedTotalHours != null
    val isMismatch = result.hasChecksumMismatch
    val isNeutral = !isMismatch && !hasExpectedData

    val actualHoursLabel = ShiftHoursCalculator.formatDuration(result.parsedTotalMinutes)
    val expectedHoursLabel = result.expectedTotalHours?.let { exp ->
        String.format(Locale.US, "%.1f", exp).removeSuffix(".0") + "h"
    }

    val neutralAmber = if (colors.isDark) Color(0xFFF5B731) else Color(0xFFB57600)

    val containerColor = when {
        isMismatch -> colors.dangerContainer
        hasExpectedData -> colors.successContainer
        else -> MaterialTheme.colorScheme.surface
    }

    val borderColor = when {
        isMismatch -> colors.onDangerContainer.copy(alpha = 0.50f)
        hasExpectedData -> colors.onSuccessContainer.copy(alpha = 0.45f)
        else -> colors.outlineVariant
    }

    val titleColor = when {
        isMismatch -> colors.onDangerContainer
        hasExpectedData -> colors.onSuccessContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val headerIconTint = when {
        isMismatch -> colors.onDangerContainer
        hasExpectedData -> colors.onSuccessContainer
        else -> neutralAmber
    }

    val hoursPillTone = when (result.hoursMatch) {
        false -> ChecksumPillTone.ERROR
        true -> ChecksumPillTone.SUCCESS
        null -> ChecksumPillTone.NEUTRAL
    }
    val hoursPillText = when {
        result.hoursMatch == false && expectedHoursLabel != null ->
            "Horas: $actualHoursLabel app ≠ $expectedHoursLabel papel"
        result.hoursMatch == true && expectedHoursLabel != null ->
            "Horas: $actualHoursLabel / $expectedHoursLabel"
        else -> "Horas: $actualHoursLabel"
    }

    val workingPillTone = when (result.assignmentsMatch) {
        false -> ChecksumPillTone.ERROR
        true -> ChecksumPillTone.SUCCESS
        null -> ChecksumPillTone.NEUTRAL
    }
    val workingPillText = when {
        result.assignmentsMatch == false && result.expectedAssignments != null ->
            "Trabajan: ${result.parsedWorkingCount} ≠ ${result.expectedAssignments}"
        result.assignmentsMatch == true && result.expectedAssignments != null ->
            "Trabajan: ${result.parsedWorkingCount}/${result.expectedAssignments}"
        else -> "Trabajan: ${result.parsedWorkingCount}"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isMismatch || isNeutral) {
                        Icons.Outlined.WarningAmber
                    } else {
                        Icons.Outlined.CheckCircle
                    },
                    contentDescription = null,
                    tint = headerIconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = when {
                        isMismatch -> "Revisar Diferencias con Planilla Papel"
                        hasExpectedData -> "Check OK · Coincide con Planilla Papel"
                        else -> "Resumen Detectado · Revisar Preventivamente"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ChecksumStatusPill(
                    text = hoursPillText,
                    tone = hoursPillTone
                )
                ChecksumStatusPill(
                    text = workingPillText,
                    tone = workingPillTone
                )
                if (result.parsedOffCount > 0) {
                    ChecksumStatusPill(
                        text = "Off (Francos): ${result.parsedOffCount}",
                        tone = ChecksumPillTone.NEUTRAL
                    )
                }
                if (result.parsedCoverStoreCount > 0) {
                    ChecksumStatusPill(
                        text = "Cubre en Otro Lugar: ${result.parsedCoverStoreCount}",
                        tone = ChecksumPillTone.NEUTRAL
                    )
                }
            }

            if (isMismatch || isNeutral) {
                val footerBangColor = if (isMismatch) {
                    MaterialTheme.colorScheme.error
                } else {
                    neutralAmber
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(
                        text = "!",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = footerBangColor
                    )
                    Text(
                        text = "Si las horas y asignados coinciden; ignora el error y guardá.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChecksumStatusPill(
    text: String,
    tone: ChecksumPillTone
) {
    val colors = FastiTheme.colors
    val containerColor = when (tone) {
        ChecksumPillTone.ERROR -> if (colors.isDark) {
            Color.Black.copy(alpha = 0.24f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
        }
        ChecksumPillTone.SUCCESS -> if (colors.isDark) {
            colors.successContainer.copy(alpha = 0.85f)
        } else {
            colors.successContainer
        }
        ChecksumPillTone.NEUTRAL -> if (colors.isDark) {
            colors.surfaceContainerHigh.copy(alpha = 0.78f)
        } else {
            colors.surfaceContainerLow
        }
    }
    val borderColor = when (tone) {
        ChecksumPillTone.ERROR -> colors.onDangerContainer.copy(alpha = 0.55f)
        ChecksumPillTone.SUCCESS -> colors.onSuccessContainer.copy(alpha = 0.45f)
        ChecksumPillTone.NEUTRAL -> colors.outlineVariant
    }
    val textColor = when (tone) {
        ChecksumPillTone.ERROR -> colors.onDangerContainer
        ChecksumPillTone.SUCCESS -> colors.onSuccessContainer
        ChecksumPillTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when (tone) {
                ChecksumPillTone.ERROR -> {
                    Text(
                        text = "!",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = textColor
                    )
                }
                ChecksumPillTone.SUCCESS -> {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
                ChecksumPillTone.NEUTRAL -> Unit
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (tone == ChecksumPillTone.NEUTRAL) FontWeight.Medium else FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ReviewEmployeeCompactRow(
    row: ParsedScheduleRow,
    isCurrentUser: Boolean,
    timeFormatter: DateTimeFormatter,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isWorking = row.status == ShiftStatus.WORKING
    val rowBackground = when {
        row.needsAttention -> FastiTheme.colors.dangerContainer.copy(alpha = 0.40f)
        isCurrentUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBackground)
            .clickable(onClick = onEditClick)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = row.fullName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isWorking) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isWorking) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isCurrentUser) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Vos",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = "Legajo ${row.legajo}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (row.isCoveringOtherStore) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Cubre: ${row.coverStore}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (row.needsAttention && !row.note.isNullOrBlank()) {
                Text(
                    text = row.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = FastiTheme.colors.onDangerContainer
                )
            }
        }

        // Columna horario + pala + horas (aviso rojo "!!" + pala roja si trabaja 10 horas o más)
        if (isWorking) {
            val start = row.startTime?.format(timeFormatter) ?: "??:??"
            val end = row.endTime?.format(timeFormatter) ?: "??:??"
            val hasBothTimes = row.startTime != null && row.endTime != null
            val durationMinutes = if (hasBothTimes) row.durationMinutes() else 0L
            val durationLabel = if (hasBothTimes) {
                ShiftHoursCalculator.formatDuration(durationMinutes)
            } else {
                "?"
            }
            val isLongShift = hasBothTimes && durationMinutes >= 10L * 60L
            val durationTint = if (isLongShift) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$start - $end",
                    style = FastiMonoStyles.small,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        row.needsAttention -> FastiTheme.colors.onDangerContainer
                        isCurrentUser -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    softWrap = false
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (isLongShift) {
                        Text(
                            text = "!!",
                            style = FastiMonoStyles.xSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (hasBothTimes) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_shovel_solid),
                            contentDescription = null,
                            tint = durationTint,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = durationLabel,
                        style = FastiMonoStyles.xSmall,
                        fontWeight = if (isLongShift) FontWeight.SemiBold else FontWeight.Normal,
                        color = durationTint,
                        maxLines = 1
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = FastiTheme.colors.offContainer
            ) {
                Text(
                    text = "Off",
                    style = FastiMonoStyles.xSmall,
                    color = FastiTheme.colors.onOffContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        // Acciones compactas por fila
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onEditClick,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Editar fila",
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Quitar fila",
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditParsedRowDialog(
    initialRow: ParsedScheduleRow?,
    availableRecentEmployees: List<EmployeeProfile>,
    hasAnyRecentEmployees: Boolean,
    onDismiss: () -> Unit,
    onSave: (ParsedScheduleRow) -> Unit
) {
    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val isAddingNew = initialRow == null

    var legajo by remember(initialRow?.id) { mutableStateOf(initialRow?.legajo.orEmpty()) }
    var fullName by remember(initialRow?.id) { mutableStateOf(initialRow?.fullName.orEmpty()) }
    var status by remember(initialRow?.id) { mutableStateOf(initialRow?.status ?: ShiftStatus.WORKING) }
    var startTime by remember(initialRow?.id) { mutableStateOf(initialRow?.startTime ?: LocalTime.of(9, 0)) }
    var endTime by remember(initialRow?.id) { mutableStateOf(initialRow?.endTime ?: LocalTime.of(17, 0)) }
    var coverStore by remember(initialRow?.id) { mutableStateOf(initialRow?.coverStore.orEmpty()) }
    var editingStart by remember { mutableStateOf<Boolean?>(null) }

    var recentDropdownExpanded by remember { mutableStateOf(false) }
    var recentSearchQuery by remember { mutableStateOf("") }

    val filteredRecentEmployees = remember(availableRecentEmployees, recentSearchQuery) {
        val query = recentSearchQuery.trim()
        if (query.isEmpty()) {
            availableRecentEmployees
        } else {
            availableRecentEmployees.filter { emp ->
                emp.fullName.contains(query, ignoreCase = true) ||
                        emp.legajo.contains(query, ignoreCase = true)
            }
        }
    }

    val matchedRecentEmployee = remember(availableRecentEmployees, legajo) {
        val cleanLegajo = legajo.trim()
        if (cleanLegajo.isBlank()) {
            null
        } else {
            availableRecentEmployees.firstOrNull {
                it.legajo.equals(cleanLegajo, ignoreCase = true)
            }
        }
    }

    val canSave = legajo.isNotBlank() &&
            fullName.isNotBlank() &&
            (status == ShiftStatus.OFF || startTime != endTime)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = FastiTheme.colors.surfaceContainerLow,
        unfocusedContainerColor = FastiTheme.colors.surfaceContainerLow,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = FastiTheme.colors.outlineVariant
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
            tonalElevation = 0.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Cabecera estilo popup Notificaciones (ícono terracota + título + cerrar)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isAddingNew) Icons.Outlined.PersonAdd else Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isAddingNew) "Agregar empleado" else "Editar fila",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cerrar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Desplegable rápido de empleados recientes (últimos 30 días, excluyendo los de esta planilla)
                if (isAddingNew) {
                    when {
                        availableRecentEmployees.isNotEmpty() -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = { recentDropdownExpanded = !recentDropdownExpanded },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (recentDropdownExpanded || matchedRecentEmployee != null) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
                                    } else {
                                        FastiTheme.colors.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (recentDropdownExpanded || matchedRecentEmployee != null) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                        } else {
                                            FastiTheme.colors.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Groups,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = matchedRecentEmployee?.fullName
                                                    ?: "Elegir empleado reciente (${availableRecentEmployees.size})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (matchedRecentEmployee != null) {
                                                    "Legajo ${matchedRecentEmployee.legajo} · tocar para cambiar"
                                                } else {
                                                    "Últimos 30 días · completa legajo y nombre"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = if (recentDropdownExpanded) {
                                                Icons.Filled.KeyboardArrowUp
                                            } else {
                                                Icons.Filled.KeyboardArrowDown
                                            },
                                            contentDescription = if (recentDropdownExpanded) "Contraer lista" else "Desplegar lista",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = recentDropdownExpanded) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = FastiTheme.colors.surfaceContainerLow,
                                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            if (availableRecentEmployees.size > 5) {
                                                OutlinedTextField(
                                                    value = recentSearchQuery,
                                                    onValueChange = { recentSearchQuery = it },
                                                    placeholder = { Text("Buscar por nombre o legajo...") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(10.dp),
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Search,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    },
                                                    trailingIcon = if (recentSearchQuery.isNotEmpty()) {
                                                        {
                                                            IconButton(onClick = { recentSearchQuery = "" }) {
                                                                Icon(
                                                                    imageVector = Icons.Outlined.Close,
                                                                    contentDescription = "Limpiar búsqueda",
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                    colors = fieldColors,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(10.dp)
                                                )
                                                HorizontalDivider(color = FastiTheme.colors.outlineVariant)
                                            }

                                            if (filteredRecentEmployees.isEmpty()) {
                                                Text(
                                                    text = "Sin coincidencias para \"$recentSearchQuery\"",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
                                                )
                                            } else {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 210.dp)
                                                        .verticalScroll(rememberScrollState())
                                                ) {
                                                    filteredRecentEmployees.forEachIndexed { index, emp ->
                                                        val isSelected = emp.legajo.equals(
                                                            legajo.trim(),
                                                            ignoreCase = true
                                                        )
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .background(
                                                                    if (isSelected) {
                                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                                    } else {
                                                                        Color.Transparent
                                                                    }
                                                                )
                                                                .clickable {
                                                                    legajo = emp.legajo
                                                                    fullName = emp.fullName
                                                                    recentDropdownExpanded = false
                                                                    recentSearchQuery = ""
                                                                }
                                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.weight(1f),
                                                                verticalArrangement = Arrangement.spacedBy(1.dp)
                                                            ) {
                                                                Text(
                                                                    text = emp.fullName,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (isSelected) {
                                                                        MaterialTheme.colorScheme.primary
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurface
                                                                    },
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = "Legajo ${emp.legajo}",
                                                                    style = FastiMonoStyles.xSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1
                                                                )
                                                            }
                                                            if (isSelected) {
                                                                Icon(
                                                                    imageVector = Icons.Filled.Check,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }

                                                        if (index < filteredRecentEmployees.lastIndex) {
                                                            HorizontalDivider(
                                                                color = FastiTheme.colors.outlineVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        hasAnyRecentEmployees -> {
                            Text(
                                text = "Todos los empleados de los últimos 30 días ya están en esta planilla.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = legajo,
                    onValueChange = { legajo = it },
                    label = { Text("Legajo *") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = FastiMonoStyles.medium,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nombre y Apellido *") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // Selector segmentado en terracota (Trabaja (Sí) / Franco (Off))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                    color = FastiTheme.colors.surfaceContainerLow,
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModalStatusPill(
                            label = "Trabaja (Sí)",
                            selected = status == ShiftStatus.WORKING,
                            onClick = { status = ShiftStatus.WORKING },
                            modifier = Modifier.weight(1f)
                        )
                        ModalStatusPill(
                            label = "Franco (Off)",
                            selected = status == ShiftStatus.OFF,
                            onClick = { status = ShiftStatus.OFF },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (status == ShiftStatus.WORKING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ModalTimePickerTile(
                            label = "Entrada",
                            timeText = startTime.format(timeFormatter),
                            onClick = { editingStart = true },
                            modifier = Modifier.weight(1f)
                        )

                        ModalTimePickerTile(
                            label = "Salida",
                            timeText = endTime.format(timeFormatter),
                            onClick = { editingStart = false },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (startTime == endTime) {
                        Text(
                            text = "Entrada y salida no pueden ser iguales.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = coverStore,
                        onValueChange = { coverStore = it },
                        label = { Text("Cubre otra tienda (opcional)") },
                        placeholder = { Text("Vacío si trabaja en este local") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Storefront,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = if (coverStore.isNotEmpty()) {
                            {
                                IconButton(onClick = { coverStore = "" }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Limpiar tienda",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text(
                            text = "Cancelar",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        enabled = canSave,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        onClick = {
                            onSave(
                                ParsedScheduleRow(
                                    id = initialRow?.id ?: UUID.randomUUID().toString(),
                                    legajo = legajo.trim().uppercase(spanishLocale),
                                    fullName = fullName.trim().uppercase(spanishLocale),
                                    status = status,
                                    startTime = if (status == ShiftStatus.WORKING) startTime else null,
                                    endTime = if (status == ShiftStatus.WORKING) endTime else null,
                                    coverStore = if (status == ShiftStatus.WORKING) {
                                        coverStore.trim().ifBlank { null }
                                    } else {
                                        null
                                    },
                                    needsAttention = false,
                                    note = null
                                )
                            )
                        }
                    ) {
                        Text("Guardar", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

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
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isStart) "Hora de entrada" else "Hora de salida",
                        style = MaterialTheme.typography.titleLarge
                    )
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
                    Text("Aceptar", fontWeight = FontWeight.SemiBold)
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
private fun ModalTimePickerTile(
    label: String,
    timeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = FastiTheme.colors.surfaceContainerLow,
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = timeText,
                        style = FastiMonoStyles.small,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ModalStatusPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.70f))
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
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
                    contentDescription = "Foto original de la planilla",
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