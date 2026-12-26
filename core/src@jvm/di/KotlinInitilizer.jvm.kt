package com.ranjan.somiq.core.di

import com.ranjan.somiq.core.data.network.HttpClientEngineFactory
import com.ranjan.somiq.core.data.network.JvmHttpClientEngineFactory
import com.ranjan.somiq.core.platform.JvmMediaPicker
import com.ranjan.somiq.core.platform.MediaPicker
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModules: Module
    get() = module {
        single<HttpClientEngineFactory> { JvmHttpClientEngineFactory() }
        single<MediaPicker> { JvmMediaPicker() }
    }