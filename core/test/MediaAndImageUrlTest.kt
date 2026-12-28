package com.ranjan.somiq.core.presentation.component

import com.ranjan.somiq.core.util.buildMediaUploadFileName
import com.ranjan.somiq.core.util.buildUploadFileName
import com.ranjan.somiq.core.util.inferImageContentType
import com.ranjan.somiq.core.util.inferImageExtension
import com.ranjan.somiq.core.util.inferMediaContentType
import com.ranjan.somiq.core.util.inferMediaExtension
import com.ranjan.somiq.core.util.isVideoMedia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaAndImageUrlTest {

    @Test
    fun `normalizeImageUrl resolves relative file paths and preserves local URIs`() {
        assertNull(normalizeImageUrl(null, "http://localhost:9000"))
        assertNull(normalizeImageUrl("   ", "http://localhost:9000"))
        assertEquals(
            "http://localhost:9000/uploads/posts/abc.png",
            normalizeImageUrl("uploads/posts/abc.png", "http://localhost:9000/")
        )
        assertEquals(
            "http://localhost:9000/uploads/posts/abc.png",
            normalizeImageUrl("  /uploads/posts/abc.png  ", "http://localhost:9000")
        )
        assertEquals(
            "http://localhost:9000/uploads/posts/abc.png",
            normalizeImageUrl("//uploads/posts/abc.png", "http://localhost:9000/")
        )
        assertEquals(
            "https://somiq.development.catalystappsail.in/uploads/11111111-1111-1111-1111-111111111111/posts/123456/photo.jpg",
            normalizeImageUrl(
                "/uploads/11111111-1111-1111-1111-111111111111/posts/123456/photo.jpg",
                "https://somiq.development.catalystappsail.in"
            )
        )
        assertEquals(
            "https://somiq.development.catalystappsail.in/uploads/11111111-1111-1111-1111-111111111111/profile_pic/avatar.jpg",
            normalizeImageUrl(
                "/uploads/11111111-1111-1111-1111-111111111111/profile_pic/avatar.jpg",
                "https://somiq.development.catalystappsail.in"
            )
        )
        assertEquals(
            "https://somiq.development.catalystappsail.in/uploads/signup/919999999999/profile_pic/avatar.png",
            normalizeImageUrl(
                "/uploads/signup/919999999999/profile_pic/avatar.png",
                "https://somiq.development.catalystappsail.in"
            )
        )
        assertEquals(
            "file:///Users/ranjan/photo.png",
            normalizeImageUrl("file:///Users/ranjan/photo.png", "http://localhost:9000")
        )
        assertEquals(
            "content://media/external/images/media/42",
            normalizeImageUrl("content://media/external/images/media/42", "http://localhost:9000")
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

        val mp4Bytes = byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte())
        assertTrue(isVideoMedia("content://media/picker/123", mp4Bytes))
        assertFalse(isVideoMedia("file:///tmp/photo.png", pngBytes))
        assertEquals("mp4", inferMediaExtension("content://media/picker/123", mp4Bytes))
        assertEquals("video/mp4", inferMediaContentType("clip.mp4", mp4Bytes))
        assertEquals("chat_456.mp4", buildMediaUploadFileName("chat", 456L, "content://media/picker/123", mp4Bytes))
    }
}
