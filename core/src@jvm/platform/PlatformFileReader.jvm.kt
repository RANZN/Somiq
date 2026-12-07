package com.ranjan.somiq.core.platform

import java.net.URI
import java.nio.file.Files
import java.nio.file.Paths

actual fun readUriToBytes(uri: String): ByteArray? {
    return runCatching {
        val path = if (uri.startsWith("file:", ignoreCase = true)) {
            Paths.get(URI.create(uri))
        } else {
            Paths.get(uri)
        }

        Files.readAllBytes(path)
    }.getOrNull()
}