package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.vision.DetectionBox
import nl.xiro.xplorerv.vision.DetectionOverlayMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFitTest {
    @Test
    fun aspectRatioUsesRealSizeAndFallsBackToSixteenNine() {
        assertEquals(16f / 9f, VideoFit.videoAspectRatio(640, 360), 0.001f)
        assertEquals(16f / 9f, VideoFit.videoAspectRatio(0, 0), 0.001f)
        assertEquals(16f / 9f, VideoFit.videoAspectRatio(null, null), 0.001f)
        assertEquals(16f / 9f, VideoFit.videoAspectRatio(640, 360, 1f), 0.001f)
    }

    @Test
    fun portraitContainerLetterboxesSixteenNine() {
        val rect = VideoFit.fitRect(411f, 891f, 16f / 9f)
        assertEquals(411f, rect.width, 0.1f)
        assertEquals(411f * 9f / 16f, rect.height, 0.2f)
        assertEquals(0f, rect.left, 0.1f)
        assertTrue(rect.top > 100f)
        assertEquals((891f - rect.height) / 2f, rect.top, 0.2f)
    }

    @Test
    fun hitBoxProjectsInsideFittedVideoRect() {
        val rect = VideoFit.fitRect(411f, 891f, 16f / 9f)
        val box = DetectionBox(0.25f, 0.25f, 0.75f, 0.75f, "persoon", 0.9f, "person")
        val mapped = DetectionOverlayMath.mapToFittedRect(box, rect.left, rect.top, rect.width, rect.height)
        assertEquals(rect.left + rect.width * 0.25f, mapped.left, 0.2f)
        assertEquals(rect.top + rect.height * 0.25f, mapped.top, 0.2f)
        assertTrue(mapped.top >= rect.top)
        assertTrue(mapped.bottom <= rect.bottom)
        assertTrue(mapped.left >= rect.left)
        assertTrue(mapped.right <= rect.right)
        val normalized = DetectionOverlayMath.normalize(160f, 90f, 320f, 180f, 640, 360, "person", 0.9f)
        assertEquals(0.25f, normalized!!.left, 0.001f)
        assertEquals(0.25f, normalized.top, 0.001f)
        val projected = DetectionOverlayMath.mapToFittedRect(
            normalized,
            rect.left,
            rect.top,
            rect.width,
            rect.height,
        )
        assertEquals(rect.left + rect.width * 0.25f, projected.left, 0.2f)
        assertEquals(rect.top + rect.height * 0.25f, projected.top, 0.2f)
    }
}
