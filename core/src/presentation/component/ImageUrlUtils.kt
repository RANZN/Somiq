package com.ranjan.somiq.core.presentation.component

import com.ranjan.somiq.core.consts.BASE_URL

internal fun normalizeImageUrl(
    rawUrl: String?,
    baseUrl: String = BASE_URL
): String? {
    val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val cleanBase = baseUrl.trimEnd('/')

    if (trimmed.startsWith("uploads/", ignoreCase = true) ||
        trimmed.startsWith("/uploads/", ignoreCase = true)
    ) {
        return "$cleanBase/${trimmed.trimStart('/')}"
    }

    if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("file:", ignoreCase = true) ||
        trimmed.startsWith("content:", ignoreCase = true) ||
        trimmed.startsWith("data:", ignoreCase = true)
    ) {
        return trimmed
    }

    if (trimmed.startsWith("/") || looksLikeWindowsPath(trimmed)) {
        val normalizedPath = trimmed.replace('\\', '/')
        return if (normalizedPath.startsWith("/")) {
            "file://$normalizedPath"
        } else {
            "file:///$normalizedPath"
        }
    }

    return "$cleanBase/${trimmed.trimStart('/')}"
}

internal fun stableImageCacheKey(resolvedUrl: String): String {
    if (!resolvedUrl.startsWith("http://", ignoreCase = true) &&
        !resolvedUrl.startsWith("https://", ignoreCase = true)
    ) {
        return resolvedUrl
    }
    val queryStart = resolvedUrl.indexOf('?')
    if (queryStart == -1) return resolvedUrl

    val base = resolvedUrl.substring(0, queryStart)
    val query = resolvedUrl.substring(queryStart + 1)
    val hasVolatileSignature = query.contains("X-Amz-", ignoreCase = true) ||
        query.contains("Signature=", ignoreCase = true) ||
        query.contains("Expires=", ignoreCase = true) ||
        query.contains("AWSAccessKeyId=", ignoreCase = true) ||
        base.contains("/_signed/", ignoreCase = true)

    return if (hasVolatileSignature) base else resolvedUrl
}

private fun looksLikeWindowsPath(path: String): Boolean {
    return path.length >= 3 &&
        path[0].isLetter() &&
        path[1] == ':' &&
        (path[2] == '\\' || path[2] == '/')
}
