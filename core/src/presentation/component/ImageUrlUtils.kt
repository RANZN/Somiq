package com.ranjan.somiq.core.presentation.component

import com.ranjan.somiq.core.consts.BASE_URL

private val defaultNormalizedBaseUrl = BASE_URL.trimEnd('/')

internal fun normalizeImageUrl(
    rawUrl: String?,
    baseUrl: String = BASE_URL
): String? {
    val trimmed = rawUrl?.trim()
    if (trimmed.isNullOrEmpty()) return null
    if (trimmed.startsWith("file:", ignoreCase = true) ||
        trimmed.startsWith("content:", ignoreCase = true)
    ) {
        return trimmed
    }
    val base = if (baseUrl === BASE_URL) defaultNormalizedBaseUrl else baseUrl.trimEnd('/')
    return if (trimmed.length > 1 && trimmed[0] == '/' && trimmed[1] != '/') {
        "$base$trimmed"
    } else {
        "$base/${trimmed.trimStart('/')}"
    }
}

fun normalizeMediaUrl(
    rawUrl: String?,
    baseUrl: String = BASE_URL,
): String? = normalizeImageUrl(rawUrl = rawUrl, baseUrl = baseUrl)
