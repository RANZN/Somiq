package com.ranjan.somiq.core.platform

import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MediaCompressorJvmTest {

    @Test
    fun `compressMediaForUpload downscales large PNG images and encodes smaller JPEG`() = runBlocking {
        val width = 2400
        val height = 1800
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val rgb = ((x * 255 / width) shl 16) or ((y * 255 / height) shl 8) or (((x + y) * 7) and 0xFF)
                image.setRGB(x, y, rgb)
            }
        }
        val rawPng = ByteArrayOutputStream().use { out ->
            ImageIO.write(image, "png", out)
            out.toByteArray()
        }

        val compressed = compressMediaForUpload(
            sourceUri = "file:///tmp/photo.png",
            bytes = rawPng,
            isVideo = false,
        )

        assertEquals("jpg", compressed.extensionOverride)
        assertTrue(compressed.bytes.size < rawPng.size, "Expected ${compressed.bytes.size} < ${rawPng.size}")

        val decoded = ImageIO.read(ByteArrayInputStream(compressed.bytes))
        assertTrue(decoded.width <= 1600)
        assertTrue(decoded.height <= 1600)
    }
}
