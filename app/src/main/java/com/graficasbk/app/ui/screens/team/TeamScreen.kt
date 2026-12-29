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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.graficasbk.app.BuildConfig
import com.graficasbk.app.R
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.TeamShiftEntry
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.components.TutorialBulletItem
import com.graficasbk.app.ui.components.TutorialTipCard
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MAX_BATCH_SCAN_PAGES = 7
private val COL_HS_WIDTH = 56.dp
private val COL_SCHEDULE_WIDTH = 114.dp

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
    onCaptureDialogLaunchConsumed: () -> Unit = {},
    onNavigateToOptions: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val fullDateFormatter = remember { DateTimeFormatter.ofPattern("EEEE d 'de' MMM, yyyy", spanishLocale) }
    val shortDateLabelFormatter = remember { DateTimeFormatter.ofPattern("EEEE d 'de' MMM", spanishLocale) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val today = remember { LocalDate.now() }

    var showDatePicker by remember { mutableStateOf(false) }
    var showCaptureSourceDialog by remember { mutableStateOf(false) }
    var showOriginalImageDialog by remember { mutableStateOf(false) }
    var showDeleteImageConfirm by remember { mutableStateOf(false) }
    var showDeleteScheduleConfirm by remember { mutableStateOf(false) }
    var showRescanConfirm by remember { mutableStateOf(false) }
    var showCloudUploadDialog by remember { mutableStateOf(false) }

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

    AtmosphericGlowBox(
        origin = GlowOrigin.TOP_RIGHT,
        intensity = GlowIntensity.PRIMARY,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1) Encabezado Planillas + Cápsula Hoy + Recargar + Lápiz + Papelera roja
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Planillas",
                    style = MaterialTheme.typography.headlineLarge
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (uiState.selectedDate != today) {
                        Surface(
                            onClick = { viewModel.goToToday() },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Today,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Hoy",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (uiState.availableImageFile != null) {
                        IconButton(
                            onClick = { showRescanConfirm = true },
                            enabled = !uiState.isProcessingPhoto && !uiState.isUploadingToCloud
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Volver a escanear planilla",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (uiState.entries.isNotEmpty()) {
                        IconButton(onClick = { viewModel.openManualEditForSelectedDate() }) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Editar planilla del día",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (uiState.entries.isNotEmpty() || uiState.availableImageFile != null) {
                        IconButton(onClick = { showDeleteScheduleConfirm = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Eliminar planilla del día",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // 2) Selector de fecha diario
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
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
                                if (uiState.totalCoverStoreCount > 0) {
                                    append(" · ${uiState.totalCoverStoreCount} otra tienda")
                                }
                            } else {
                                append("Tocar para elegir fecha")
                            }
                        }
                        Text(
                            text = metaSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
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

            // 3) Chips de acción: Escanear + Planilla Original Foto (+ Subir solo en flavor admin)
            val hasPhoto = uiState.availableImageFile != null
            val showUploadChip = BuildConfig.CLOUD_UPLOAD_ENABLED
            val chipHorizontalPadding = if (showUploadChip) 12.dp else 16.dp
            val chipSpacing = if (showUploadChip) 8.dp else 10.dp

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(chipSpacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { showCaptureSourceDialog = true },
                    enabled = !uiState.isProcessingPhoto && !uiState.isUploadingToCloud,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = chipHorizontalPadding, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (uiState.isProcessingPhoto) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "Escanear",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    modifier = if (showUploadChip) Modifier.weight(1f, fill = false) else Modifier,
                    onClick = {
                        if (hasPhoto) {
                            showOriginalImageDialog = true
                        } else {
                            viewModel.notifyFeedback("Foto de planilla no disponible")
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (hasPhoto) FastiTheme.colors.outlineVariant else FastiTheme.colors.outlineVariant.copy(alpha = 0.6f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = chipHorizontalPadding, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = null,
                            tint = if (hasPhoto) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Planilla Original Foto",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (hasPhoto) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (showUploadChip) {
                    Surface(
                        onClick = {
                            viewModel.refreshRecentUploadCount()
                            showCloudUploadDialog = true
                        },
                        enabled = !uiState.isProcessingPhoto && !uiState.isUploadingToCloud,
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = chipHorizontalPadding, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (uiState.isUploadingToCloud) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Upload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "Subir",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Tutorial de botones de Planillas (solo se cierra tocando "Entendido")
            if (showTeamTutorial) {
                TutorialTipCard(
                    icon = Icons.Outlined.CameraAlt,
                    title = "Opciones de la planilla",
                    bullets = listOf(
                        TutorialBulletItem(
                            icon = Icons.Outlined.CameraAlt,
                            label = "Escanear",
                            description = "agregá planillas usando la cámara o galería."
                        ),
                        TutorialBulletItem(
                            icon = Icons.Outlined.Image,
                            label = "Planilla Original Foto",
                            description = "foto de la planilla en papel guardada y hacé zoom."
                        ),
                        TutorialBulletItem(
                            icon = Icons.Outlined.Edit,
                            label = "Lápiz",
                            description = "corregí cualquier horario o nombre de empleado a mano."
                        )
                    ),
                    onDismissClick = {
                        onboardingPreferences.dismissTip(
                            legajo = currentUserLegajo,
                            tip = TutorialTip.TEAM_SCAN_AND_PHOTO
                        )
                    }
                )
            }

            // 4) Contenido principal: tabla compacta EMPLEADO | HS | HORARIO
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                uiState.entries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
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
                                text = "Sin planilla de equipo para este día.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Tocá 'Escanear' arriba, el lápiz para cargar a mano o actualizá desde Inicio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        item {
                            TeamScheduleTableCard(
                                workingEntries = uiState.workingEntries,
                                offEntries = uiState.offEntries,
                                coverStoreEntries = uiState.coverStoreEntries,
                                timeFormatter = timeFormatter,
                                overlapsCheck = { shift -> uiState.overlapsWithCurrentUser(shift) }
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
                .padding(16.dp)
        )
    }

    // Progreso mientras corre el OCR offline
    uiState.scanProgressText?.let { progressLabel ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Leyendo planilla", style = MaterialTheme.typography.titleLarge) },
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

    // Progreso mientras sube planillas a Cloudflare (solo flavor admin)
    uiState.cloudUploadProgressText?.let { uploadProgress ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Publicando en la nube", style = MaterialTheme.typography.titleLarge) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(uploadProgress, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {}
        )
    }

    // Popup de opciones de publicación en la nube (solo flavor admin)
    if (showCloudUploadDialog && BuildConfig.CLOUD_UPLOAD_ENABLED) {
        val dateLabel = uiState.selectedDate
            .format(shortDateLabelFormatter)
            .replaceFirstChar { it.titlecase(spanishLocale) }
        val hasSelectedDayShifts = uiState.entries.isNotEmpty()
        val selectedDaySubtitle = if (hasSelectedDayShifts) {
            val photoNote = if (uiState.availableImageFile != null) "con foto original" else "sin foto"
            "$dateLabel · ${uiState.entries.size} empleados · $photoNote"
        } else {
            "No hay horarios cargados para $dateLabel"
        }
        val recentSubtitle = buildString {
            append("Últimos 30 días y fechas futuras")
            uiState.recentUploadDatesCount?.let { count ->
                append(" · $count ")
                append(if (count == 1) "planilla" else "planillas")
            }
        }

        AlertDialog(
            onDismissRequest = { showCloudUploadDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Publicar en la nube", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CaptureOptionCard(
                        icon = Icons.Outlined.Upload,
                        title = "Subir solo este día",
                        subtitle = selectedDaySubtitle,
                        enabled = hasSelectedDayShifts,
                        onClick = {
                            showCloudUploadDialog = false
                            viewModel.uploadSelectedDayToCloud()
                        }
                    )
                    CaptureOptionCard(
                        icon = Icons.Outlined.CloudUpload,
                        title = "Subir todas las recientes",
                        subtitle = recentSubtitle,
                        enabled = (uiState.recentUploadDatesCount ?: 1) > 0,
                        onClick = {
                            showCloudUploadDialog = false
                            viewModel.uploadRecentDaysToCloud()
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCloudUploadDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Aviso si falta configurar la clave de editor en Ajustes
    if (uiState.cloudUploadNeedsEditorConfig) {
        AlertDialog(
            onDismissRequest = { viewModel.consumeCloudUploadNeedsEditorConfig() },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Configurar Modo Editor", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Para publicar planillas en la nube necesitás ingresar el código de tienda y la contraseña de editor en Ajustes."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.consumeCloudUploadNeedsEditorConfig()
                        onNavigateToOptions()
                    }
                ) {
                    Text("Ir a Ajustes", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.consumeCloudUploadNeedsEditorConfig() }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Pantalla completa de Revisión / Edición editable (1 o varias planillas)
    uiState.reviewSession?.let { session ->
        ScanReviewOverlay(
            session = session,
            currentUserLegajo = currentUserLegajo,
            recentEmployees = uiState.recentEmployees,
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

    // Diálogo renovado "Escanear planilla(s)"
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
                            viewModel.selectDate(picked)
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

    // Visor con zoom de la imagen original de la planilla
    val imageFile = uiState.availableImageFile
    if (showOriginalImageDialog && imageFile != null) {
        OriginalScheduleImageDialog(
            imageFile = imageFile,
            onRequestRescan = { showRescanConfirm = true },
            onRequestDelete = { showDeleteImageConfirm = true },
            onDismiss = { showOriginalImageDialog = false }
        )
    }

    if (showDeleteImageConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteImageConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Eliminar foto", style = MaterialTheme.typography.titleLarge) },
            text = { Text("¿Querés eliminar la foto guardada para este día? Los horarios del equipo se conservarán.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteImageConfirm = false
                        showOriginalImageDialog = false
                        viewModel.deleteOriginalImageForSelectedDate()
                    }
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteImageConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showDeleteScheduleConfirm) {
        val dateText = uiState.selectedDate
            .format(fullDateFormatter)
            .replaceFirstChar { it.titlecase(spanishLocale) }

        AlertDialog(
            onDismissRequest = { showDeleteScheduleConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Eliminar planilla del día", style = MaterialTheme.typography.titleLarge) },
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
                    Text("Eliminar", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteScheduleConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showRescanConfirm) {
        AlertDialog(
            onDismissRequest = { showRescanConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Recargar planilla", style = MaterialTheme.typography.titleLarge) },
            text = { Text("¿Deseas volver a escanear la Planilla Original?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRescanConfirm = false
                        showOriginalImageDialog = false
                        viewModel.rescanSavedPhotoForSelectedDate()
                    }
                ) {
                    Text("Escanear", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRescanConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun TeamScheduleTableCard(
    workingEntries: List<TeamShiftEntry>,
    offEntries: List<TeamShiftEntry>,
    coverStoreEntries: List<TeamShiftEntry>,
    timeFormatter: DateTimeFormatter,
    overlapsCheck: (com.graficasbk.app.domain.model.WorkShift) -> Boolean
) {
    val dividerColor = FastiTheme.colors.outlineVariant

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, dividerColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Cabecera de tabla: EMPLEADO | HS [pala] | HORARIO
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(FastiTheme.colors.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EMPLEADO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
                TableVerticalDivider(dividerColor)
                Row(
                    modifier = Modifier
                        .width(COL_HS_WIDTH)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "HS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        painter = painterResource(id = R.drawable.ic_shovel_solid),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                }
                TableVerticalDivider(dividerColor)
                Text(
                    text = "HORARIO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .width(COL_SCHEDULE_WIDTH)
                        .padding(vertical = 10.dp)
                )
            }

            HorizontalDivider(color = dividerColor)

            // Filas de empleados que trabajan en el local propio
            workingEntries.forEachIndexed { index, entry ->
                TeamWorkingTableRow(
                    entry = entry,
                    overlapsWithCurrentUser = overlapsCheck(entry.shift),
                    timeFormatter = timeFormatter,
                    dividerColor = dividerColor
                )
                if (index < workingEntries.lastIndex || offEntries.isNotEmpty() || coverStoreEntries.isNotEmpty()) {
                    HorizontalDivider(color = dividerColor)
                }
            }

            // Separador FRANCO · OFF + filas Off
            if (offEntries.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FastiTheme.colors.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "FRANCO · OFF",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = dividerColor)

                offEntries.forEachIndexed { index, entry ->
                    TeamOffTableRow(
                        entry = entry,
                        dividerColor = dividerColor
                    )
                    if (index < offEntries.lastIndex || coverStoreEntries.isNotEmpty()) {
                        HorizontalDivider(color = dividerColor)
                    }
                }
            }

            // Separador CUBRE EN OTRO LUGAR + empleados asignados a cubrir en otro sitio
            if (coverStoreEntries.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FastiTheme.colors.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "CUBRE EN OTRO LUGAR",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = dividerColor)

                coverStoreEntries.forEachIndexed { index, entry ->
                    TeamWorkingTableRow(
                        entry = entry,
                        overlapsWithCurrentUser = overlapsCheck(entry.shift),
                        timeFormatter = timeFormatter,
                        dividerColor = dividerColor,
                        coverStoreLabel = entry.shift.storeName
                    )
                    if (index < coverStoreEntries.lastIndex) {
                        HorizontalDivider(color = dividerColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamWorkingTableRow(
    entry: TeamShiftEntry,
    overlapsWithCurrentUser: Boolean,
    timeFormatter: DateTimeFormatter,
    dividerColor: Color,
    coverStoreLabel: String? = null
) {
    val isMe = entry.employee.isCurrentUser
    val rowBg = when {
        isMe -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
        overlapsWithCurrentUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
        else -> Color.Transparent
    }

    val startText = entry.shift.startTime?.format(timeFormatter) ?: "--:--"
    val endText = entry.shift.endTime?.format(timeFormatter) ?: "--:--"
    val durationText = ShiftHoursCalculator.formatDuration(
        ShiftHoursCalculator.calculateShiftMinutes(entry.shift)
    )

    val rowModifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
        .background(rowBg)
        .then(
            if (isMe) {
                Modifier.border(
                    width = 1.2.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.80f)
                )
            } else {
                Modifier
            }
        )

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = entry.employee.fullName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isMe) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isMe) {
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
                text = "Legajo ${entry.employee.legajo}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (!coverStoreLabel.isNullOrBlank()) {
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
                        text = coverStoreLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        TableVerticalDivider(dividerColor)

        Box(
            modifier = Modifier
                .width(COL_HS_WIDTH)
                .fillMaxHeight()
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = durationText,
                style = FastiMonoStyles.small,
                fontWeight = if (isMe || overlapsWithCurrentUser) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isMe || overlapsWithCurrentUser) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false
            )
        }

        TableVerticalDivider(dividerColor)

        Box(
            modifier = Modifier
                .width(COL_SCHEDULE_WIDTH)
                .fillMaxHeight()
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$startText - $endText",
                style = FastiMonoStyles.xSmall,
                fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isMe -> MaterialTheme.colorScheme.primary
                    overlapsWithCurrentUser -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun TeamOffTableRow(
    entry: TeamShiftEntry,
    dividerColor: Color
) {
    val isMe = entry.employee.isCurrentUser
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = entry.employee.fullName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isMe) {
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
                text = "Legajo ${entry.employee.legajo}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        TableVerticalDivider(dividerColor)

        Box(
            modifier = Modifier
                .width(COL_HS_WIDTH)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "—",
                style = FastiMonoStyles.small,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        TableVerticalDivider(dividerColor)

        Box(
            modifier = Modifier
                .width(COL_SCHEDULE_WIDTH)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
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
    }
}

@Composable
private fun TableVerticalDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(color)
    )
}

@Composable
private fun CaptureSourceDialog(
    onScanWithCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = FastiTheme.colors.isDark
    val primaryColor = MaterialTheme.colorScheme.primary

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.72f else 0.48f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .clickable(enabled = false, onClick = {}),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                tonalElevation = 0.dp,
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val glowRadius = size.width * 0.58f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        primaryColor.copy(alpha = if (isDark) 0.14f else 0.08f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.48f, size.height * 0.22f),
                                    radius = glowRadius
                                ),
                                radius = glowRadius,
                                center = Offset(size.width * 0.48f, size.height * 0.22f)
                            )
                        }
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Cabecera: título + subtítulo + botón cerrar X
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Escanear planilla(s)",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Elegí cómo cargar tus hojas (1 a $MAX_BATCH_SCAN_PAGES)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Cerrar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Opción 1 (destacada): Escanear con cámara
                    Surface(
                        onClick = onScanWithCamera,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(
                            alpha = if (isDark) 0.34f else 0.55f
                        ),
                        border = BorderStroke(
                            1.dp,
                            primaryColor.copy(alpha = if (isDark) 0.58f else 0.48f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(primaryColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DocumentScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Escanear con cámara",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "1 a $MAX_BATCH_SCAN_PAGES hojas · recorte y contraste automáticos",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Opción 2 (neutra): Elegir de galería
                    Surface(
                        onClick = onPickFromGallery,
                        shape = RoundedCornerShape(16.dp),
                        color = FastiTheme.colors.surfaceContainerLow,
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        MaterialTheme.colorScheme.primaryContainer.copy(
                                            alpha = if (isDark) 0.72f else 0.85f
                                        )
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = primaryColor.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoLibrary,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Elegir de galería",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Seleccioná 1 a $MAX_BATCH_SCAN_PAGES fotos de planillas a la vez",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Cancelar",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.48f
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = FastiTheme.colors.surfaceContainerLow,
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                )
            }
        }
    }
}

@Composable
private fun OriginalScheduleImageDialog(
    imageFile: File,
    onRequestRescan: () -> Unit,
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
                    contentDescription = "Imagen original de la planilla",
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
                    text = "Planilla original (pellizcá para zoom)",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRequestRescan) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Volver a escanear planilla",
                            tint = Color.White
                        )
                    }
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
}