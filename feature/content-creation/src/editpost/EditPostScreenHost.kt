package com.ranjan.somiq.editpost

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranjan.somiq.core.presentation.util.collectEffects
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun EditPostScreenHost(
    postId: String,
    onBack: () -> Unit,
    onPostDeleted: () -> Unit = onBack,
) {
    val viewModel: EditPostViewModel = koinViewModel(parameters = { parametersOf(postId) })
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(postId) {
        viewModel.handleIntent(EditPostContract.Intent.Load)
    }

    viewModel.collectEffects { effect ->
        when (effect) {
            EditPostContract.Effect.EditSuccess -> onBack()
            EditPostContract.Effect.DeleteSuccess -> onPostDeleted()
            EditPostContract.Effect.NavigateBack -> onBack()
        }
    }

    EditPostScreen(
        state = state,
        onIntent = viewModel::handleIntent,
    )
}
