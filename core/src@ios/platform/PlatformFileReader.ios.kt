package com.ranjan.somiq.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dataWithContentsOfURL
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
actual fun readUriToBytes(uri: String): ByteArray? {
    val data = if (uri.startsWith("file://", ignoreCase = true)) {
        NSURL.URLWithString(uri)?.let { NSData.dataWithContentsOfURL(it) }
    } else {
        NSData.dataWithContentsOfFile(uri)
    } ?: return null

    val length = data.length.toInt()
    if (length == 0) return ByteArray(0)
    val bytes = ByteArray(length)
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), data.bytes, data.length)
    }
    return bytes
}
