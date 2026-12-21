package com.graficasbk.app.ui.screens.stats

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.data.export.ScheduleFileHelper
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.domain.calculator.SalaryCalculator
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.PeriodSummary
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.components.TutorialBulletItem
import com.graficasbk.app.ui.components.TutorialTipCard
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    currentUserLegajo: String,
    onboardingPreferences: OnboardingPreferences,
    onNavigateToHistory: () -> Unit,
    onNavigateToSavedSchedules: () -> Unit = {},
    onNavigateToSalaryCalculator: (String) -> Unit = {},
    onNavigateBack: () -> Unit = {}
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

    AtmosphericGlowBox(
        origin = GlowOrigin.TOP_LEFT,
        intensity = GlowIntensity.SUBTLE,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = "Datos",
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver a Inicio"
                        )
                    }
                },
                actions = {
                    if (!uiState.isLoading && uiState.hasProfile && uiState.selectedMonth != currentMonth) {
                        Surface(
                            onClick = { viewModel.goToCurrentMonth() },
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
                                    text = "Mes actual",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    IconButton(onClick = onNavigateToHistory) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Historial de modificaciones",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
                windowInsets = WindowInsets(0, 0, 0, 0)
            )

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

                    val today = remember { LocalDate.now() }
                    val monthLength = uiState.selectedMonth.lengthOfMonth()
                    val isFirstFortnightHighlighted = if (uiState.selectedMonth == currentMonth) {
                        today.dayOfMonth <= 15
                    } else {
                        uiState.firstFortnight.totalMinutes > 0L &&
                                uiState.firstFortnight.totalMinutes >= uiState.secondFortnight.totalMinutes
                    }
                    val isSecondFortnightHighlighted = if (uiState.selectedMonth == currentMonth) {
                        today.dayOfMonth >= 16
                    } else {
                        uiState.secondFortnight.totalMinutes > uiState.firstFortnight.totalMinutes
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1) Selector de mes centrado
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

                        // 2) Tarjeta unificada: 1.ª Quincena + 2.ª Quincena + Total mensual + 3 métricas
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FortnightSummaryTile(
                                    title = "1.ª Quincena",
                                    rangeLabel = "1–15",
                                    summary = uiState.firstFortnight,
                                    isHighlighted = isFirstFortnightHighlighted
                                )

                                FortnightSummaryTile(
                                    title = "2.ª Quincena",
                                    rangeLabel = "16–$monthLength",
                                    summary = uiState.secondFortnight,
                                    isHighlighted = isSecondFortnightHighlighted
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total mensual",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = ShiftHoursCalculator.formatDuration(uiState.monthSummary.totalMinutes),
                                        style = FastiMonoStyles.display,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    StatMiniMetric(
                                        label = "Días trabajados",
                                        value = uiState.monthSummary.workedDays.toString(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatMiniMetric(
                                        label = "Francos (Off)",
                                        value = uiState.monthSummary.offDays.toString(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatMiniMetric(
                                        label = "Promedio / horario",
                                        value = ShiftHoursCalculator.formatDuration(uiState.averageMinutesPerWorkedDay),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // 3) Tarjeta "Cálculo de Salario (BETA)"
                        Card(
                            onClick = { onNavigateToSalaryCalculator(uiState.selectedMonth.toString()) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Payments,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = buildAnnotatedString {
                                                append("Cálculo de Salario ")
                                                withStyle(
                                                    SpanStyle(
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                ) {
                                                    append("(BETA)")
                                                }
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Abrir Cálculo de Salario",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                val salary = uiState.salaryBreakdown
                                if (uiState.hasSalaryConfigured && salary != null) {
                                    val firstNet = salary.firstFortnight.estimatedNet.roundToLong().toDouble()
                                    val secondNet = salary.secondFortnight.estimatedNet.roundToLong().toDouble()
                                    val monthlyNet = firstNet + secondNet
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        SalaryPreviewColumn(
                                            amount = SalaryCalculator.formatPesos(monthlyNet),
                                            label = "Mensual",
                                            isPrimary = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        SalaryPreviewColumn(
                                            amount = SalaryCalculator.formatPesos(firstNet),
                                            label = "Primera",
                                            isPrimary = false,
                                            modifier = Modifier.weight(1f)
                                        )
                                        SalaryPreviewColumn(
                                            amount = SalaryCalculator.formatPesos(secondNet),
                                            label = "Segunda",
                                            isPrimary = false,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Tocá para configurar tu valor por hora, horas nocturnas y adicionales.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // 4) Tarjeta unificada: "Compartir y Guardar Datos" + "Gráficas Guardadas"
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Compartir y Guardar Datos",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Enviá tus horarios y fotos por WhatsApp o guardá una copia de seguridad.",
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
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FileUpload,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Exportar",
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = { openFileLauncher.launch(arrayOf("*/*")) },
                                            enabled = !uiState.isTransferBusy,
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FileDownload,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Importar",
                                                color = MaterialTheme.colorScheme.onSurface,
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

                                HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onNavigateToSavedSchedules)
                                        .padding(horizontal = 18.dp, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoLibrary,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Gráficas Guardadas",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Ver fechas guardadas, fotos y borrar varias a la vez",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Abrir Gráficas Guardadas",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Tutorial del tarjetón Compartir y Guardar Datos
                        if (showBackupTutorial) {
                            TutorialTipCard(
                                icon = Icons.Outlined.FileUpload,
                                title = "Compartir y guardar datos",
                                bullets = listOf(
                                    TutorialBulletItem(
                                        icon = Icons.Outlined.FileUpload,
                                        label = "Exportar",
                                        description = "enviá tus horarios y fotos en un .zip o guardalo en el teléfono."
                                    ),
                                    TutorialBulletItem(
                                        icon = Icons.Outlined.FileDownload,
                                        label = "Importar",
                                        description = "cargá un archivo .zip o .json para restaurar todo al instante."
                                    ),
                                    TutorialBulletItem(
                                        icon = Icons.Outlined.PhotoLibrary,
                                        label = "Gráficas Guardadas",
                                        description = "administrá tus fechas guardadas o borrá varias a la vez."
                                    )
                                ),
                                onDismissClick = {
                                    onboardingPreferences.dismissTip(
                                        legajo = currentUserLegajo,
                                        tip = TutorialTip.STATS_BACKUP_CARD
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                    }

                    // Diálogo unificado de Exportar (WhatsApp / Guardar en el teléfono)
                    if (showShareDialog) {
                        AlertDialog(
                            onDismissRequest = { showShareDialog = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            title = { Text("Exportar horarios (.zip)") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Se guardarán tus horarios, los horarios de equipo y las fotos de las planillas disponibles en un único archivo .zip.",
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
                                        shape = RoundedCornerShape(999.dp),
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
                                        shape = RoundedCornerShape(999.dp),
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

                    // Confirmación unificada de Importar (.zip o .json)
                    uiState.pendingImport?.let { data ->
                        AlertDialog(
                            onDismissRequest = { viewModel.dismissPendingImport() },
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            title = { Text("Confirmar carga de horas") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Empleados en el archivo: ${data.teamResult.employees.size}")
                                    Text("Horarios totales a cargar: ${data.teamResult.shifts.size}")
                                    if (data.photoCount > 0) {
                                        Text("Fotos de planillas incluidas: ${data.photoCount}")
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
private fun FortnightSummaryTile(
    title: String,
    rangeLabel: String,
    summary: PeriodSummary,
    isHighlighted: Boolean
) {
    val hasHours = summary.totalMinutes > 0L

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = FastiTheme.colors.surfaceContainerLow,
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isHighlighted) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "· $rangeLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "${summary.workedDays} trab. · ${summary.offDays} off",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = ShiftHoursCalculator.formatDuration(summary.totalMinutes),
                    style = FastiMonoStyles.large,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isHighlighted -> MaterialTheme.colorScheme.primary
                        hasHours -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun SalaryPreviewColumn(
    amount: String,
    label: String,
    isPrimary: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = amount,
            style = FastiMonoStyles.small,
            fontWeight = FontWeight.Bold,
            color = if (isPrimary) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun StatMiniMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = value,
            style = FastiMonoStyles.medium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}