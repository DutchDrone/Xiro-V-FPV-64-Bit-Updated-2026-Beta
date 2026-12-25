package nl.xiro.xplorerv.vision

import org.junit.Assert.assertEquals
import org.junit.Test

class HitBoxCaptureSizeTest {
    @Test
    fun targetFollowsLiveVideoSizeAndCapsLongEdge() {
        assertEquals(448 to 252, HitBoxCaptureSize.target(640, 360))
        assertEquals(448 to 253, HitBoxCaptureSize.target(848, 480))
        assertEquals(448 to 252, HitBoxCaptureSize.target(1280, 720))
        assertEquals(448 to 252, HitBoxCaptureSize.target(1920, 1080))
        assertEquals(320 to 180, HitBoxCaptureSize.target(0, 0))
        assertEquals(320 to 180, HitBoxCaptureSize.target(null, null))
    }
}
