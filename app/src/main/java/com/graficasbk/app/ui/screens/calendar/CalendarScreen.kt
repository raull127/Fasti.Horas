package com.graficasbk.app.ui.screens.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.outlined.Today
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.components.TutorialTipCard
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.material.icons.outlined.EditCalendar
import com.graficasbk.app.ui.components.TutorialBulletItem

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
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    var armedDateForDoubleTap by remember { mutableStateOf<LocalDate?>(null) }

    val showEditCardTutorial = onboardingPreferences.isTipVisible(
        dismissed = dismissedTips,
        legajo = currentUserLegajo,
        tip = TutorialTip.CALENDAR_EDIT_CARD
    )

    AtmosphericGlowBox(
        origin = GlowOrigin.TOP_CENTER,
        intensity = GlowIntensity.PRIMARY,
        modifier = Modifier.fillMaxSize()
    ) {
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

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Encabezado del mes + flechas
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                armedDateForDoubleTap = null
                                viewModel.previousMonth()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Mes anterior"
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = monthTitle,
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "Mes: ${ShiftHoursCalculator.formatDuration(uiState.monthSummary.totalMinutes)} · " +
                                        "${uiState.monthSummary.workedDays} días · ${uiState.monthSummary.offDays} Off",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = {
                                armedDateForDoubleTap = null
                                viewModel.nextMonth()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Mes siguiente"
                            )
                        }
                    }

                    // Tarjeta con la grilla mensual (con swipe horizontal para cambiar de mes)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                var totalDragX = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { totalDragX = 0f },
                                    onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                                    onDragEnd = {
                                        when {
                                            totalDragX <= -swipeThresholdPx -> {
                                                armedDateForDoubleTap = null
                                                viewModel.nextMonth()
                                            }
                                            totalDragX >= swipeThresholdPx -> {
                                                armedDateForDoubleTap = null
                                                viewModel.previousMonth()
                                            }
                                        }
                                        totalDragX = 0f
                                    },
                                    onDragCancel = { totalDragX = 0f }
                                )
                            },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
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

                            HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                            AnimatedContent(
                                targetState = uiState,
                                contentKey = { it.currentMonth },
                                transitionSpec = {
                                    val dir = if (targetState.currentMonth >= initialState.currentMonth) 1 else -1
                                    (slideInHorizontally(animationSpec = tween(220)) { width ->
                                        (width * 0.25f * dir).toInt()
                                    } + fadeIn(animationSpec = tween(200)))
                                        .togetherWith(
                                            slideOutHorizontally(animationSpec = tween(180)) { width ->
                                                (-width * 0.25f * dir).toInt()
                                            } + fadeOut(animationSpec = tween(160))
                                        )
                                },
                                label = "calendarMonthSlide"
                            ) { monthState ->
                                val monthWeeks = remember(monthState.currentMonth) {
                                    buildMonthWeeks(monthState.currentMonth)
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    monthWeeks.forEach { week ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            week.forEach { date ->
                                                if (date == null) {
                                                    Spacer(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(54.dp)
                                                    )
                                                } else {
                                                    val shift = monthState.shiftsByDate[date]
                                                    CalendarDayCell(
                                                        date = date,
                                                        shift = shift,
                                                        isToday = date == today,
                                                        isSelected = date == monthState.selectedDate,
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
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            HorizontalDivider(color = FastiTheme.colors.outlineVariant)
                            Spacer(modifier = Modifier.height(2.dp))

                            // Leyenda: Trabajado = Naranja terracota · Asignado = Verde · Franco (Off) = Gris
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CalendarLegendItem(
                                    color = FastiTheme.colors.onWorkedContainer,
                                    label = "Trabajado"
                                )
                                CalendarLegendItem(
                                    color = FastiTheme.colors.onAssignedContainer,
                                    label = "Asignado"
                                )
                                CalendarLegendItem(
                                    color = FastiTheme.colors.onOffContainer,
                                    label = "Franco (Off)"
                                )
                            }
                        }
                    }

                    // Botón píldora debajo del calendario cuando estás en otro mes
                    if (!isCurrentMonth) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                onClick = {
                                    armedDateForDoubleTap = null
                                    viewModel.goToToday()
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Today,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Volver al mes actual",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // 2do tarjetón: visible únicamente en días con horario ya cargado
                    val existingShift = uiState.selectedDayShift
                    if (existingShift != null) {
                        if (showEditCardTutorial) {
                            TutorialTipCard(
                                icon = Icons.Outlined.EditCalendar,
                                title = "Opciones del día",
                                message = "Cuando tocás un día con horario cargado, abajo podés:",
                                bullets = listOf(
                                    TutorialBulletItem(
                                        icon = Icons.Outlined.Edit,
                                        label = "Editar horario",
                                        description = "modificá tu horario de ese día."
                                    ),
                                    TutorialBulletItem(
                                        icon = Icons.Outlined.Groups,
                                        label = "Ver equipo",
                                        description = "mirá qué compañeros trabajan ese día."
                                    )
                                ),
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
    val colors = FastiTheme.colors

    // Trabajado (pasado/hoy) = Naranja terracota · Asignado (futuro) = Verde · Franco = Gris
    val containerColor = when {
        shift == null -> Color.Transparent
        shift.status == ShiftStatus.OFF -> colors.offContainer
        isFuture -> colors.assignedContainer
        else -> colors.workedContainer
    }

    val badgeColor = when {
        shift == null -> Color.Transparent
        shift.status == ShiftStatus.OFF -> colors.onOffContainer
        isFuture -> colors.onAssignedContainer
        else -> colors.onWorkedContainer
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
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 5.dp, horizontal = 2.dp),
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
                    style = FastiMonoStyles.xSmall,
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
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
                    shape = RoundedCornerShape(999.dp),
                    color = FastiTheme.colors.surfaceContainerHigh
                ) {
                    Text(
                        text = dayTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = ShiftHoursCalculator.formatShiftSummary(shift),
                style = FastiMonoStyles.large,
                color = if (shift.status == ShiftStatus.WORKING) {
                    MaterialTheme.colorScheme.primary
                } else {
                    FastiTheme.colors.onOffContainer
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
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
                    text = "Planilla v${shift.scheduleVersion}",
                    style = MaterialTheme.typography.labelMedium,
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

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onEditClick,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(0.58f)
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Editar horario",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onOpenTeamClick,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(0.42f)
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ver equipo",
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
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