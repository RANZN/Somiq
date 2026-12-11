package com.ranjan.somiq.core.di

import coil3.PlatformContext
import okio.Path

expect fun imageCacheDirectory(context: PlatformContext): Path?
