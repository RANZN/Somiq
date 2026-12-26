package com.ranjan.somiq.core.di

import com.ranjan.somiq.core.data.network.HttpClientEngineFactory
import com.ranjan.somiq.core.data.network.IosHttpClientEngineFactory
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModules: Module
    get() = module {
        single<HttpClientEngineFactory> { IosHttpClientEngineFactory() }
    }