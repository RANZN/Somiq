package com.ranjan.somiq.mediaeditor

import com.ranjan.somiq.mediaeditor.model.ColorAdjustments
import com.ranjan.somiq.mediaeditor.model.CropAspectRatio
import com.ranjan.somiq.mediaeditor.model.DrawPoint
import com.ranjan.somiq.mediaeditor.model.DrawStroke
import com.ranjan.somiq.mediaeditor.model.MediaEditConfig
import com.ranjan.somiq.mediaeditor.model.MediaFilter
import com.ranjan.somiq.mediaeditor.model.NormalizedRect
import com.ranjan.somiq.mediaeditor.model.TextOverlay
import com.ranjan.somiq.mediaeditor.model.buildColorMatrixValues
import com.ranjan.somiq.mediaeditor.state.MediaEditorReducer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaEditorReducerTest {

    @Test
    fun `default config has no edits`() {
        val config = MediaEditConfig()
        assertFalse(config.hasEdits)
    }

    @Test
    fun `rotateBy wraps 360 degrees and resets crop`() {
        var config = MediaEditConfig(
            cropRect = NormalizedRect(0.1f, 0.1f, 0.9f, 0.9f),
            aspectRatio = CropAspectRatio.SQUARE,
        )
        config = MediaEditorReducer.rotateBy(config, 90)
        assertEquals(90, config.rotationDegrees)
        assertTrue(config.cropRect.isFull)
        assertEquals(CropAspectRatio.ORIGINAL, config.aspectRatio)
        assertTrue(config.hasEdits)

        config = MediaEditorReducer.rotateBy(config, 270)
        assertEquals(0, config.rotationDegrees)
        assertFalse(config.hasEdits)

        config = MediaEditorReducer.rotateBy(config, -90)
        assertEquals(270, config.rotationDegrees)
    }

    @Test
    fun `selectAspectRatio centers square crop on wide image`() {
        val config = MediaEditorReducer.selectAspectRatio(
            config = MediaEditConfig(),
            aspectRatio = CropAspectRatio.SQUARE,
            imageWidth = 2000,
            imageHeight = 1000,
        )
        assertEquals(CropAspectRatio.SQUARE, config.aspectRatio)
        assertTrue(abs(config.cropRect.left - 0.25f) < 0.001f)
        assertTrue(abs(config.cropRect.right - 0.75f) < 0.001f)
        assertEquals(0f, config.cropRect.top)
        assertEquals(1f, config.cropRect.bottom)
        assertTrue(config.hasEdits)
    }

    @Test
    fun `updateCropRect clamps bounds and enforces min size`() {
        val config = MediaEditorReducer.updateCropRect(
            MediaEditConfig(),
            NormalizedRect(-0.5f, 0.95f, 0.0f, 1.5f),
        )
        assertTrue(config.cropRect.left >= 0f)
        assertTrue(config.cropRect.right <= 1f)
        assertTrue(config.cropRect.width >= 0.15f - 1e-4f)
        assertTrue(config.cropRect.height >= 0.15f - 1e-4f)
    }

    @Test
    fun `draw strokes support add undo and clear`() {
        val stroke1 = DrawStroke(listOf(DrawPoint(0.1f, 0.1f), DrawPoint(0.5f, 0.5f)), 0xFFFFFFFF)
        val stroke2 = DrawStroke(listOf(DrawPoint(0.2f, 0.2f), DrawPoint(0.8f, 0.8f)), 0xFFFF0000)

        var config = MediaEditorReducer.addStroke(MediaEditConfig(), stroke1)
        config = MediaEditorReducer.addStroke(config, stroke2)
        assertEquals(2, config.strokes.size)
        assertTrue(config.hasEdits)

        config = MediaEditorReducer.undoStroke(config)
        assertEquals(1, config.strokes.size)
        assertEquals(stroke1, config.strokes.first())

        config = MediaEditorReducer.clearStrokes(config)
        assertTrue(config.strokes.isEmpty())
        assertFalse(config.hasEdits)
    }

    @Test
    fun `text overlays support upsert move and remove`() {
        val overlay = TextOverlay(id = "t1", text = "  Hello Somiq  ")
        var config = MediaEditorReducer.upsertTextOverlay(MediaEditConfig(), overlay)
        assertEquals(1, config.textOverlays.size)
        assertEquals("Hello Somiq", config.textOverlays.first().text)

        config = MediaEditorReducer.moveTextOverlay(config, "t1", 1.5f, -0.5f)
        assertEquals(0.95f, config.textOverlays.first().x)
        assertEquals(0.05f, config.textOverlays.first().y)

        config = MediaEditorReducer.upsertTextOverlay(
            config,
            config.textOverlays.first().copy(text = "Updated"),
        )
        assertEquals(1, config.textOverlays.size)
        assertEquals("Updated", config.textOverlays.first().text)

        config = MediaEditorReducer.removeTextOverlay(config, "t1")
        assertTrue(config.textOverlays.isEmpty())
    }

    @Test
    fun `buildColorMatrixValues produces expected 20-float matrices`() {
        val identity = buildColorMatrixValues(MediaFilter.NONE, ColorAdjustments())
        assertEquals(20, identity.size)
        assertEquals(1f, identity[0])
        assertEquals(1f, identity[6])
        assertEquals(1f, identity[12])
        assertEquals(1f, identity[18])

        val mono = buildColorMatrixValues(MediaFilter.MONO, ColorAdjustments())
        assertEquals(20, mono.size)
        // Row sums in monochrome should equal 1.0 (luminance preserving)
        assertTrue(abs((mono[0] + mono[1] + mono[2]) - 1f) < 0.001f)
    }
}
