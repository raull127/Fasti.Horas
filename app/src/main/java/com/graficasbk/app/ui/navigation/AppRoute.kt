package com.graficasbk.app.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Calendar : AppRoute

    @Serializable
    data object Team : AppRoute

    @Serializable
    data object Stats : AppRoute

    @Serializable
    data object History : AppRoute

    @Serializable
    data class ShiftEntry(val initialDateIso: String? = null) : AppRoute

    @Serializable
    data object About : AppRoute

    @Serializable
    data object Profile : AppRoute

    @Serializable
    data object Accounts : AppRoute

    @Serializable
    data object Options : AppRoute

    @Serializable
    data object Tutorials : AppRoute

    @Serializable
    data object SavedSchedules : AppRoute

    @Serializable
    data class SalaryCalculator(val initialYearMonthIso: String? = null) : AppRoute


}