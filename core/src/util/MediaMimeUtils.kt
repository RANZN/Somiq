package com.ranjan.somiq.core.util

fun inferImageExtension(
    sourceUriOrName: String? = null,
    bytes: ByteArray? = null,
): String {
    bytes?.let(::detectImageExtensionFromBytes)?.let { return it }

    val clean = sourceUriOrName
        ?.substringBefore('?')
        ?.substringBefore('#')
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        .orEmpty()
    val ext = clean.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "jpeg", "jpg" -> "jpg"
        "png", "webp", "gif", "heic", "heif", "avif" -> ext
        else -> "jpg"
    }
}

fun inferImageContentType(
    fileNameOrUri: String,
    bytes: ByteArray? = null,
): String = mimeTypeForImageExtension(inferImageExtension(fileNameOrUri, bytes))

fun buildUploadFileName(
    prefix: String,
    timestampMs: Long,
    sourceUri: String? = null,
    bytes: ByteArray? = null,
): String = "${prefix}_${timestampMs}.${inferImageExtension(sourceUri, bytes)}"

fun mimeTypeForImageExtension(ext: String): String = when (ext.trim().removePrefix(".").lowercase()) {
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "heic" -> "image/heic"
    "heif" -> "image/heif"
    "avif" -> "image/avif"
    else -> "image/jpeg"
}

private fun detectImageExtensionFromBytes(bytes: ByteArray): String? {
    if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte()
    ) {
        return "jpg"
    }
    if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte() &&
        bytes[4] == 0x0D.toByte() &&
        bytes[5] == 0x0A.toByte() &&
        bytes[6] == 0x1A.toByte() &&
        bytes[7] == 0x0A.toByte()
    ) {
        return "png"
    }
    if (bytes.size >= 6) {
        val header = bytes.decodeToString(0, 6)
        if (header == "GIF87a" || header == "GIF89a") return "gif"
    }
    if (bytes.size >= 12 &&
        bytes.decodeToString(0, 4) == "RIFF" &&
        bytes.decodeToString(8, 12) == "WEBP"
    ) {
        return "webp"
    }
    if (bytes.size >= 12 && bytes.decodeToString(4, 8) == "ftyp") {
        val brand = bytes.decodeToString(8, 12).lowercase()
        return when {
            brand.startsWith("hei") || brand.startsWith("hev") || brand == "mif1" || brand == "msf1" -> "heic"
            brand == "avif" || brand == "avis" -> "avif"
            else -> null
        }
    }
    return null
}
