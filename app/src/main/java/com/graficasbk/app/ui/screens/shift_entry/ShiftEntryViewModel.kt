package com.graficasbk.app.ui.screens.shift_entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.preferences.ManualShiftStore
import com.graficasbk.app.data.remote.NoOpManualShiftStore
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.domain.calculator.RestPeriodChecker
import com.graficasbk.app.domain.calculator.RestPeriodViolation
import com.graficasbk.app.domain.calculator.ShiftDurationAlert
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import com.graficasbk.app.domain.ocr.BkScheduleParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

data class ShiftEntryUiState(
    val isLoading: Boolean = true,
    val hasProfile: Boolean = false,
    val employeeLegajo: String = "",
    val selectedDate: LocalDate = LocalDate.now(),
    val existingShiftFound: Boolean = false,
    val status: ShiftStatus = ShiftStatus.WORKING,
    val startTime: LocalTime = LocalTime.of(9, 0),
    val endTime: LocalTime = LocalTime.of(14, 0),
    val coverStore: String = "",
    val isSaving: Boolean = false
) {
    val calculatedMinutes: Long
        get() = if (status == ShiftStatus.WORKING) {
            ShiftHoursCalculator.calculateShiftMinutes(startTime, endTime)
        } else {
            0L
        }

    val isOvernightShift: Boolean
        get() = status == ShiftStatus.WORKING && endTime.isBefore(startTime)

    val isTimeRangeValid: Boolean
        get() = status == ShiftStatus.OFF || calculatedMinutes > 0L

    val canSave: Boolean
        get() = hasProfile && !isSaving && isTimeRangeValid
}

class ShiftEntryViewModel(
    private val repository: ScheduleRepository,
    initialDateIso: String?,
    private val manualShiftStore: ManualShiftStore = NoOpManualShiftStore
) : ViewModel() {

    private val initialDate: LocalDate = initialDateIso
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?: LocalDate.now()

    private val _uiState = MutableStateFlow(ShiftEntryUiState(selectedDate = initialDate))
    val uiState: StateFlow<ShiftEntryUiState> = _uiState.asStateFlow()

    init {
        loadForDate(initialDate)
    }

    fun selectDate(date: LocalDate) {
        loadForDate(date)
    }

    fun previousDay() {
        loadForDate(_uiState.value.selectedDate.minusDays(1))
    }

    fun nextDay() {
        loadForDate(_uiState.value.selectedDate.plusDays(1))
    }

    fun selectStatus(status: ShiftStatus) {
        _uiState.update { it.copy(status = status) }
    }

    fun selectStartTime(time: LocalTime) {
        _uiState.update { it.copy(startTime = time) }
    }

    fun selectEndTime(time: LocalTime) {
        _uiState.update { it.copy(endTime = time) }
    }

    fun updateCoverStore(value: String) {
        _uiState.update { it.copy(coverStore = value) }
    }

    fun saveShift(
        advanceToNextDay: Boolean,
        onCompleted: (
            message: String,
            restViolations: List<RestPeriodViolation>,
            durationAlerts: List<ShiftDurationAlert>
        ) -> Unit
    ) {
        val current = _uiState.value
        if (!current.canSave) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }

            val shift = WorkShift(
                date = current.selectedDate,
                employeeLegajo = current.employeeLegajo,
                status = current.status,
                startTime = if (current.status == ShiftStatus.WORKING) current.startTime else null,
                endTime = if (current.status == ShiftStatus.WORKING) current.endTime else null,
                storeName = if (current.status == ShiftStatus.WORKING) {
                    current.coverStore.trim().ifBlank { null }
                } else {
                    null
                },
                scheduleVersion = 1
            )

            repository.saveShift(shift, recordHistory = true)
            manualShiftStore.markManual(current.employeeLegajo, current.selectedDate)

            val allShifts = repository.getAllShiftsForEmployee(current.employeeLegajo)
            val triggeredViolations = RestPeriodChecker.findViolations(allShifts).filter {
                it.previousShift.date == current.selectedDate || it.nextShift.date == current.selectedDate
            }
            val triggeredDurationAlerts = RestPeriodChecker.findDurationAlerts(listOf(shift))

            if (advanceToNextDay) {
                val nextDate = current.selectedDate.plusDays(1)
                loadForDate(nextDate)
                onCompleted("Guardado · Ahora cargando el día siguiente", triggeredViolations, triggeredDurationAlerts)
            } else {
                _uiState.update { it.copy(isSaving = false, existingShiftFound = true) }
                onCompleted("Horario guardado", triggeredViolations, triggeredDurationAlerts)
            }
        }
    }

    fun deleteCurrentShift(onDeleted: () -> Unit) {
        val current = _uiState.value
        if (!current.hasProfile || !current.existingShiftFound) return

        viewModelScope.launch {
            repository.deleteShift(
                legajo = current.employeeLegajo,
                date = current.selectedDate,
                recordHistory = true
            )
            manualShiftStore.clearManual(current.employeeLegajo, current.selectedDate)
            loadForDate(current.selectedDate)
            onDeleted()
        }
    }

    private fun loadForDate(date: LocalDate) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, selectedDate = date) }
            val profile = repository.getCurrentUser()
            if (profile == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        hasProfile = false,
                        selectedDate = date,
                        isSaving = false
                    )
                }
                return@launch
            }

            val existing = repository.getShift(profile.legajo, date)
            val dailyMeta = repository.getDailyMeta(date)
            val referenceStore = dailyMeta?.storeName?.takeIf { it.isNotBlank() } ?: profile.storeName
            _uiState.update {
                if (existing != null) {
                    val existingCoverStore = if (existing.status == ShiftStatus.WORKING) {
                        existing.storeName
                            ?.trim()
                            ?.takeIf { it.isNotBlank() }
                            ?.takeIf { store ->
                                referenceStore.isBlank() ||
                                        BkScheduleParser.isDifferentStore(store, referenceStore)
                            }
                            .orEmpty()
                    } else {
                        ""
                    }
                    it.copy(
                        isLoading = false,
                        hasProfile = true,
                        employeeLegajo = profile.legajo,
                        selectedDate = date,
                        existingShiftFound = true,
                        status = existing.status,
                        startTime = existing.startTime ?: LocalTime.of(9, 0),
                        endTime = existing.endTime ?: LocalTime.of(14, 0),
                        coverStore = existingCoverStore,
                        isSaving = false
                    )
                } else {
                    it.copy(
                        isLoading = false,
                        hasProfile = true,
                        employeeLegajo = profile.legajo,
                        selectedDate = date,
                        existingShiftFound = false,
                        status = ShiftStatus.WORKING,
                        startTime = LocalTime.of(9, 0),
                        endTime = LocalTime.of(14, 0),
                        coverStore = "",
                        isSaving = false
                    )
                }
            }
        }
    }

    companion object {
        fun factory(
            repository: ScheduleRepository,
            initialDateIso: String?,
            manualShiftStore: ManualShiftStore = NoOpManualShiftStore
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ShiftEntryViewModel(repository, initialDateIso, manualShiftStore) as T
            }
        }
    }
}