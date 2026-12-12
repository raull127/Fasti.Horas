package com.graficasbk.app.ui.screens.team

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.ui.components.TutorialTipCard
import com.graficasbk.app.ui.theme.ShiftOffAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MAX_BATCH_SCAN_PAGES = 7

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamScreen(
    viewModel: TeamViewModel,
    currentUserLegajo: String,
    onboardingPreferences: OnboardingPreferences,
    openCaptureDialogOnLaunch: Boolean = false,
    onCaptureDialogLaunchConsumed: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val fullDateFormatter = remember { DateTimeFormatter.ofPattern("EEEE d 'de' MMM, yyyy", spanishLocale) }
    val today = remember { LocalDate.now() }

    var showDatePicker by remember { mutableStateOf(false) }
    var showCaptureSourceDialog by remember { mutableStateOf(false) }
    var showOriginalImageDialog by remember { mutableStateOf(false) }
    var showDeleteImageConfirm by remember { mutableStateOf(false) }
    var showDeleteScheduleConfirm by remember { mutableStateOf(false) }

    val showTeamTutorial = onboardingPreferences.isTipVisible(
        dismissed = dismissedTips,
        legajo = currentUserLegajo,
        tip = TutorialTip.TEAM_SCAN_AND_PHOTO
    )

    val scannerClient = remember {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(MAX_BATCH_SCAN_PAGES)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
    }

    val documentScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pageUris = scanResult?.pages?.mapNotNull { it.imageUri }.orEmpty()
            if (pageUris.isNotEmpty()) {
                viewModel.analyzeScheduleImages(context, pageUris)
            } else {
                viewModel.notifyFeedback("No se obtuvo ninguna imagen del escáner.")
            }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.analyzeScheduleImages(context, uris.take(MAX_BATCH_SCAN_PAGES))
        }
    }

    fun launchDocumentScanner() {
        val activity = context.findActivity()
        if (activity == null) {
            viewModel.notifyFeedback("No se pudo iniciar el escáner en esta pantalla.")
            return
        }
        scannerClient.getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                documentScannerLauncher.launch(
                    IntentSenderRequest.Builder(intentSender).build()
                )
            }
            .addOnFailureListener {
                viewModel.notifyFeedback(
                    "El escáner no está disponible aquí. Probá con 'Elegir de galería'."
                )
            }
    }

    LaunchedEffect(openCaptureDialogOnLaunch) {
        if (openCaptureDialogOnLaunch) {
            showCaptureSourceDialog = true
            onCaptureDialogLaunchConsumed()
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeFeedbackMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Zona superior y lista scrolleable
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Encabezado
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Equipo",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.selectedDate != today) {
                            TextButton(onClick = { viewModel.goToToday() }) {
                                Text("Ir a hoy")
                            }
                        }
                        if (uiState.entries.isNotEmpty() || uiState.availableImageFile != null) {
                            IconButton(onClick = { showDeleteScheduleConfirm = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Eliminar gráfica del día",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // Selector de fecha
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { viewModel.previousDay() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Día anterior"
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showDatePicker = true }
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = uiState.selectedDate
                                    .format(fullDateFormatter)
                                    .replaceFirstChar { it.titlecase(spanishLocale) },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            val metaSummary = buildString {
                                if (uiState.entries.isNotEmpty()) {
                                    append("${uiState.totalWorkingCount} trabajan · ")
                                    append(ShiftHoursCalculator.formatDuration(uiState.totalTeamMinutes))
                                    if (uiState.totalOffCount > 0) {
                                        append(" · ${uiState.totalOffCount} Off")
                                    }
                                } else {
                                    append("Tocar para elegir fecha")
                                }
                            }
                            Text(
                                text = metaSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(onClick = { viewModel.nextDay() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Día siguiente"
                            )
                        }
                    }
                }

                // Contenido principal
                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.entries.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Groups,
                                    contentDescription = null,
                                    modifier = Modifier.size(44.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Sin gráfica de equipo para este día.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Podés importar un archivo de equipo desde Datos o escanear una o varias gráficas abajo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            if (uiState.workingEntries.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Trabajan (${uiState.workingEntries.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                                    )
                                }
                                items(
                                    items = uiState.workingEntries,
                                    key = { "work_${it.employee.legajo}" }
                                ) { entry ->
                                    TeamShiftRowCard(
                                        entry = entry,
                                        overlapsWithCurrentUser = uiState.overlapsWithCurrentUser(entry.shift)
                                    )
                                }
                            }

                            if (uiState.offEntries.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Francos / Off (${uiState.offEntries.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                                    )
                                }
                                items(
                                    items = uiState.offEntries,
                                    key = { "off_${it.employee.legajo}" }
                                ) { entry ->
                                    TeamShiftRowCard(
                                        entry = entry,
                                        overlapsWithCurrentUser = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tutorial de botones de Equipo (solo se cierra tocando "Entendido")
            if (showTeamTutorial) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    TutorialTipCard(
                        icon = Icons.Outlined.CameraAlt,
                        title = "Escanear y Foto Planilla de Horas",
                        message = "Usá 'Escanear' para cargar 1 o varias hojas con cámara o galería. Con 'Foto Planilla de Horas' podés abrir y hacer zoom a la gráfica original guardada para este día.",
                        onDismissClick = {
                            onboardingPreferences.dismissTip(
                                legajo = currentUserLegajo,
                                tip = TutorialTip.TEAM_SCAN_AND_PHOTO
                            )
                        }
                    )
                }
            }

            // Barra inferior fija: 35% Escanear + 65% Foto Planilla de Horas (siempre visible)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { showCaptureSourceDialog = true },
                            enabled = !uiState.isProcessingPhoto,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.35f)
                        ) {
                            if (uiState.isProcessingPhoto) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CameraAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Escanear",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (uiState.availableImageFile != null) {
                                    showOriginalImageDialog = true
                                } else {
                                    viewModel.notifyFeedback("Foto de Gráfica no disponible")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.65f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Foto Planilla de Horas",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 76.dp)
        )
    }

    // Indicador de progreso mientras corre el OCR offline
    uiState.scanProgressText?.let { progressLabel ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Leyendo gráfica") },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(progressLabel, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {}
        )
    }

    // Pantalla completa de Revisión editable (1 o varias gráficas)
    uiState.reviewSession?.let { session ->
        ScanReviewOverlay(
            session = session,
            onSelectPage = { viewModel.selectReviewPage(it) },
            onRemovePage = { viewModel.removeReviewPage(it) },
            onUpdatePageDate = { idx, date -> viewModel.updateReviewPageDate(idx, date) },
            onUpdatePageVersion = { idx, version -> viewModel.updateReviewPageVersion(idx, version) },
            onUpsertRow = { idx, row -> viewModel.upsertReviewRow(idx, row) },
            onDeleteRow = { idx, rowId -> viewModel.deleteReviewRow(idx, rowId) },
            onConfirmSaveAll = { viewModel.confirmSaveReviewSession(context) },
            onCancelSession = { viewModel.cancelReviewSession() }
        )
    }

    // Diálogo para elegir Escáner o Galería
    if (showCaptureSourceDialog) {
        CaptureSourceDialog(
            onScanWithCamera = {
                showCaptureSourceDialog = false
                launchDocumentScanner()
            },
            onPickFromGallery = {
                showCaptureSourceDialog = false
                galleryPickerLauncher.launch(arrayOf("image/*"))
            },
            onDismiss = { showCaptureSourceDialog = false }
        )
    }

    // Selector de fecha (UTC)
    if (showDatePicker) {
        val initialMillis = uiState.selectedDate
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
                            viewModel.selectDate(picked)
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

    // Visor con zoom de la imagen original de la gráfica
    val imageFile = uiState.availableImageFile
    if (showOriginalImageDialog && imageFile != null) {
        OriginalScheduleImageDialog(
            imageFile = imageFile,
            onRequestDelete = { showDeleteImageConfirm = true },
            onDismiss = { showOriginalImageDialog = false }
        )
    }

    if (showDeleteScheduleConfirm) {
        val dateText = uiState.selectedDate
            .format(fullDateFormatter)
            .replaceFirstChar { it.titlecase(spanishLocale) }

        AlertDialog(
            onDismissRequest = { showDeleteScheduleConfirm = false },
            title = { Text("Eliminar gráfica del día") },
            text = {
                Text("¿Querés eliminar los horarios de equipo y la foto guardada del $dateText?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteScheduleConfirm = false
                        viewModel.deleteTeamScheduleForSelectedDate()
                    }
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteScheduleConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun CaptureSourceDialog(
    onScanWithCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escanear gráfica(s)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CaptureOptionCard(
                    icon = Icons.Outlined.DocumentScanner,
                    title = "Escanear con cámara",
                    subtitle = "1 o hasta $MAX_BATCH_SCAN_PAGES hojas (recorte y contraste automáticos)",
                    onClick = onScanWithCamera
                )
                CaptureOptionCard(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = "Elegir de galería",
                    subtitle = "Seleccioná 1 o hasta $MAX_BATCH_SCAN_PAGES fotos de gráficas a la vez",
                    onClick = onPickFromGallery
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun CaptureOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TeamShiftRowCard(
    entry: TeamShiftEntry,
    overlapsWithCurrentUser: Boolean
) {
    val isMe = entry.employee.isCurrentUser
    val isWorking = entry.shift.status == ShiftStatus.WORKING

    val containerColor = when {
        isMe -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f)
        overlapsWithCurrentUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = if (isMe) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.employee.fullName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isMe) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isMe) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "Vos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "Legajo ${entry.employee.legajo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }

            Text(
                text = ShiftHoursCalculator.formatShiftSummary(entry.shift),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isWorking) MaterialTheme.colorScheme.primary else ShiftOffAccent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun OriginalScheduleImageDialog(
    imageFile: File,
    onRequestDelete: () -> Unit,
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
                    contentDescription = "Imagen original de la gráfica",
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cerrar",
                        tint = Color.White
                    )
                }
                Text(
                    text = "Gráfica original (pellizcá para zoom)",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
                IconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Eliminar foto",
                        tint = Color.White
                    )
                }
            }
        }
    }
}