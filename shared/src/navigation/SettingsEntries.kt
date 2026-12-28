package com.ranjan.somiq.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.ranjan.somiq.auth.domain.usecase.LogoutUseCase
import com.ranjan.somiq.core.platform.isDesktop
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_back
import com.ranjan.somiq.core.resources.logout
import com.ranjan.somiq.core.resources.settings_title
import com.ranjan.somiq.navigation.AppNavGraph.OnBoarding
import com.ranjan.somiq.navigation.AppNavGraph.Settings
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
fun EntryProviderScope<NavKey>.settingEntries(backStack: NavBackStack<NavKey>) {
    entry<Settings> {
        val logoutUseCase = koinInject<LogoutUseCase>()
        val coroutineScope = rememberCoroutineScope()
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                if (isDesktop) {
                    TopAppBar(
                        title = { Text(stringResource(Res.string.settings_title)) },
                        navigationIcon = {
                            IconButton(onClick = { backStack.removeLastOrNull() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(Res.string.action_back),
                                )
                            }
                        },
                    )
                }
            },
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            logoutUseCase.invoke()
                            backStack.clear()
                            backStack.add(OnBoarding.Login)
                        }
                    }
                ) {
                    Text(stringResource(Res.string.logout))
                }
            }
        }
    }
}
