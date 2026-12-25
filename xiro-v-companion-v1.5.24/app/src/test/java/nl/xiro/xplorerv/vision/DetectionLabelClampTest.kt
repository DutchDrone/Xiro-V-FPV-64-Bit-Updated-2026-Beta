package nl.xiro.xplorerv.vision

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionLabelClampTest {
    @Test
    fun labelsStayInsideSafeMiddleAndFlipBelowTopHud() {
        val topSafe = 96f
        val bottomSafe = 56f
        val viewW = 411f
        val viewH = 800f
        val nearTop = DetectionOverlayMath.placeLabel(
            boxLeft = 20f,
            boxTop = 40f,
            boxRight = 120f,
            boxBottom = 140f,
            labelWidth = 80f,
            labelHeight = 16f,
            viewWidth = viewW,
            viewHeight = viewH,
            topSafe = topSafe,
            bottomSafe = bottomSafe,
        )
        assertTrue(nearTop.top >= topSafe)
        assertTrue(nearTop.bottom <= viewH - bottomSafe)
        assertTrue(nearTop.top >= 40f)

        val mid = DetectionOverlayMath.placeLabel(
            boxLeft = 40f,
            boxTop = 220f,
            boxRight = 180f,
            boxBottom = 320f,
            labelWidth = 90f,
            labelHeight = 16f,
            viewWidth = viewW,
            viewHeight = viewH,
            topSafe = topSafe,
            bottomSafe = bottomSafe,
        )
        assertTrue(mid.bottom <= 220f)
        assertFalse(
            DetectionOverlayMath.overlaps(
                mid.left, mid.top, mid.right, mid.bottom,
                0f, 0f, viewW, topSafe,
            ),
        )
        assertFalse(
            DetectionOverlayMath.overlaps(
                mid.left, mid.top, mid.right, mid.bottom,
                0f, viewH - bottomSafe, viewW, viewH,
            ),
        )
    }
}
