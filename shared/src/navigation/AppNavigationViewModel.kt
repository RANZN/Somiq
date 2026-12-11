package com.ranjan.somiq.navigation

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.auth.domain.usecase.ObserveLoginStatusUseCase
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.core.presentation.viewmodel.NoIntent
import com.ranjan.somiq.navigation.AppNavigationContract.Effect
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class AppNavigationViewModel(
    private val observeLoginStatus: ObserveLoginStatusUseCase,
) : BaseViewModel<NoIntent, Effect>() {

    init {
        viewModelScope.launch {
            observeLoginStatus()
                .dropWhile { isLoggedIn -> !isLoggedIn }
                .filter { isLoggedIn -> !isLoggedIn }
                .collect {
                    emitEffect(Effect.NavigateToLogin)
                }
        }
    }

    override fun onIntent(intent: NoIntent) = Unit
}
