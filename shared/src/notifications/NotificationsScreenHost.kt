package com.ranjan.somiq.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.core.presentation.util.collectEffects
import com.ranjan.somiq.notifications.NotificationsContract.Effect
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun NotificationsScreenHost(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: NotificationsViewModel = koinViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    viewModel.collectEffects { effect ->
        when (effect) {
            Effect.NavigateBack -> onBackClick()
        }
    }

    NotificationsScreen(
        uiState = uiState,
        onIntent = viewModel::handleIntent,
        modifier = modifier,
    )
}
