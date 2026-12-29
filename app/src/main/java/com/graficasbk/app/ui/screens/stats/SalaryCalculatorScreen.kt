package com.graficasbk.app.ui.screens.stats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.domain.calculator.SalaryBreakdown
import com.graficasbk.app.domain.calculator.SalaryCalculator
import com.graficasbk.app.domain.calculator.SalaryConfig
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

private fun formatEditableNumber(value: Double): String {
    if (value <= 0.0) return "0"
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value)
            .trimEnd('0')
            .trimEnd('.')
            .replace('.', ',')
    }
}

private fun sanitizeDecimalInput(input: String, maxDigitsBeforeSep: Int = 8): String {
    val result = StringBuilder()
    var hasSeparator = false
    var digitsBefore = 0
    var digitsAfter = 0

    for (ch in input) {
        when {
            ch.isDigit() -> {
                if (!hasSeparator) {
                    if (digitsBefore < maxDigitsBeforeSep) {
                        result.append(ch)
                        digitsBefore++
                    }
                } else {
                    if (digitsAfter < 2) {
                        result.append(ch)
                        digitsAfter++
                    }
                }
            }
            (ch == ',' || ch == '.') && !hasSeparator -> {
                if (result.isEmpty()) result.append('0')
                result.append(',')
                hasSeparator = true
            }
        }
    }
    return result.toString()
}

