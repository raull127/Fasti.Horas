package com.graficasbk.app.ui.screens.stats

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.export.ScheduleFileHelper
import com.graficasbk.app.data.export.StagedScheduleImport
import com.graficasbk.app.data.preferences.SalaryPreferences
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.calculator.MonthlySalaryBreakdown
import com.graficasbk.app.domain.calculator.SalaryCalculator
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.DailyScheduleMeta
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.PeriodSummary
import com.graficasbk.app.domain.model.WorkShift
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

data class PreparedExportData(
    val fileName: String,
    val storeName: String,
    val employeesWithShifts: List<Pair<EmployeeProfile, List<WorkShift>>>,
    val dailyMetas: List<DailyScheduleMeta>
)

data class StatsUiState(
    val isLoading: Boolean = true,
    val hasProfile: Boolean = false,
    val profileLegajo: String = "",
    val selectedMonth: YearMonth = YearMonth.now(),
    val monthSummary: PeriodSummary = PeriodSummary(0L, 0, 0),
    val firstFortnight: PeriodSummary = PeriodSummary(0L, 0, 0),
    val secondFortnight: PeriodSummary = PeriodSummary(0L, 0, 0),
    val salaryBreakdown: MonthlySalaryBreakdown? = null,
    val hasSalaryConfigured: Boolean = false,
    val pendingImport: StagedScheduleImport? = null,
    val isTransferBusy: Boolean = false,
    val feedbackMessage: String? = null
) {
    val averageMinutesPerWorkedDay: Long
        get() = if (monthSummary.workedDays > 0) {
            monthSummary.totalMinutes / monthSummary.workedDays
        } else {
            0L
        }
}

private data class StatsTransferUiState(
    val pendingImport: StagedScheduleImport?,
    val feedbackMessage: String?,
    val isTransferBusy: Boolean
)

class StatsViewModel(
    private val repository: ScheduleRepository,
    private val salaryPreferences: SalaryPreferences
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val pendingImportState = MutableStateFlow<StagedScheduleImport?>(null)
    private val feedbackMessageState = MutableStateFlow<String?>(null)
    private val isTransferBusyState = MutableStateFlow(false)

    private val transferState = combine(
        pendingImportState,
        feedbackMessageState,
        isTransferBusyState
    ) { pending, feedback, isBusy ->
        StatsTransferUiState(
            pendingImport = pending,
            feedbackMessage = feedback,
            isTransferBusy = isBusy
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<StatsUiState> = repository.observeCurrentUser()
        .flatMapLatest { profile ->
            if (profile == null) {
                flowOf(StatsUiState(isLoading = false, hasProfile = false))
            } else {
                combine(
                    repository.observeShiftsForEmployee(profile.legajo),
                    selectedMonth,
                    salaryPreferences.config,
                    transferState
                ) { shifts, month, salaryConfig, transfer ->
                    val salaryBreakdown = SalaryCalculator.calculateForMonth(
                        shifts = shifts,
                        yearMonth = month,
                        config = salaryConfig
                    )
                    StatsUiState(
                        isLoading = false,
                        hasProfile = true,
                        profileLegajo = profile.legajo,
                        selectedMonth = month,
                        monthSummary = ShiftHoursCalculator.summarizeMonth(shifts, month),
                        firstFortnight = ShiftHoursCalculator.summarizeFirstFortnight(shifts, month),
                        secondFortnight = ShiftHoursCalculator.summarizeSecondFortnight(shifts, month),
                        salaryBreakdown = salaryBreakdown,
                        hasSalaryConfigured = salaryConfig.hourlyRate > 0.0,
                        pendingImport = transfer.pendingImport,
                        isTransferBusy = transfer.isTransferBusy,
                        feedbackMessage = transfer.feedbackMessage
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StatsUiState(isLoading = true)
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

    fun setTransferBusy(busy: Boolean) {
        isTransferBusyState.value = busy
    }

    suspend fun prepareUnifiedExport(): PreparedExportData? {
        val profile = repository.getCurrentUser() ?: return null
        val allSchedules = repository.getAllTeamSchedules().ifEmpty {
            listOf(profile to repository.getAllShiftsForEmployee(profile.legajo))
        }
        val dailyMetas = repository.getAllDailyMetas()
        val fileName = ScheduleFileHelper.buildSuggestedFileName(
            legajo = profile.legajo,
            extension = "zip"
        )
        return PreparedExportData(
            fileName = fileName,
            storeName = profile.storeName,
            employeesWithShifts = allSchedules,
            dailyMetas = dailyMetas
        )
    }

    fun setPendingImport(staged: StagedScheduleImport) {
        if (uiState.value.profileLegajo.isBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                SchedulePhotoStorage.deleteDirectorySafely(staged.stagingDir)
            }
            return
        }
        val previousDir = pendingImportState.value?.stagingDir
        pendingImportState.value = staged
        if (previousDir != null && previousDir != staged.stagingDir) {
            viewModelScope.launch(Dispatchers.IO) {
                SchedulePhotoStorage.deleteDirectorySafely(previousDir)
            }
        }
    }

    fun confirmPendingImport(appContext: Context) {
        val pending = pendingImportState.value ?: return
        pendingImportState.value = null
        isTransferBusyState.value = true

        viewModelScope.launch {
            try {
                ScheduleFileHelper.applyStagedImport(
                    appContext = appContext,
                    repository = repository,
                    staged = pending
                ).onSuccess { message ->
                    feedbackMessageState.value = message
                }.onFailure { error ->
                    feedbackMessageState.value = error.message ?: "No se pudieron guardar los horarios."
                }
            } finally {
                isTransferBusyState.value = false
            }
        }
    }

    fun dismissPendingImport() {
        val pendingDir = pendingImportState.value?.stagingDir
        pendingImportState.value = null
        if (pendingDir != null) {
            viewModelScope.launch(Dispatchers.IO) {
                SchedulePhotoStorage.deleteDirectorySafely(pendingDir)
            }
        }
    }

    fun notifyFeedback(message: String) {
        feedbackMessageState.value = message
    }

    fun consumeFeedbackMessage() {
        feedbackMessageState.value = null
    }

    override fun onCleared() {
        val pendingDir = pendingImportState.value?.stagingDir
        pendingImportState.value = null
        SchedulePhotoStorage.deleteDirectorySafely(pendingDir)
        super.onCleared()
    }

    companion object {
        fun factory(
            repository: ScheduleRepository,
            salaryPreferences: SalaryPreferences
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StatsViewModel(repository, salaryPreferences) as T
                }
            }
    }
}