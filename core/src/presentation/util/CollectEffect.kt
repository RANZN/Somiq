package com.ranjan.somiq.core.presentation.util

import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ranjan.somiq.core.presentation.model.AppSnackbarDuration
import com.ranjan.somiq.core.presentation.model.resolve
import com.ranjan.somiq.core.presentation.snackbar.LocalSnackbar
import com.ranjan.somiq.core.presentation.viewmodel.BaseUiEffect
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import kotlinx.coroutines.launch

/**
 * Extension function on [BaseViewModel] to collect both screen-specific and common UI effects
 * in a lifecycle-aware manner.
 */
@Composable
fun <E : BaseUiEffect> BaseViewModel<*, E>.collectEffects(
    lifecycleState: Lifecycle.State = Lifecycle.State.STARTED,
    onEffect: suspend (E) -> Unit
) {
    val currentSnackbarHostState by rememberUpdatedState(LocalSnackbar.current)
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnEffect by rememberUpdatedState(onEffect)

    LaunchedEffect(this, lifecycleOwner, lifecycleState) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(lifecycleState) {
            launch {
                effect.collect { currentOnEffect(it) }
            }
            launch {
                commonEffect.collect { effect ->
                    when (effect) {
                        is BaseUiEffect.Common.ShowSnackbar -> {
                            currentSnackbarHostState.currentSnackbarData?.dismiss()
                            currentSnackbarHostState.showSnackbar(
                                message = effect.message.resolve(),
                                actionLabel = effect.actionLabel,
                                withDismissAction = effect.withDismissAction,
                                duration = effect.duration.toComposeDuration(effect.actionLabel),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Extension to map platform-agnostic [AppSnackbarDuration] to Compose's [SnackbarDuration].
 */
fun AppSnackbarDuration?.toComposeDuration(actionLabel: String?): SnackbarDuration {
    val finalDuration = this ?: AppSnackbarDuration.defaultFor(actionLabel)
    return when (finalDuration) {
        AppSnackbarDuration.SHORT -> SnackbarDuration.Short
        AppSnackbarDuration.LONG -> SnackbarDuration.Long
        AppSnackbarDuration.INDEFINITE -> SnackbarDuration.Indefinite
    }
}
