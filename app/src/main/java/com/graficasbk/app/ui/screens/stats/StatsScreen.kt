package com.graficasbk.app.ui.screens.stats

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.data.export.ScheduleFileHelper
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.PeriodSummary
import com.graficasbk.app.ui.components.TutorialTipCard
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale


@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    currentUserLegajo: String,
    onboardingPreferences: OnboardingPreferences,
    onNavigateToHistory: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", spanishLocale) }
    val currentMonth = remember { YearMonth.now() }

    var showShareDialog by remember { mutableStateOf(false) }
    var pendingExportData by remember { mutableStateOf<PreparedExportData?>(null) }

    val showBackupTutorial = onboardingPreferences.isTipVisible(
        dismissed = dismissedTips,
        legajo = currentUserLegajo,
        tip = TutorialTip.STATS_BACKUP_CARD
    )

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val exportData = pendingExportData
        pendingExportData = null
        if (uri != null && exportData != null) {
            coroutineScope.launch {
                viewModel.setTransferBusy(true)
                try {
                    ScheduleFileHelper.writeZipToUri(
                        context = context,
                        uri = uri,
                        employeesWithShifts = exportData.employeesWithShifts,
                        dailyMetas = exportData.dailyMetas,
                        storeName = exportData.storeName
                    ).onSuccess { stats ->
                        val photoNote = when (stats.photoCount) {
                            0 -> ""
                            1 -> " (1 foto incluida)"
                            else -> " (${stats.photoCount} fotos incluidas)"
                        }
                        viewModel.notifyFeedback("Archivo .zip guardado correctamente$photoNote.")
                    }.onFailure { error ->
                        viewModel.notifyFeedback(error.message ?: "No se pudo guardar el archivo.")
                    }
                } finally {
                    viewModel.setTransferBusy(false)
                }
            }
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                viewModel.setTransferBusy(true)
                try {
                    ScheduleFileHelper.readImportFromUri(context, uri)
                        .onSuccess { staged -> viewModel.setPendingImport(staged) }
                        .onFailure { error ->
                            viewModel.notifyFeedback(
                                error.message ?: "No se pudo leer el archivo seleccionado."
                            )
                        }
                } finally {
                    viewModel.setTransferBusy(false)
                }
            }
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeFeedbackMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            !uiState.hasProfile -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Configurá tu perfil en Inicio para ver tus datos por quincena, mes y respaldo.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                val monthTitle = uiState.selectedMonth
                    .format(monthFormatter)
                    .replaceFirstChar { it.titlecase(spanishLocale) }

                val monthTotalMinutes = uiState.monthSummary.totalMinutes
                val firstShare = if (monthTotalMinutes > 0L) {
                    uiState.firstFortnight.totalMinutes.toFloat() / monthTotalMinutes.toFloat()
                } else {
                    0f
                }
                val secondShare = if (monthTotalMinutes > 0L) {
                    uiState.secondFortnight.totalMinutes.toFloat() / monthTotalMinutes.toFloat()
                } else {
                    0f
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Encabezado con ícono de Historial de Modificaciones arriba a la derecha (sin texto)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Datos",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = onNavigateToHistory) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = "Historial de modificaciones",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Tarjetón unificado "Compartir y Guardar Datos"
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Compartir y Guardar Datos",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Guardá en un archivo tus Gráficas (con fotos incluidas) para compartir en WhatsApp o como Copia de Seguridad.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showShareDialog = true },
                                    enabled = !uiState.isTransferBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FileUpload,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Exportar",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { openFileLauncher.launch(arrayOf("*/*")) },
                                    enabled = !uiState.isTransferBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FileDownload,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Importar",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (uiState.isTransferBusy) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = "Procesando archivo...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Tutorial del tarjetón Compartir y Guardar Datos
                    if (showBackupTutorial) {
                        TutorialTipCard(
                            icon = Icons.Outlined.FileUpload,
                            title = "Compartir y Guardar Datos",
                            message = "Tocá 'Exportar' para enviar o guardar en un archivo .zip tus horarios, los del equipo y las fotos de las gráficas. Tocá 'Importar' para cargar un archivo guardado (.zip o .json) y restaurar todo al instante.",
                            onDismissClick = {
                                onboardingPreferences.dismissTip(
                                    legajo = currentUserLegajo,
                                    tip = TutorialTip.STATS_BACKUP_CARD
                                )
                            }
                        )
                    }

                    // Selector de mes
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { viewModel.previousMonth() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Mes anterior"
                            )
                        }
                        Text(
                            text = monthTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(onClick = { viewModel.nextMonth() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Mes siguiente"
                            )
                        }
                    }

                    if (uiState.selectedMonth != currentMonth) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            TextButton(onClick = { viewModel.goToCurrentMonth() }) {
                                Text("Volver al mes actual")
                            }
                        }
                    }

                    // Tarjeta Total del Mes
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "Total mensual",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = ShiftHoursCalculator.formatDuration(uiState.monthSummary.totalMinutes),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatMiniMetric(
                                    label = "Días trabajados",
                                    value = uiState.monthSummary.workedDays.toString()
                                )
                                StatMiniMetric(
                                    label = "Francos (Off)",
                                    value = uiState.monthSummary.offDays.toString()
                                )
                                StatMiniMetric(
                                    label = "Promedio / horario",
                                    value = ShiftHoursCalculator.formatDuration(uiState.averageMinutesPerWorkedDay)
                                )
                            }
                        }
                    }

                    // 1.ª y 2.ª Quincena unificadas en un solo tarjetón
                    CombinedFortnightsCard(
                        firstSummary = uiState.firstFortnight,
                        firstShare = firstShare,
                        secondSummary = uiState.secondFortnight,
                        secondShare = secondShare,
                        monthLength = uiState.selectedMonth.lengthOfMonth()
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                }

                // Diálogo unificado de Compartir (WhatsApp / Guardar en el teléfono)
                if (showShareDialog) {
                    AlertDialog(
                        onDismissRequest = { showShareDialog = false },
                        title = { Text("Compartir horarios (.zip)") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Se guardarán tus horarios, los horarios de equipo y las fotos de las gráficas disponibles en un único archivo .zip.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Button(
                                    onClick = {
                                        showShareDialog = false
                                        coroutineScope.launch {
                                            viewModel.setTransferBusy(true)
                                            try {
                                                val exportData = viewModel.prepareUnifiedExport()
                                                if (exportData == null) {
                                                    viewModel.notifyFeedback("No hay datos disponibles para compartir.")
                                                    return@launch
                                                }
                                                ScheduleFileHelper.exportZipToCacheFile(
                                                    context = context,
                                                    fileName = exportData.fileName,
                                                    employeesWithShifts = exportData.employeesWithShifts,
                                                    dailyMetas = exportData.dailyMetas,
                                                    storeName = exportData.storeName
                                                ).onSuccess { (zipFile, _) ->
                                                    try {
                                                        val intent = ScheduleFileHelper.createShareZipIntent(
                                                            context = context,
                                                            zipFile = zipFile
                                                        )
                                                        context.startActivity(intent)
                                                    } catch (_: ActivityNotFoundException) {
                                                        viewModel.notifyFeedback(
                                                            "No se encontró una app para compartir archivos."
                                                        )
                                                    }
                                                }.onFailure { error ->
                                                    viewModel.notifyFeedback(
                                                        error.message ?: "No se pudo crear el archivo .zip."
                                                    )
                                                }
                                            } finally {
                                                viewModel.setTransferBusy(false)
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Compartir por WhatsApp / Apps")
                                }

                                OutlinedButton(
                                    onClick = {
                                        showShareDialog = false
                                        coroutineScope.launch {
                                            val exportData = viewModel.prepareUnifiedExport()
                                            if (exportData == null) {
                                                viewModel.notifyFeedback("No hay datos disponibles para guardar.")
                                                return@launch
                                            }
                                            pendingExportData = exportData
                                            saveFileLauncher.launch(exportData.fileName)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Guardar archivo en el teléfono")
                                }
                            }
                        },
                        confirmButton = {},
                        dismissButton = {
                            TextButton(onClick = { showShareDialog = false }) {
                                Text("Cancelar")
                            }
                        }
                    )
                }

                // Confirmación unificada de Cargar Horas (.zip o .json)
                uiState.pendingImport?.let { data ->
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissPendingImport() },
                        title = { Text("Confirmar carga de horas") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Empleados en el archivo: ${data.teamResult.employees.size}")
                                Text("Horarios totales a cargar: ${data.teamResult.shifts.size}")
                                if (data.photoCount > 0) {
                                    Text("Fotos de gráficas incluidas: ${data.photoCount}")
                                } else if (!data.isZipArchive) {
                                    Text(
                                        text = "Archivo .json clásico (sin fotos). Tus fotos guardadas se conservarán.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = { viewModel.confirmPendingImport(context.applicationContext) }
                            ) {
                                Text("Cargar")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.dismissPendingImport() }) {
                                Text("Cancelar")
                            }
                        }
                    )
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
}

@Composable
private fun StatMiniMetric(
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CombinedFortnightsCard(
    firstSummary: PeriodSummary,
    firstShare: Float,
    secondSummary: PeriodSummary,
    secondShare: Float,
    monthLength: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FortnightSection(
                title = "1.ª Quincena",
                dateRangeLabel = "Días 1 al 15",
                summary = firstSummary,
                shareFraction = firstShare
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))

            FortnightSection(
                title = "2.ª Quincena",
                dateRangeLabel = "Días 16 al $monthLength",
                summary = secondSummary,
                shareFraction = secondShare
            )
        }
    }
}

@Composable
private fun FortnightSection(
    title: String,
    dateRangeLabel: String,
    summary: PeriodSummary,
    shareFraction: Float
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = dateRangeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = ShiftHoursCalculator.formatDuration(summary.totalMinutes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        LinearProgressIndicator(
            progress = { shareFraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp),
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Trabajados: ${summary.workedDays}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Francos (Off): ${summary.offDays}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}