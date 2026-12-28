package com.ranjan.somiq.core.di

import android.content.Context
import com.chuckerteam.chucker.api.ChuckerInterceptor
import com.ranjan.somiq.core.data.network.AndroidHttpClientEngineFactory
import com.ranjan.somiq.core.data.network.HttpClientEngineFactory
import com.ranjan.somiq.core.platform.AndroidMediaPicker
import com.ranjan.somiq.core.platform.MediaPicker
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

actual val platformModules
    get() = module {
        single<ChuckerInterceptor> {
            ChuckerInterceptor.Builder(get<Context>()).build()
        }
        single<HttpClientEngineFactory> {
            AndroidHttpClientEngineFactory(chuckerInterceptor = get())
        }
        singleOf(::AndroidMediaPicker) bind MediaPicker::class
    }