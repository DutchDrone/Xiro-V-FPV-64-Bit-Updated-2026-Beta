package nl.xiro.xplorerv.vision

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HitBoxFramePrepRobolectricTest {
    @Test
    fun convertsNonArgbBitmapsAndFlagsBlankFrames() {
        val rgb = Bitmap.createBitmap(16, 9, Bitmap.Config.RGB_565)
        rgb.eraseColor(Color.RED)
        val converted = HitBoxFramePrep.ensureArgb8888(rgb)
        assertEquals(Bitmap.Config.ARGB_8888, converted.config)
        assertFalse(HitBoxFramePrep.isBlank(converted))

        val blank = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888)
        blank.eraseColor(Color.BLACK)
        assertTrue(HitBoxFramePrep.isBlank(blank))

        val capture = HitBoxFrameCapture()
        val first = capture.ensure(640, 360)
        val second = capture.ensure(640, 360)
        assertTrue(first === second)
        assertEquals(1, capture.allocations)
        capture.ensure(848, 480)
        assertEquals(2, capture.allocations)
        capture.release()
        rgb.recycle()
        if (converted !== rgb) converted.recycle()
        blank.recycle()
    }

    @Test
    fun nullTextureViewReportsNoFrames() {
        val capture = HitBoxFrameCapture()
        val result = capture.capture(null, 640, 360)
        assertTrue(result is HitBoxCaptureResult.NoFrame)
        capture.release()
    }
}
