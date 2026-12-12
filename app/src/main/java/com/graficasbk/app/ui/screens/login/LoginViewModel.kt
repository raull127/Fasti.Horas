package com.graficasbk.app.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.domain.model.EmployeeProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LoginUiState(
    val registeredAccounts: List<EmployeeProfile> = emptyList(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

class LoginViewModel(
    private val repository: ScheduleRepository
) : ViewModel() {

    private val isSubmitting = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<LoginUiState> = combine(
        repository.observeRegisteredAccounts(),
        isSubmitting,
        errorMessage
    ) { accounts, submitting, error ->
        LoginUiState(
            registeredAccounts = accounts,
            isSubmitting = submitting,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LoginUiState()
    )

    fun loginOrRegister(legajo: String, fullName: String) {
        if (isSubmitting.value) return
        viewModelScope.launch {
            isSubmitting.value = true
            errorMessage.value = null
            repository.loginOrRegisterUser(legajo, fullName)
                .onFailure { error ->
                    errorMessage.value = error.message ?: "No se pudo iniciar sesión."
                }
            isSubmitting.value = false
        }
    }

    fun quickLogin(legajo: String) {
        if (isSubmitting.value) return
        viewModelScope.launch {
            isSubmitting.value = true
            errorMessage.value = null
            val ok = repository.switchToRegisteredUser(legajo)
            if (!ok) {
                errorMessage.value = "No se encontró el usuario seleccionado."
            }
            isSubmitting.value = false
        }
    }

    fun removeAccount(legajo: String) {
        viewModelScope.launch {
            repository.removeRegisteredAccount(legajo)
        }
    }

    fun consumeError() {
        errorMessage.value = null
    }

    companion object {
        fun factory(repository: ScheduleRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LoginViewModel(repository) as T
                }
            }
    }
}