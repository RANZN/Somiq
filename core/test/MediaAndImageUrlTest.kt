package com.ranjan.somiq.core.presentation.component

import com.ranjan.somiq.core.util.buildUploadFileName
import com.ranjan.somiq.core.util.inferImageContentType
import com.ranjan.somiq.core.util.inferImageExtension
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MediaAndImageUrlTest {

    @Test
    fun `normalizeImageUrl resolves relative uploads and local paths`() {
        assertNull(normalizeImageUrl(null, "http://localhost:9000"))
        assertNull(normalizeImageUrl("   ", "http://localhost:9000"))
        assertEquals(
            "http://localhost:9000/uploads/posts/abc.png",
            normalizeImageUrl("uploads/posts/abc.png", "http://localhost:9000/")
        )
        assertEquals(
            "http://localhost:9000/uploads/posts/abc.png",
            normalizeImageUrl("/uploads/posts/abc.png", "http://localhost:9000")
        )
        assertEquals(
            "file:///Users/ranjan/photo.png",
            normalizeImageUrl("/Users/ranjan/photo.png", "http://localhost:9000")
        )
        assertEquals(
            "https://example.com/image.webp",
            normalizeImageUrl("https://example.com/image.webp", "http://localhost:9000")
        )
    }

    @Test
    fun `stableImageCacheKey strips signed query parameters while keeping normal queries`() {
        assertEquals(
            "https://bucket.zohostratus.in/_signed/posts/a.jpg",
            stableImageCacheKey("https://bucket.zohostratus.in/_signed/posts/a.jpg?Signature=abc&Expires=123")
        )
        assertEquals(
            "https://example.com/avatar.jpg?v=2",
            stableImageCacheKey("https://example.com/avatar.jpg?v=2")
        )
    }

    @Test
    fun `media mime inference inspects magic bytes and uri fallback`() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals("png", inferImageExtension("file:///tmp/photo.jpg", pngBytes))
        assertEquals("image/png", inferImageContentType("photo.jpg", pngBytes))
        assertEquals("story_123.png", buildUploadFileName("story", 123L, "file:///tmp/photo.jpg", pngBytes))

        assertEquals("webp", inferImageExtension("file:///tmp/banner.webp", null))
        assertEquals("image/webp", inferImageContentType("banner.webp", null))
    }
}
