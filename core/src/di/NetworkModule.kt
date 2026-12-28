package com.ranjan.somiq.core.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ranjan.somiq.core.data.local.AuthStateManager
import com.ranjan.somiq.core.data.local.AuthStateManagerImpl
import com.ranjan.somiq.core.data.local.DeviceIdProvider
import com.ranjan.somiq.core.data.local.DeviceIdProviderImpl
import com.ranjan.somiq.core.data.local.TokenStorage
import com.ranjan.somiq.core.data.local.TokenStorageImpl
import com.ranjan.somiq.core.data.local.createTokenDataStore
import com.ranjan.somiq.core.data.network.AuthRefreshApi
import com.ranjan.somiq.core.data.network.KtorAuthRefreshApi
import com.ranjan.somiq.core.data.network.SessionCleaner
import com.ranjan.somiq.core.data.network.SessionCleanerImpl
import com.ranjan.somiq.core.data.network.TokenProvider
import com.ranjan.somiq.core.data.network.TokenProviderImpl
import com.ranjan.somiq.core.data.network.TokenRefresher
import com.ranjan.somiq.core.data.network.TokenRefresherImpl
import com.ranjan.somiq.core.data.network.provideAuthHttpClient
import com.ranjan.somiq.core.data.network.provideImageHttpClient
import com.ranjan.somiq.core.data.network.provideNonAuthHttpClient
import com.ranjan.somiq.core.data.network.provideWebSocketHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.singleOf
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

val NonAuthClient = named("nonAuthClient")
val ImageClient = named("imageClient")
val WsClient = named("wsClient")

val networkModule = module {
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

    single<HttpClient>(NonAuthClient) {
        provideNonAuthHttpClient(engineFactory = get())
    }

    single<DataStore<Preferences>> { createTokenDataStore() }
    singleOf(::TokenStorageImpl) bind TokenStorage::class
    single<DeviceIdProvider> { DeviceIdProviderImpl(get()) }

    singleOf(::TokenProviderImpl) bind TokenProvider::class
    singleOf(::AuthStateManagerImpl) bind AuthStateManager::class
    singleOf(::SessionCleanerImpl) bind SessionCleaner::class

    single<AuthRefreshApi> {
        KtorAuthRefreshApi(nonAuthHttpClient = get(NonAuthClient))
    }

    single<TokenRefresher> {
        TokenRefresherImpl(
            tokenProvider = get(),
            sessionCleaner = get(),
            refreshApi = get(),
        )
    }

    single<HttpClient> {
        provideAuthHttpClient(
            tokenProvider = get(),
            tokenRefresher = get(),
            engineFactory = get(),
        )
    }

    single<HttpClient>(ImageClient) {
        provideImageHttpClient(engineFactory = get())
    }

    single<HttpClient>(WsClient) {
        provideWebSocketHttpClient(engineFactory = get())
    }

    single {
        AppImageLoaderFactory(
            httpClient = get(ImageClient)
        )
    }
}