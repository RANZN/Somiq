package com.ranjan.somiq.navigation

import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect

object AppNavigationContract {
    sealed interface Effect : BaseUiEffect {
        data object NavigateToLogin : Effect
    }
}
