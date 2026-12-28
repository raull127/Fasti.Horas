package com.graficasbk.app.ui.screens.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.preferences.DayNotesPreferences
import com.graficasbk.app.data.preferences.SalaryPreferences
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.holiday.HolidayCalendarRegistry
import com.graficasbk.app.domain.model.PeriodSummary
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

data class CalendarUiState(
    val isLoading: Boolean = true,
    val hasProfile: Boolean = false,
    val currentUserLegajo: String = "",
    val currentUserFullName: String = "",
    val currentMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val shiftsByDate: Map<LocalDate, WorkShift> = emptyMap(),
    val notesByDate: Map<LocalDate, String> = emptyMap(),
    val holidayDatesInMonth: Set<LocalDate> = emptySet(),
    val monthSummary: PeriodSummary = PeriodSummary(0L, 0, 0)
) {
    val selectedDayShift: WorkShift?
        get() = shiftsByDate[selectedDate]

    val selectedDayNote: String?
        get() = notesByDate[selectedDate]
}

class CalendarViewModel(
    private val repository: ScheduleRepository,
    private val dayNotesPreferences: DayNotesPreferences,
    private val salaryPreferences: SalaryPreferences
) : ViewModel() {

    private val currentMonth = MutableStateFlow(YearMonth.now())
    private val selectedDate = MutableStateFlow(LocalDate.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CalendarUiState> = repository.observeCurrentUser()
        .flatMapLatest { profile ->
            if (profile == null) {
                flowOf(CalendarUiState(isLoading = false, hasProfile = false))
            } else {
                combine(
                    repository.observeShiftsForEmployee(profile.legajo),
                    currentMonth,
                    selectedDate,
                    dayNotesPreferences.allNotes,
                    salaryPreferences.config
                ) { shifts, month, selected, notesSnapshot, salaryConfig ->
                    val effectiveHolidays = HolidayCalendarRegistry.resolveEffectiveHolidays(
                        country = salaryConfig.country,
                        yearMonth = month,
                        addedDates = salaryConfig.customHolidayDates,
                        removedDates = salaryConfig.excludedHolidayDates
                    )
                    CalendarUiState(
                        isLoading = false,
                        hasProfile = true,
                        currentUserLegajo = profile.legajo,
                        currentUserFullName = profile.fullName,
                        currentMonth = month,
                        selectedDate = selected,
                        shiftsByDate = shifts.associateBy { it.date },
                        notesByDate = dayNotesPreferences.notesForLegajo(notesSnapshot, profile.legajo),
                        holidayDatesInMonth = effectiveHolidays.keys,
                        monthSummary = ShiftHoursCalculator.summarizeMonth(shifts, month)
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CalendarUiState(isLoading = true)
        )

    fun previousMonth() {
        val targetMonth = currentMonth.value.minusMonths(1)
        currentMonth.value = targetMonth
        val today = LocalDate.now()
        selectedDate.value = if (YearMonth.from(today) == targetMonth) today else targetMonth.atDay(1)
    }

    fun nextMonth() {
        val targetMonth = currentMonth.value.plusMonths(1)
        currentMonth.value = targetMonth
        val today = LocalDate.now()
        selectedDate.value = if (YearMonth.from(today) == targetMonth) today else targetMonth.atDay(1)
    }

    fun goToToday() {
        val today = LocalDate.now()
        currentMonth.value = YearMonth.from(today)
        selectedDate.value = today
    }

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }

    fun saveNoteForSelectedDate(noteText: String) {
        val legajo = uiState.value.currentUserLegajo
        if (legajo.isBlank()) return
        dayNotesPreferences.saveNote(
            legajo = legajo,
            date = selectedDate.value,
            noteText = noteText
        )
    }

    fun deleteNoteForSelectedDate() {
        val legajo = uiState.value.currentUserLegajo
        if (legajo.isBlank()) return
        dayNotesPreferences.deleteNote(
            legajo = legajo,
            date = selectedDate.value
        )
    }

    companion object {
        fun factory(
            repository: ScheduleRepository,
            dayNotesPreferences: DayNotesPreferences,
            salaryPreferences: SalaryPreferences
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CalendarViewModel(
                        repository = repository,
                        dayNotesPreferences = dayNotesPreferences,
                        salaryPreferences = salaryPreferences
                    ) as T
                }
            }
    }
}