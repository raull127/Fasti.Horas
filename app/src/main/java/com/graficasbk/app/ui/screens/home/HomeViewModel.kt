package com.graficasbk.app.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.preferences.NotificationPreferences
import com.graficasbk.app.data.preferences.NotificationSettings
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.domain.calculator.RestPeriodChecker
import com.graficasbk.app.domain.calculator.RestPeriodViolation
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.PeriodSummary
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import com.graficasbk.app.notifications.ShiftReminderScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import com.graficasbk.app.domain.calculator.ShiftDurationAlert


data class HomeWeekDayItem(
    val date: LocalDate,
    val shortDayLabel: String,
    val shift: WorkShift?,
    val isToday: Boolean
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val profile: EmployeeProfile? = null,
    val weekOffset: Int = 0,
    val weekTitle: String = "Esta semana",
    val weekRangeLabel: String = "",
    val weeklySummary: PeriodSummary = PeriodSummary(0L, 0, 0),
    val weekDays: List<HomeWeekDayItem> = emptyList(),
    val previousWeekLastDay: HomeWeekDayItem? = null,
    val nextWeekFirstDay: HomeWeekDayItem? = null,
    val currentFortnightMinutes: Long = 0L,
    val currentMonthMinutes: Long = 0L,
    val todayShift: WorkShift? = null,
    val nextUpcomingShift: WorkShift? = null,
    val upcomingRestViolations: List<RestPeriodViolation> = emptyList(),
    val upcomingDurationAlerts: List<ShiftDurationAlert> = emptyList(),
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val feedbackMessage: String? = null
) {
    val canGoPreviousWeek: Boolean
        get() = weekOffset > -HomeViewModel.MAX_WEEK_OFFSET

    val canGoNextWeek: Boolean
        get() = weekOffset < HomeViewModel.MAX_WEEK_OFFSET

    val totalAlertCount: Int
        get() = upcomingRestViolations.size + upcomingDurationAlerts.size
}

