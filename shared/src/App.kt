package com.ranjan.somiq

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.LocalPlatformContext
import com.ranjan.somiq.core.di.AppImageLoaderFactory
import com.ranjan.somiq.core.di.LocalAppImageLoader
import com.ranjan.somiq.core.presentation.snackbar.LocalSnackbar
import com.ranjan.somiq.navigation.AppNavigation
import com.ranjan.somiq.navigation.ChatUiProvider
import com.ranjan.somiq.navigation.LocalChatUiProvider
import com.ranjan.somiq.presentation.theme.MyApplicationTheme
import org.koin.compose.koinInject

@Composable
@Preview
fun App(
    chatUiProvider: ChatUiProvider? = null,
) {
    val context = LocalPlatformContext.current
    val imageLoaderFactory: AppImageLoaderFactory = koinInject()
    val imageLoader = remember(imageLoaderFactory, context) {
        imageLoaderFactory.create(context)
    }

    MyApplicationTheme {
        val snackbarHostState = remember { SnackbarHostState() }
        CompositionLocalProvider(
            LocalSnackbar provides snackbarHostState,
            LocalAppImageLoader provides imageLoader,
            LocalChatUiProvider provides chatUiProvider,
        ) {
            AppNavigation()
        }
    }
}