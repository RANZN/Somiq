package com.ranjan.somiq.app.postDetail.di

import com.ranjan.somiq.app.postDetail.ui.PostDetailViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val postDetailModule = module {
    viewModel { parameters ->
        PostDetailViewModel(
            postId = parameters.get(),
            getPostUseCase = get(),
            getPostLikesUseCase = get(),
            toggleLikeUseCase = get(),
            toggleBookmarkUseCase = get(),
            getCommentsUseCase = get(),
            createCommentUseCase = get(),
            toggleCommentLikeUseCase = get(),
            deletePostUseCase = get(),
            feedRepository = get(),
            authStateManager = get(),
        )
    }
}
