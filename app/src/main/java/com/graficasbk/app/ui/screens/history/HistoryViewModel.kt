package com.graficasbk.app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.domain.model.ModificationLog
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val isLoading: Boolean = true,
    val logs: List<ModificationLog> = emptyList()
)

class HistoryViewModel(
    private val repository: ScheduleRepository
) : ViewModel() {

    val uiState: StateFlow<HistoryUiState> = repository.observeModificationLogs()
        .map { logs ->
            HistoryUiState(
                isLoading = false,
                logs = logs
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HistoryUiState(isLoading = true)
        )

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearModificationLogs()
        }
    }

    companion object {
        fun factory(repository: ScheduleRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HistoryViewModel(repository) as T
                }
            }
    }
}