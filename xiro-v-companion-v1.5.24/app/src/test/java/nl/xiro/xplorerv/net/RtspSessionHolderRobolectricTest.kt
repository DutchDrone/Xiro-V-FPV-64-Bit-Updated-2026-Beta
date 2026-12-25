package nl.xiro.xplorerv.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RtspSessionHolderRobolectricTest {
    @Test
    fun tabSwitchDoesNotReleaseWhileStopAndDownloadDo() {
        assertFalse(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.TAB_SWITCH))
        assertTrue(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.ACTIVITY_STOP))
        assertTrue(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.SD_DOWNLOAD))
        assertTrue(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.RECORD_TRANSITION))
    }
}
