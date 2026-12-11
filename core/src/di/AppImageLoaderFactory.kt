package com.ranjan.somiq.core.di

import androidx.compose.runtime.staticCompositionLocalOf
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import io.ktor.client.HttpClient
import kotlin.concurrent.Volatile

@OptIn(ExperimentalCoilApi::class)
class AppImageLoaderFactory(
    private val httpClient: HttpClient
) {
    @Volatile
    private var cachedLoader: ImageLoader? = null

    fun create(context: PlatformContext): ImageLoader {
        cachedLoader?.let { return it }
        return ImageLoader.Builder(context)
            .components {
                add(KtorNetworkFetcherFactory(httpClient))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                imageCacheDirectory(context)?.let { dir ->
                    DiskCache.Builder()
                        .directory(dir)
                        .maxSizeBytes(DISK_CACHE_MAX_BYTES)
                        .build()
                }
            }
            .networkCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(CROSSFADE_MILLIS)
            .build()
            .also { cachedLoader = it }
    }

    private companion object {
        const val MEMORY_CACHE_PERCENT = 0.25
        const val DISK_CACHE_MAX_BYTES = 200L * 1024L * 1024L
        const val CROSSFADE_MILLIS = 250
    }
}

val LocalAppImageLoader = staticCompositionLocalOf<ImageLoader> {
    error("No AppImageLoader provided")
}
