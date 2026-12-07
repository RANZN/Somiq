package com.ranjan.somiq.editpost.di

import com.ranjan.somiq.editpost.EditPostViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val editPostViewModelModule = module {
    viewModel { parameters ->
        EditPostViewModel(
            postId = parameters.get(),
            feedRepository = get(),
            getPostUseCase = get(),
            updatePostUseCase = get(),
            deletePostUseCase = get(),
        )
    }
}
