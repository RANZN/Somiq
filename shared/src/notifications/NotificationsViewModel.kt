package com.ranjan.somiq.notifications

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.app.home.domain.repository.NotificationRepository
import com.ranjan.somiq.app.home.domain.usecase.GetNotificationsUseCase
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.notifications.NotificationsContract.Effect
import com.ranjan.somiq.notifications.NotificationsContract.Intent
import com.ranjan.somiq.notifications.NotificationsContract.ScreenError
import com.ranjan.somiq.notifications.NotificationsContract.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotificationsViewModel(
    private val getNotificationsUseCase: GetNotificationsUseCase,
    private val notificationRepository: NotificationRepository,
) : BaseViewModel<Intent, Effect>() {

    val uiState: StateFlow<UiState>
        field = MutableStateFlow(UiState())

    init {
        handleIntent(Intent.LoadNotifications)
        handleIntent(Intent.LoadUnreadCount)
    }

    override fun onIntent(intent: Intent) {
        when (intent) {
            Intent.LoadNotifications -> loadNotifications()
            Intent.LoadUnreadCount -> loadUnreadCount()
            is Intent.MarkAsRead -> markAsRead(intent.notificationId)
            Intent.MarkAllAsRead -> markAllAsRead()
            Intent.Refresh -> {
                loadNotifications()
                loadUnreadCount()
            }
            Intent.NavigateBack -> emitEffect(Effect.NavigateBack)
        }
    }

    private fun loadNotifications() {
        uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            getNotificationsUseCase().fold(
                onSuccess = { notifications ->
                    uiState.update {
                        it.copy(
                            notifications = notifications,
                            isLoading = false,
                        )
                    }
                },
                onFailure = { error ->
                    val appError = error.toAppError(ScreenError.LoadNotificationsFailed)
                    uiState.update { it.copy(isLoading = false, error = appError) }
                    showSnackbar(appError)
                },
            )
        }
    }

    private fun loadUnreadCount() {
        viewModelScope.launch {
            notificationRepository.getUnreadCount().fold(
                onSuccess = { count ->
                    uiState.update { it.copy(unreadCount = count) }
                },
                onFailure = { },
            )
        }
    }

    private fun markAsRead(notificationId: String) {
        viewModelScope.launch {
            notificationRepository.markAsRead(notificationId).fold(
                onSuccess = {
                    loadNotifications()
                    loadUnreadCount()
                },
                onFailure = { error ->
                    showSnackbar(error.toAppError(ScreenError.MarkNotificationReadFailed))
                },
            )
        }
    }

    private fun markAllAsRead() {
        viewModelScope.launch {
            notificationRepository.markAllAsRead().fold(
                onSuccess = {
                    loadNotifications()
                    loadUnreadCount()
                },
                onFailure = { error ->
                    showSnackbar(error.toAppError(ScreenError.MarkAllNotificationsReadFailed))
                },
            )
        }
    }
}