private fun parseEditableDouble(text: String): Double {
    val normalized = text.trim().replace(',', '.')
    return normalized.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SalaryCalculatorScreen(
    viewModel: SalaryCalculatorViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", spanishLocale) }
    val shortDayFormatter = remember { DateTimeFormatter.ofPattern("EEE d", spanishLocale) }
    val currentMonth = remember { YearMonth.now() }

    var initializedFields by remember { mutableStateOf(false) }
    var hourlyRateText by remember { mutableStateOf("") }
    var nightRateText by remember { mutableStateOf("") }
    var holidayPercentText by remember { mutableStateOf("") }
    var seniorityPercentText by remember { mutableStateOf("") }
    var deductionsPercentText by remember { mutableStateOf("") }
    var showCalculationDetail by remember { mutableStateOf(false) }
    var showAdvancedVariables by remember { mutableStateOf(false) }
    var showHolidayDaysEditor by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading && !initializedFields) {
            val c = uiState.config
            hourlyRateText = if (c.hourlyRate > 0.0) formatEditableNumber(c.hourlyRate) else ""
            nightRateText = formatEditableNumber(c.nightHourlyRate)
            holidayPercentText = formatEditableNumber(c.holidayExtraPercent)
            seniorityPercentText = formatEditableNumber(c.seniorityPercent)
            deductionsPercentText = formatEditableNumber(c.deductionsPercent)
            initializedFields = true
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
                        text = "Cálculo de Salario",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                actions = {
                    if (!uiState.isLoading && uiState.hasProfile) {
                        if (uiState.selectedMonth != currentMonth) {
                            IconButton(onClick = { viewModel.goToCurrentMonth() }) {
                                Icon(
                                    imageVector = Icons.Outlined.Today,
                                    contentDescription = "Volver al mes actual",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Button(
                            onClick = { viewModel.saveConfig() },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .height(36.dp)
                        ) {
                            Text(
                                text = "Guardar",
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

            val breakdown = uiState.breakdown
            when {
                uiState.isLoading || breakdown == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                else -> {
                    val config = uiState.config
                    val monthly = breakdown.monthly
                    val first = breakdown.firstFortnight
                    val second = breakdown.secondFortnight

                    // Totales quincenales redondeados y su suma exacta para el Total Neto Mensual
                    val firstNetDisplay = first.estimatedNet.roundToLong().toDouble()
                    val secondNetDisplay = second.estimatedNet.roundToLong().toDouble()
                    val monthlyNetDisplay = firstNetDisplay + secondNetDisplay

                    val monthTitle = uiState.selectedMonth
                        .format(monthFormatter)
                        .replaceFirstChar { it.titlecase(spanishLocale) }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1) Selector de mes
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

                        // 2) Tarjeta desplegable de Valor por hora + resto de variables (arriba)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Siempre visible a primera vista: Valor por hora
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Valor por hora",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    SalaryRateInputBox(
                                        value = hourlyRateText,
                                        placeholder = "0",
                                        suffix = "/ hora",
                                        onValueChange = { raw ->
                                            val clean = sanitizeDecimalInput(raw)
                                            hourlyRateText = clean
                                            viewModel.updateHourlyRate(parseEditableDouble(clean))
                                        }
                                    )
                                }

                                // Botón desplegable para el resto de las variables
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = FastiTheme.colors.surfaceContainerLow,
                                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { showAdvancedVariables = !showAdvancedVariables }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Tune,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Text(
                                                text = if (showAdvancedVariables) {
                                                    "Ocultar adicionales y descuentos"
                                                } else {
                                                    "Más variables (nocturnas, feriados, descuentos)"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = if (showAdvancedVariables) {
                                                Icons.Outlined.ExpandLess
                                            } else {
                                                Icons.Outlined.ExpandMore
                                            },
                                            contentDescription = "Mostrar u ocultar variables",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = showAdvancedVariables) {
                                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                        HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                        // Valor hora nocturna (21:00 a 06:00)
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "Valor hora nocturna (21:00–06:00)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = if (monthly.nightMinutes > 0L) {
                                                        "Detectadas este mes: ${ShiftHoursCalculator.formatDuration(monthly.nightMinutes)} nocturnas"
                                                    } else {
                                                        "Adicional por cada hora trabajada entre 21h y 6h"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            SalaryRateInputBox(
                                                value = nightRateText,
                                                placeholder = "736,33",
                                                suffix = "/ hora noct.",
                                                onValueChange = { raw ->
                                                    val clean = sanitizeDecimalInput(raw)
                                                    nightRateText = clean
                                                    viewModel.updateNightHourlyRate(parseEditableDouble(clean))
                                                }
                                            )
                                        }

                                        HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                        // Recargo por feriados (editable en %, sin switch, default 150%)
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            SalaryPercentRow(
                                                title = "Recargo por feriados",
                                                subtitle = "Extra sobre hora normal (${config.country.displayName})",
                                                signPrefix = "+",
                                                value = holidayPercentText,
                                                onValueChange = { raw ->
                                                    val clean = sanitizeDecimalInput(raw, maxDigitsBeforeSep = 3)
                                                    holidayPercentText = clean
                                                    viewModel.updateHolidayExtraPercent(parseEditableDouble(clean))
                                                }
                                            )

                                            if (breakdown.workedDatesInMonth.isNotEmpty()) {
                                                val holidayWorkedCount = monthly.holidayWorkedDays
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = FastiTheme.colors.surfaceContainerLow,
                                                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable { showHolidayDaysEditor = !showHolidayDaysEditor }
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.CalendarMonth,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Text(
                                                                text = when (holidayWorkedCount) {
                                                                    0 -> "0 feriados trabajados · Tocar para ajustar"
                                                                    1 -> "1 feriado trabajado (${ShiftHoursCalculator.formatDuration(monthly.holidayMinutes)})"
                                                                    else -> "$holidayWorkedCount feriados trabajados (${ShiftHoursCalculator.formatDuration(monthly.holidayMinutes)})"
                                                                },
                                                                style = MaterialTheme.typography.labelMedium,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Icon(
                                                            imageVector = if (showHolidayDaysEditor) {
                                                                Icons.Outlined.ExpandLess
                                                            } else {
                                                                Icons.Outlined.ExpandMore
                                                            },
                                                            contentDescription = "Ajustar feriados del mes",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }

                                                AnimatedVisibility(visible = showHolidayDaysEditor) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text(
                                                            text = "Tocá tus días trabajados para marcar o quitar feriados (ej. puentes):",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        FlowRow(
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            breakdown.workedDatesInMonth.forEach { date ->
                                                                val isHoliday = date in breakdown.effectiveHolidays
                                                                val dayLabel = date.format(shortDayFormatter)
                                                                    .replaceFirstChar { it.titlecase(spanishLocale) }
                                                                FilterChip(
                                                                    selected = isHoliday,
                                                                    onClick = { viewModel.toggleHolidayDate(date) },
                                                                    label = {
                                                                        Text(
                                                                            text = dayLabel,
                                                                            style = MaterialTheme.typography.labelSmall
                                                                        )
                                                                    },
                                                                    colors = FilterChipDefaults.filterChipColors(
                                                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                                        selectedLabelColor = if (FastiTheme.colors.isDark) {
                                                                            MaterialTheme.colorScheme.primary
                                                                        } else {
                                                                            FastiTheme.colors.onWorkedContainer
                                                                        }
                                                                    )
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // Presentismo (Switch)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "Presentismo",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Suma 14% sobre el subtotal bruto",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(
                                                checked = config.attendanceEnabled,
                                                onCheckedChange = { viewModel.updateAttendanceEnabled(it) },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    uncheckedBorderColor = FastiTheme.colors.outlineVariant
                                                )
                                            )
                                        }

                                        // Antigüedad (+ %)
                                        SalaryPercentRow(
                                            title = "Antigüedad",
                                            subtitle = "Adicional por años trabajados",
                                            signPrefix = "+",
                                            value = seniorityPercentText,
                                            onValueChange = { raw ->
                                                val clean = sanitizeDecimalInput(raw, maxDigitsBeforeSep = 3)
                                                seniorityPercentText = clean
                                                viewModel.updateSeniorityPercent(parseEditableDouble(clean))
                                            }
                                        )

                                        // Descuentos (- %)
                                        SalaryPercentRow(
                                            title = "Descuentos",
                                            subtitle = "Aportes o retenciones",
                                            signPrefix = "-",
                                            value = deductionsPercentText,
                                            onValueChange = { raw ->
                                                val clean = sanitizeDecimalInput(raw, maxDigitsBeforeSep = 3)
                                                deductionsPercentText = clean
                                                viewModel.updateDeductionsPercent(parseEditableDouble(clean))
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // 3) Tarjeta Estimado mensual + 1.ª y 2.ª Quincena + Detalle del cálculo desplegable
                        Card(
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
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Estimado mensual",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = SalaryCalculator.formatPesos(monthlyNetDisplay),
                                            style = FastiMonoStyles.display,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        val hoursText = ShiftHoursCalculator.formatDuration(monthly.totalMinutes)
                                        val rateText = "${SalaryCalculator.formatRate(config.hourlyRate)}/h"
                                        Text(
                                            text = "$hoursText · $rateText",
                                            style = FastiMonoStyles.xSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (FastiTheme.colors.isDark) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                FastiTheme.colors.onWorkedContainer
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SalaryFortnightTile(
                                        title = "Primera Quincena",
                                        amountText = SalaryCalculator.formatPesos(firstNetDisplay),
                                        hoursText = "${ShiftHoursCalculator.formatDuration(first.totalMinutes)} trabajadas",
                                        modifier = Modifier.weight(1f)
                                    )
                                    SalaryFortnightTile(
                                        title = "Segunda Quincena",
                                        amountText = SalaryCalculator.formatPesos(secondNetDisplay),
                                        hoursText = "${ShiftHoursCalculator.formatDuration(second.totalMinutes)} trabajadas",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Botón desplegable "Detalle del cálculo" integrado en esta tarjeta
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = FastiTheme.colors.surfaceContainerLow,
                                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { showCalculationDetail = !showCalculationDetail }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ReceiptLong,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Text(
                                                text = "Detalle del cálculo",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = if (showCalculationDetail) {
                                                Icons.Outlined.ExpandLess
                                            } else {
                                                Icons.Outlined.ExpandMore
                                            },
                                            contentDescription = "Mostrar u ocultar detalle del cálculo",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = showCalculationDetail) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                        FortnightDetailSection(
                                            title = "Primera Quincena",
                                            totalLabel = "Total Primera Quincena",
                                            breakdown = first,
                                            netDisplay = firstNetDisplay,
                                            config = config
                                        )

                                        HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                        FortnightDetailSection(
                                            title = "Segunda Quincena",
                                            totalLabel = "Total Segunda Quincena",
                                            breakdown = second,
                                            netDisplay = secondNetDisplay,
                                            config = config
                                        )

                                        HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Total neto mensual",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${SalaryCalculator.formatPesos(firstNetDisplay)} + ${SalaryCalculator.formatPesos(secondNetDisplay)}",
                                                    style = FastiMonoStyles.xSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = SalaryCalculator.formatPesos(monthlyNetDisplay),
                                                style = FastiMonoStyles.medium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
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
private fun FortnightDetailSection(
    title: String,
    totalLabel: String,
    breakdown: SalaryBreakdown,
    netDisplay: Double,
    config: SalaryConfig
) {
    val rateDisplay = SalaryCalculator.formatRate(config.hourlyRate)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        SalaryDetailRow(
            label = "Horas normales (${ShiftHoursCalculator.formatDuration(breakdown.totalMinutes)} × $rateDisplay)",
            amount = SalaryCalculator.formatPesos(breakdown.basePay),
            amountColor = MaterialTheme.colorScheme.onSurface
        )

        if (breakdown.nightMinutes > 0L && config.nightHourlyRate > 0.0) {
            SalaryDetailRow(
                label = "Horas nocturnas (${ShiftHoursCalculator.formatDuration(breakdown.nightMinutes)} × ${SalaryCalculator.formatRate(config.nightHourlyRate)})",
                amount = "+${SalaryCalculator.formatPesos(breakdown.nightBonus)}",
                amountColor = MaterialTheme.colorScheme.primary
            )
        }

        if (breakdown.holidayMinutes > 0L && breakdown.holidayBonus > 0.0) {
            SalaryDetailRow(
                label = "Feriados (${ShiftHoursCalculator.formatDuration(breakdown.holidayMinutes)} · +${SalaryCalculator.formatPercent(config.holidayExtraPercent)})",
                amount = "+${SalaryCalculator.formatPesos(breakdown.holidayBonus)}",
                amountColor = MaterialTheme.colorScheme.primary
            )
        }

        if (breakdown.seniorityBonus > 0.0) {
            SalaryDetailRow(
                label = "Antigüedad (+${SalaryCalculator.formatPercent(config.seniorityPercent)})",
                amount = "+${SalaryCalculator.formatPesos(breakdown.seniorityBonus)}",
                amountColor = MaterialTheme.colorScheme.primary
            )
        }

        if (config.attendanceEnabled && breakdown.totalMinutes > 0L) {
            SalaryDetailRow(
                label = "Presentismo (+${SalaryCalculator.formatPercent(config.attendancePercent)})",
                amount = "+${SalaryCalculator.formatPesos(breakdown.attendanceBonus)}",
                amountColor = MaterialTheme.colorScheme.primary
            )
        }

        if (breakdown.deductionsAmount > 0.0) {
            SalaryDetailRow(
                label = "Descuentos (-${SalaryCalculator.formatPercent(config.deductionsPercent)})",
                amount = "-${SalaryCalculator.formatPesos(breakdown.deductionsAmount)}",
                amountColor = MaterialTheme.colorScheme.error
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = totalLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = SalaryCalculator.formatPesos(netDisplay),
                style = FastiMonoStyles.small,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SalaryFortnightTile(
    title: String,
    amountText: String,
    hoursText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = FastiTheme.colors.surfaceContainerLow,
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = amountText,
                style = FastiMonoStyles.medium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = hoursText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SalaryRateInputBox(
    value: String,
    placeholder: String,
    suffix: String,
    onValueChange: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = FastiTheme.colors.surfaceContainerLow,
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$",
                style = FastiMonoStyles.medium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = FastiMonoStyles.medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = FastiMonoStyles.medium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = suffix,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SalaryPercentRow(
    title: String,
    subtitle: String,
    signPrefix: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = FastiTheme.colors.surfaceContainerLow,
            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
            modifier = Modifier
                .width(106.dp)
                .height(38.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = signPrefix,
                    style = FastiMonoStyles.small,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = "0",
                            style = FastiMonoStyles.small,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = FastiMonoStyles.small.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = "%",
                    style = FastiMonoStyles.small,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SalaryDetailRow(
    label: String,
    amount: String,
    amountColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = amount,
            style = FastiMonoStyles.small,
            fontWeight = FontWeight.SemiBold,
            color = amountColor,
            maxLines = 1,
            softWrap = false
        )
    }
}