package com.ranjan.somiq.profile.ui

import androidx.lifecycle.viewModelScope
import com.ranjan.somiq.core.domain.sync.CachePolicy
import com.ranjan.somiq.core.presentation.error.toAppError
import com.ranjan.somiq.core.presentation.viewmodel.BaseViewModel
import com.ranjan.somiq.feed.domain.usecase.GetBookmarkedPostsUseCase
import com.ranjan.somiq.feed.domain.usecase.GetMyStoriesUseCase
import com.ranjan.somiq.feed.domain.usecase.GetPostsByUserUseCase
import com.ranjan.somiq.profile.domain.usecase.GetProfileUseCase
import com.ranjan.somiq.profile.domain.usecase.LoadOwnProfileUseCase
import com.ranjan.somiq.profile.ui.ProfileContract.Effect
import com.ranjan.somiq.profile.ui.ProfileContract.Intent
import com.ranjan.somiq.profile.ui.ProfileContract.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val getProfileUseCase: GetProfileUseCase,
    private val getPostsByUserUseCase: GetPostsByUserUseCase,
    private val getMyStoriesUseCase: GetMyStoriesUseCase,
    private val getBookmarkedPostsUseCase: GetBookmarkedPostsUseCase,
    private val loadOwnProfileUseCase: LoadOwnProfileUseCase
) : BaseViewModel<Intent, Effect>() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()
    private var userId: String? = null
    private var userPostsObserverJob: Job? = null

    init {
        viewModelScope.launch {
            getBookmarkedPostsUseCase.bookmarkedPostsFlow.collect { saved ->
                _uiState.update { it.copy(savedPosts = saved) }
            }
        }
    }

    private fun observeUserPosts(profileUserId: String) {
        userPostsObserverJob?.cancel()
        userPostsObserverJob = viewModelScope.launch {
            getPostsByUserUseCase.observeUserPosts(profileUserId).collect { posts ->
                _uiState.update { it.copy(myPosts = posts) }
            }
        }
    }

    override fun onIntent(intent: Intent) {
        viewModelScope.launch {
            when (intent) {
                is Intent.LoadProfile -> loadProfile(intent.userId)
                is Intent.RefreshProfile -> refreshProfile()
                is Intent.SetAppBarConfig -> _uiState.update {
                    it.copy(showAppBar = intent.show, appBarTitle = intent.title)
                }
                is Intent.SelectTab -> _uiState.update { it.copy(selectedTab = intent.tab) }
                is Intent.ClearError -> _uiState.update { it.copy(error = null) }
                is Intent.Retry -> {
                    _uiState.update { it.copy(error = null) }
                    loadProfile(forceRefresh = true)
                }
                Intent.Setting -> emitEffect(Effect.NavigateToSettings)
            }
        }
    }

    private suspend fun loadProfile(
        targetUserId: String? = this.userId,
        forceRefresh: Boolean = false,
    ) {
        if (!forceRefresh && this.userId == targetUserId && uiState.value.profile != null) return
        this.userId = targetUserId
        _uiState.update { it.copy(isLoading = true, error = null) }
        fetchProfileAndCollections(
            targetUserId = targetUserId,
            forceRefresh = forceRefresh,
            isRefresh = false,
        )
    }

    private suspend fun refreshProfile() {
        _uiState.update { it.copy(refreshing = true, error = null) }
        fetchProfileAndCollections(
            targetUserId = userId,
            forceRefresh = true,
            isRefresh = true,
        )
    }

    private suspend fun fetchProfileAndCollections(
        targetUserId: String?,
        forceRefresh: Boolean,
        isRefresh: Boolean,
    ) {
        val result = if (targetUserId == null) loadOwnProfileUseCase() else getProfileUseCase(targetUserId)
        result.fold(
            onSuccess = { profile ->
                _uiState.update {
                    it.copy(
                        profile = profile,
                        isLoading = if (isRefresh) it.isLoading else false,
                        refreshing = if (isRefresh) false else it.refreshing,
                        error = null,
                    )
                }
                loadCollections(
                    profileUserId = profile.user.id,
                    includeOwnExtras = targetUserId == null,
                    policy = if (forceRefresh) CachePolicy.NetworkOnly else CachePolicy.CacheFirst(),
                )
            },
            onFailure = { error ->
                val fallback = if (isRefresh) {
                    ProfileContract.ScreenError.RefreshProfileFailed
                } else {
                    ProfileContract.ScreenError.LoadProfileFailed
                }
                val appError = error.toAppError(fallback)
                _uiState.update {
                    it.copy(
                        isLoading = if (isRefresh) it.isLoading else false,
                        refreshing = if (isRefresh) false else it.refreshing,
                        error = appError,
                    )
                }
                if (isRefresh) showSnackbar(appError)
            }
        )
    }

    private suspend fun loadCollections(
        profileUserId: String,
        includeOwnExtras: Boolean,
        policy: CachePolicy,
    ) = coroutineScope {
        observeUserPosts(profileUserId)
        launch { getPostsByUserUseCase(profileUserId, policy = policy) }
        if (includeOwnExtras) {
            launch {
                getMyStoriesUseCase().getOrElse { emptyList() }.let { stories ->
                    _uiState.update { it.copy(myStories = stories) }
                }
            }
            launch { getBookmarkedPostsUseCase(policy = policy) }
        }
    }
}
