package com.ranjan.somiq.createpost

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.core.presentation.util.collectEffects
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CreatePostScreenHost(
    onBack: () -> Unit,
) {
    val viewModel: CreatePostViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    viewModel.collectEffects { effect ->
        when (effect) {
            is CreatePostContract.Effect.PostSuccess -> onBack()
            is CreatePostContract.Effect.NavigateBack -> onBack()
        }
    }
    CreatePostScreen(
        state = state,
        onIntent = viewModel::handleIntent,
    )
}
