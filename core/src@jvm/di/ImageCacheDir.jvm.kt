package com.ranjan.somiq.core.di

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toOkioPath
import java.io.File

actual fun imageCacheDirectory(context: PlatformContext): Path? =
    File(System.getProperty("java.io.tmpdir"), "somiq_image_cache").toOkioPath()
