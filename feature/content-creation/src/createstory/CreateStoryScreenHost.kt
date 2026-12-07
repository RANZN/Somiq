package com.ranjan.somiq.createstory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.core.presentation.util.collectEffects
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CreateStoryScreenHost(
    onBack: () -> Unit,
) {
    val viewModel: CreateStoryViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    viewModel.collectEffects { effect ->
        when (effect) {
            is CreateStoryContract.Effect.StorySuccess -> onBack()
            is CreateStoryContract.Effect.NavigateBack -> onBack()
        }
    }
    CreateStoryScreen(
        state = state,
        onIntent = viewModel::handleIntent,
    )
}