class HomeViewModel(
    private val repository: ScheduleRepository,
    private val notificationPreferences: NotificationPreferences
) : ViewModel() {

    private val spanishLocale = Locale.forLanguageTag("es-AR")
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", spanishLocale)
    private val weekDayLabels = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
    private val weekOffset = MutableStateFlow(0)
    private val feedbackMessageState = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<HomeUiState> = repository.observeCurrentUser()
        .flatMapLatest { profile ->
            if (profile == null) {
                flowOf(HomeUiState(isLoading = false, profile = null))
            } else {
                combine(
                    repository.observeShiftsForEmployee(profile.legajo),
                    weekOffset,
                    feedbackMessageState,
                    notificationPreferences.settings
                ) { shifts, offset, feedback, notifSettings ->
                    val today = LocalDate.now()
                    val referenceDate = today.plusWeeks(offset.toLong())
                    val monday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val sunday = monday.plusDays(6)
                    val weekLabel = "${monday.format(shortDateFormatter)} – ${sunday.format(shortDateFormatter)}"

                    val title = when (offset) {
                        0 -> "Esta semana"
                        1 -> "Próxima semana"
                        -1 -> "Semana pasada"
                        else -> if (offset > 1) "En $offset semanas" else "Hace ${-offset} semanas"
                    }

                    val shiftsByDate = shifts.associateBy { it.date }
                    val weekDays = (0L..6L).map { dayIndex ->
                        val date = monday.plusDays(dayIndex)
                        HomeWeekDayItem(
                            date = date,
                            shortDayLabel = weekDayLabels[dayIndex.toInt()],
                            shift = shiftsByDate[date],
                            isToday = date == today
                        )
                    }

                    val prevSundayDate = monday.minusDays(1)
                    val previousWeekLastDay = HomeWeekDayItem(
                        date = prevSundayDate,
                        shortDayLabel = weekDayLabels[6],
                        shift = shiftsByDate[prevSundayDate],
                        isToday = prevSundayDate == today
                    )

                    val nextMondayDate = sunday.plusDays(1)
                    val nextWeekFirstDay = HomeWeekDayItem(
                        date = nextMondayDate,
                        shortDayLabel = weekDayLabels[0],
                        shift = shiftsByDate[nextMondayDate],
                        isToday = nextMondayDate == today
                    )

                    val weeklySummary = ShiftHoursCalculator.summarizeWeek(shifts, referenceDate)
                    val currentMonth = YearMonth.from(today)
                    val currentMonthSummary = ShiftHoursCalculator.summarizeMonth(shifts, currentMonth)
                    val currentFortnightSummary = if (today.dayOfMonth <= 15) {
                        ShiftHoursCalculator.summarizeFirstFortnight(shifts, currentMonth)
                    } else {
                        ShiftHoursCalculator.summarizeSecondFortnight(shifts, currentMonth)
                    }

                    val todayShift = shiftsByDate[today]
                    val nextUpcoming = shifts
                        .filter { it.date.isAfter(today) && it.status == ShiftStatus.WORKING }
                        .minByOrNull { it.date }
                    val upcomingViolations = RestPeriodChecker.findUpcomingViolations(shifts, today)
                    val upcomingDurationAlerts = RestPeriodChecker.findUpcomingDurationAlerts(shifts, today)

                    HomeUiState(
                        isLoading = false,
                        profile = profile,
                        weekOffset = offset,
                        weekTitle = title,
                        weekRangeLabel = weekLabel,
                        weeklySummary = weeklySummary,
                        weekDays = weekDays,
                        previousWeekLastDay = previousWeekLastDay,
                        nextWeekFirstDay = nextWeekFirstDay,
                        currentFortnightMinutes = currentFortnightSummary.totalMinutes,
                        currentMonthMinutes = currentMonthSummary.totalMinutes,
                        todayShift = todayShift,
                        nextUpcomingShift = nextUpcoming,
                        upcomingRestViolations = upcomingViolations,
                        upcomingDurationAlerts = upcomingDurationAlerts,
                        notificationSettings = notifSettings,
                        feedbackMessage = feedback
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(isLoading = true)
        )

    fun previousWeek() {
        weekOffset.update { (it - 1).coerceAtLeast(-MAX_WEEK_OFFSET) }
    }

    fun nextWeek() {
        weekOffset.update { (it + 1).coerceAtMost(MAX_WEEK_OFFSET) }
    }

    fun resetToCurrentWeek() {
        weekOffset.value = 0
    }

    fun logout() {
        viewModelScope.launch {
            repository.logoutCurrentUser()
        }
    }

    fun setTodayReminderEnabled(context: Context, enabled: Boolean) {
        notificationPreferences.setTodayReminderEnabled(enabled)
        val settings = notificationPreferences.getCurrentSettings()
        if (enabled) {
            ShiftReminderScheduler.scheduleTodayReminder(
                context,
                settings.todayReminderHour,
                settings.todayReminderMinute
            )
            val timeText = "%02d:%02d".format(settings.todayReminderHour, settings.todayReminderMinute)
            feedbackMessageState.value = "Recordatorio de hoy activado a las $timeText."
        } else {
            ShiftReminderScheduler.cancelTodayReminder(context)
            feedbackMessageState.value = "Recordatorio de hoy desactivado."
        }
    }

    fun setTodayReminderTime(context: Context, hour: Int, minute: Int) {
        notificationPreferences.setTodayReminderTime(hour, minute)
        if (notificationPreferences.getCurrentSettings().todayReminderEnabled) {
            ShiftReminderScheduler.scheduleTodayReminder(context, hour, minute)
        }
        val timeText = "%02d:%02d".format(hour, minute)
        feedbackMessageState.value = "Hora del recordatorio de hoy: $timeText."
    }

    fun setTomorrowReminderEnabled(context: Context, enabled: Boolean) {
        notificationPreferences.setTomorrowReminderEnabled(enabled)
        val settings = notificationPreferences.getCurrentSettings()
        if (enabled) {
            ShiftReminderScheduler.scheduleTomorrowReminder(
                context,
                settings.tomorrowReminderHour,
                settings.tomorrowReminderMinute
            )
            val timeText = "%02d:%02d".format(settings.tomorrowReminderHour, settings.tomorrowReminderMinute)
            feedbackMessageState.value = "Recordatorio de mañana activado a las $timeText."
        } else {
            ShiftReminderScheduler.cancelTomorrowReminder(context)
            feedbackMessageState.value = "Recordatorio de mañana desactivado."
        }
    }

    fun setTomorrowReminderTime(context: Context, hour: Int, minute: Int) {
        notificationPreferences.setTomorrowReminderTime(hour, minute)
        if (notificationPreferences.getCurrentSettings().tomorrowReminderEnabled) {
            ShiftReminderScheduler.scheduleTomorrowReminder(context, hour, minute)
        }
        val timeText = "%02d:%02d".format(hour, minute)
        feedbackMessageState.value = "Hora del recordatorio de mañana: $timeText."
    }

    fun notifyFeedback(message: String) {
        feedbackMessageState.value = message
    }

    fun consumeFeedbackMessage() {
        feedbackMessageState.value = null
    }

    companion object {
        const val MAX_WEEK_OFFSET = 5

        fun factory(
            repository: ScheduleRepository,
            notificationPreferences: NotificationPreferences
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(repository, notificationPreferences) as T
            }
        }
    }
}