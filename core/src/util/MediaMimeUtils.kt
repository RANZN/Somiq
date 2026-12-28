package com.ranjan.somiq.core.util

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif")
private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "webm", "mkv", "avi")

fun inferImageExtension(
    sourceUriOrName: String? = null,
    bytes: ByteArray? = null,
): String {
    bytes?.let(::detectImageExtensionFromBytes)?.let { return it }

    val ext = extractExtension(sourceUriOrName)
    return when (ext) {
        "jpeg", "jpg" -> "jpg"
        "png", "webp", "gif", "heic", "heif", "avif" -> ext
        else -> "jpg"
    }
}

fun inferMediaExtension(
    sourceUriOrName: String? = null,
    bytes: ByteArray? = null,
): String {
    bytes?.let(::detectVideoExtensionFromBytes)?.let { return it }
    bytes?.let(::detectImageExtensionFromBytes)?.let { return it }

    val ext = extractExtension(sourceUriOrName)
    return when {
        ext == "jpeg" || ext == "jpg" -> "jpg"
        ext in IMAGE_EXTENSIONS || ext in VIDEO_EXTENSIONS -> ext
        else -> "jpg"
    }
}

fun isVideoMedia(
    sourceUriOrName: String? = null,
    bytes: ByteArray? = null,
): Boolean {
    if (bytes != null) {
        if (detectVideoExtensionFromBytes(bytes) != null) return true
        if (detectImageExtensionFromBytes(bytes) != null) return false
    }
    return extractExtension(sourceUriOrName) in VIDEO_EXTENSIONS
}

fun inferImageContentType(
    fileNameOrUri: String,
    bytes: ByteArray? = null,
): String = mimeTypeForImageExtension(inferImageExtension(fileNameOrUri, bytes))

fun inferMediaContentType(
    fileNameOrUri: String,
    bytes: ByteArray? = null,
): String = mimeTypeForMediaExtension(inferMediaExtension(fileNameOrUri, bytes))

fun buildUploadFileName(
    prefix: String,
    timestampMs: Long,
    sourceUri: String? = null,
    bytes: ByteArray? = null,
): String = "${prefix}_${timestampMs}.${inferImageExtension(sourceUri, bytes)}"

fun buildMediaUploadFileName(
    prefix: String,
    timestampMs: Long,
    sourceUri: String? = null,
    bytes: ByteArray? = null,
): String = "${prefix}_${timestampMs}.${inferMediaExtension(sourceUri, bytes)}"

fun mimeTypeForImageExtension(ext: String): String = when (ext.trim().removePrefix(".").lowercase()) {
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "heic" -> "image/heic"
    "heif" -> "image/heif"
    "avif" -> "image/avif"
    else -> "image/jpeg"
}

fun mimeTypeForMediaExtension(ext: String): String = when (val clean = ext.trim().removePrefix(".").lowercase()) {
    "mp4", "m4v" -> "video/mp4"
    "mov" -> "video/quicktime"
    "webm" -> "video/webm"
    "mkv" -> "video/x-matroska"
    "avi" -> "video/x-msvideo"
    else -> mimeTypeForImageExtension(clean)
}

private fun extractExtension(sourceUriOrName: String?): String = sourceUriOrName
    ?.substringBefore('?')
    ?.substringBefore('#')
    ?.substringAfterLast('/')
    ?.substringAfterLast('\\')
    .orEmpty()
    .substringAfterLast('.', "")
    .lowercase()

private fun detectVideoExtensionFromBytes(bytes: ByteArray): String? {
    if (bytes.size >= 12 && bytes.decodeToString(4, 8) == "ftyp") {
        val brand = bytes.decodeToString(8, 12).lowercase()
        val isImageBrand = brand.startsWith("hei") || brand.startsWith("hev") ||
            brand == "mif1" || brand == "msf1" || brand == "avif" || brand == "avis"
        if (!isImageBrand) {
            return if (brand == "qt  ") "mov" else "mp4"
        }
    }
    if (bytes.size >= 4 &&
        bytes[0] == 0x1A.toByte() &&
        bytes[1] == 0x45.toByte() &&
        bytes[2] == 0xDF.toByte() &&
        bytes[3] == 0xA3.toByte()
    ) {
        return "webm"
    }
    if (bytes.size >= 12 &&
        bytes.decodeToString(0, 4) == "RIFF" &&
        bytes.decodeToString(8, 12) == "AVI "
    ) {
        return "avi"
    }
    return null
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
