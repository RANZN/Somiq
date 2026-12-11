@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ranjan.somiq.core.di

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

actual fun imageCacheDirectory(context: PlatformContext): Path? {
    val cacheDir = NSFileManager.defaultManager.URLForDirectory(
        directory = NSCachesDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )?.path ?: return null
    return "$cacheDir/somiq_image_cache".toPath()
}
