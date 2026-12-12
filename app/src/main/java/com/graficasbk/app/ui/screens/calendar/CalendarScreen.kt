package com.graficasbk.app.ui.screens.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import com.graficasbk.app.ui.components.TutorialTipCard
import com.graficasbk.app.ui.theme.ShiftOffAccent
import com.graficasbk.app.ui.theme.ShiftWorkingAccent
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

private val weekDayHeaders = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    currentUserLegajo: String,
    onboardingPreferences: OnboardingPreferences,
    onNavigateToShiftEntry: (dateIso: String) -> Unit,
    onNavigateToTeam: (date: LocalDate) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()

    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", spanishLocale) }
    val fullDateFormatter = remember { DateTimeFormatter.ofPattern("EEEE d 'de' MMM, yyyy", spanishLocale) }
    val today = remember { LocalDate.now() }
    var armedDateForDoubleTap by remember { mutableStateOf<LocalDate?>(null) }

    val showEditCardTutorial = onboardingPreferences.isTipVisible(
        dismissed = dismissedTips,
        legajo = currentUserLegajo,
        tip = TutorialTip.CALENDAR_EDIT_CARD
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
                    text = "Configurá tu perfil en la pestaña Inicio para empezar a ver tu calendario.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        else -> {
            val monthTitle = uiState.currentMonth
                .format(monthFormatter)
                .replaceFirstChar { it.titlecase(spanishLocale) }

            val isCurrentMonth = uiState.currentMonth == YearMonth.from(today)

            val weeks = remember(uiState.currentMonth) {
                buildMonthWeeks(uiState.currentMonth)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Encabezado del mes + flechas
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

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = monthTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Mes: ${ShiftHoursCalculator.formatDuration(uiState.monthSummary.totalMinutes)} · " +
                                    "${uiState.monthSummary.workedDays} días · ${uiState.monthSummary.offDays} Off",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = { viewModel.nextMonth() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Mes siguiente"
                        )
                    }
                }

                if (!isCurrentMonth) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(onClick = { viewModel.goToToday() }) {
                            Text("Volver al mes actual")
                        }
                    }
                }

                // Tarjeta con la grilla mensual
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            weekDayHeaders.forEach { dayName ->
                                Text(
                                    text = dayName,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        weeks.forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                week.forEach { date ->
                                    if (date == null) {
                                        Spacer(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                        )
                                    } else {
                                        val shift = uiState.shiftsByDate[date]
                                        CalendarDayCell(
                                            date = date,
                                            shift = shift,
                                            isToday = date == today,
                                            isSelected = date == uiState.selectedDate,
                                            isFuture = date.isAfter(today),
                                            onClick = {
                                                if (armedDateForDoubleTap == date) {
                                                    armedDateForDoubleTap = null
                                                    onNavigateToShiftEntry(date.toString())
                                                } else {
                                                    viewModel.selectDate(date)
                                                    armedDateForDoubleTap = date
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalendarLegendItem(color = ShiftWorkingAccent, label = "Trabajado")
                            CalendarLegendItem(color = MaterialTheme.colorScheme.primary, label = "Por trabajar")
                            CalendarLegendItem(color = ShiftOffAccent, label = "Franco (Off)")
                        }
                    }
                }

                // 2do tarjetón: visible únicamente en días con horario ya cargado (exclusivo para editar)
                val existingShift = uiState.selectedDayShift
                if (existingShift != null) {
                    if (showEditCardTutorial) {
                        TutorialTipCard(
                            icon = Icons.Outlined.Edit,
                            title = "Editar horario y ver equipo",
                            message = "Esta tarjeta aparece cuando el día ya tiene horario cargado. Podés tocar 'Editar horario' para modificarlo, o el ícono de grupo a la derecha para ver el equipo de ese día.",
                            onDismissClick = {
                                onboardingPreferences.dismissTip(
                                    legajo = currentUserLegajo,
                                    tip = TutorialTip.CALENDAR_EDIT_CARD
                                )
                            }
                        )
                    }

                    SelectedDayDetailCard(
                        selectedDate = uiState.selectedDate,
                        shift = existingShift,
                        today = today,
                        fullDateFormatter = fullDateFormatter,
                        spanishLocale = spanishLocale,
                        onEditClick = {
                            onNavigateToShiftEntry(uiState.selectedDate.toString())
                        },
                        onOpenTeamClick = {
                            onNavigateToTeam(uiState.selectedDate)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    shift: WorkShift?,
    isToday: Boolean,
    isSelected: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        shift == null -> Color.Transparent
        shift.status == ShiftStatus.OFF -> ShiftOffAccent.copy(alpha = 0.14f)
        isFuture -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
        else -> ShiftWorkingAccent.copy(alpha = 0.15f)
    }

    val badgeColor = when {
        shift == null -> Color.Transparent
        shift.status == ShiftStatus.OFF -> ShiftOffAccent
        isFuture -> MaterialTheme.colorScheme.primary
        else -> ShiftWorkingAccent
    }

    val badgeText = when {
        shift == null -> null
        shift.status == ShiftStatus.OFF -> "Off"
        else -> formatCompactDuration(ShiftHoursCalculator.calculateShiftMinutes(shift))
    }

    val border = when {
        isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        else -> null
    }

    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )

            if (badgeText != null) {
                Text(
                    text = badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeColor,
                    maxLines = 1
                )
            } else {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun CalendarLegendItem(
    color: Color,
    label: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SelectedDayDetailCard(
    selectedDate: LocalDate,
    shift: WorkShift,
    today: LocalDate,
    fullDateFormatter: DateTimeFormatter,
    spanishLocale: Locale,
    onEditClick: () -> Unit,
    onOpenTeamClick: () -> Unit
) {
    val dateLabel = selectedDate
        .format(fullDateFormatter)
        .replaceFirstChar { it.titlecase(spanishLocale) }

    val dayTag = when {
        selectedDate == today -> "Hoy"
        selectedDate.isAfter(today) -> "Próximo"
        else -> "Pasado"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = dayTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = ShiftHoursCalculator.formatShiftSummary(shift),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (shift.status == ShiftStatus.WORKING) {
                    MaterialTheme.colorScheme.primary
                } else {
                    ShiftOffAccent
                }
            )

            val isOvernight = shift.status == ShiftStatus.WORKING &&
                    shift.startTime != null &&
                    shift.endTime != null &&
                    shift.endTime.isBefore(shift.startTime)

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Gráfica v${shift.scheduleVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isOvernight) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Horario nocturno",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onEditClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Editar horario",
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onOpenTeamClick,
                    modifier = Modifier.weight(0.3f),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = "Ver equipo de este día",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun buildMonthWeeks(month: YearMonth): List<List<LocalDate?>> {
    val firstDay = month.atDay(1)
    val leadingEmpty = firstDay.dayOfWeek.value - 1
    val totalDays = month.lengthOfMonth()

    val cells = buildList {
        repeat(leadingEmpty) { add(null) }
        for (day in 1..totalDays) {
            add(month.atDay(day))
        }
        while (size % 7 != 0) {
            add(null)
        }
    }
    return cells.chunked(7)
}

private fun formatCompactDuration(totalMinutes: Long): String {
    val safe = totalMinutes.coerceAtLeast(0L)
    val hours = safe / 60L
    val minutes = safe % 60L
    return when {
        hours == 0L && minutes == 0L -> "0h"
        hours == 0L -> "${minutes}m"
        minutes == 0L -> "${hours}h"
        else -> "${hours}h${minutes.toString().padStart(2, '0')}"
    }
}