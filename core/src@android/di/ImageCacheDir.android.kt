package com.ranjan.somiq.core.di

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toOkioPath

actual fun imageCacheDirectory(context: PlatformContext): Path? =
    context.cacheDir.resolve("somiq_image_cache").toOkioPath()
