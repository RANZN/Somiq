package com.ranjan.somiq.core.di

import android.content.Context
import com.chuckerteam.chucker.api.ChuckerInterceptor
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
        singleOf(::AndroidMediaPicker) bind MediaPicker::class
    }