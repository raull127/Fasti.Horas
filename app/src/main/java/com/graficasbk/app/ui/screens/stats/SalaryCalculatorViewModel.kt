package com.graficasbk.app.ui.screens.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.preferences.SalaryPreferences
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.domain.calculator.MonthlySalaryBreakdown
import com.graficasbk.app.domain.calculator.SalaryCalculator
import com.graficasbk.app.domain.calculator.SalaryConfig
import com.graficasbk.app.domain.holiday.HolidayCalendarRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

data class SalaryCalculatorUiState(
    val isLoading: Boolean = true,
    val hasProfile: Boolean = false,
    val selectedMonth: YearMonth = YearMonth.now(),
    val config: SalaryConfig = SalaryConfig(),
    val breakdown: MonthlySalaryBreakdown? = null,
    val hasUnsavedChanges: Boolean = false,
    val feedbackMessage: String? = null
)

class SalaryCalculatorViewModel(
    private val repository: ScheduleRepository,
    private val salaryPreferences: SalaryPreferences,
    initialYearMonth: YearMonth = YearMonth.now()
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(initialYearMonth)
    private val draftConfig = MutableStateFlow(salaryPreferences.getCurrentConfig())
    private val feedbackMessage = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<SalaryCalculatorUiState> = repository.observeCurrentUser()
        .flatMapLatest { profile ->
            if (profile == null) {
                flowOf(SalaryCalculatorUiState(isLoading = false, hasProfile = false))
            } else {
                combine(
                    repository.observeShiftsForEmployee(profile.legajo),
                    selectedMonth,
                    draftConfig,
                    salaryPreferences.config,
                    feedbackMessage
                ) { shifts, month, draft, saved, feedback ->
                    val breakdown = SalaryCalculator.calculateForMonth(
                        shifts = shifts,
                        yearMonth = month,
                        config = draft
                    )
                    SalaryCalculatorUiState(
                        isLoading = false,
                        hasProfile = true,
                        selectedMonth = month,
                        config = draft,
                        breakdown = breakdown,
                        hasUnsavedChanges = draft != saved,
                        feedbackMessage = feedback
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SalaryCalculatorUiState(isLoading = true, selectedMonth = initialYearMonth)
        )

    fun previousMonth() {
        selectedMonth.value = selectedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedMonth.value = selectedMonth.value.plusMonths(1)
    }

    fun goToCurrentMonth() {
        selectedMonth.value = YearMonth.now()
    }

    fun updateHourlyRate(rate: Double) {
        draftConfig.update { it.copy(hourlyRate = rate.coerceAtLeast(0.0)) }
    }

    fun updateNightHourlyRate(rate: Double) {
        draftConfig.update { it.copy(nightHourlyRate = rate.coerceAtLeast(0.0)) }
    }

    fun updateHolidayExtraPercent(percent: Double) {
        draftConfig.update { it.copy(holidayExtraPercent = percent.coerceAtLeast(0.0)) }
    }

    fun updateAttendanceEnabled(enabled: Boolean) {
        draftConfig.update { it.copy(attendanceEnabled = enabled) }
    }

    fun updateSeniorityPercent(percent: Double) {
        draftConfig.update { it.copy(seniorityPercent = percent.coerceAtLeast(0.0)) }
    }

    fun updateDeductionsPercent(percent: Double) {
        draftConfig.update { it.copy(deductionsPercent = percent.coerceIn(0.0, 100.0)) }
    }

    /** Permite marcar un feriado puente/traslado adicional o desmarcar un feriado oficial para esa fecha. */
    fun toggleHolidayDate(date: LocalDate) {
        draftConfig.update { current ->
            val month = YearMonth.from(date)
            val officialHolidays = HolidayCalendarRegistry.holidaysForMonth(current.country, month)
            val isOfficial = date in officialHolidays
            val isCurrentlyHoliday = (isOfficial && date !in current.excludedHolidayDates) ||
                    (date in current.customHolidayDates)

            if (isCurrentlyHoliday) {
                current.copy(
                    customHolidayDates = current.customHolidayDates - date,
                    excludedHolidayDates = if (isOfficial) {
                        current.excludedHolidayDates + date
                    } else {
                        current.excludedHolidayDates
                    }
                )
            } else {
                current.copy(
                    excludedHolidayDates = current.excludedHolidayDates - date,
                    customHolidayDates = if (!isOfficial) {
                        current.customHolidayDates + date
                    } else {
                        current.customHolidayDates
                    }
                )
            }
        }
    }

    fun saveConfig() {
        salaryPreferences.saveConfig(draftConfig.value)
        feedbackMessage.value = "Configuración salarial guardada."
    }

    fun consumeFeedbackMessage() {
        feedbackMessage.value = null
    }

    companion object {
        fun factory(
            repository: ScheduleRepository,
            salaryPreferences: SalaryPreferences,
            initialYearMonthIso: String? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val initialMonth = initialYearMonthIso
                    ?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
                    ?: YearMonth.now()
                return SalaryCalculatorViewModel(
                    repository = repository,
                    salaryPreferences = salaryPreferences,
                    initialYearMonth = initialMonth
                ) as T
            }
        }
    }
}