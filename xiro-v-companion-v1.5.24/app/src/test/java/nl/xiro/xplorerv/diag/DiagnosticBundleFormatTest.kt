package nl.xiro.xplorerv.diag

import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class DiagnosticBundleFormatTest {
    @Test
    fun udpHeaderUsesLocaleUsDotAndKeepsListeningWithFreshPackets() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("nl-NL"))
        try {
            val header = DiagnosticBundle.formatUdpHeader(
                Udp6800LiveSnapshot(
                    listening = true,
                    validPackets = 80,
                    hz = 5.0,
                ),
                gpsRedacted = true,
            )
            assertEquals("UDP :6800 gpsRedacted=true listening=true packets=80 hz=5.0", header)
            assertFalse(header.contains("0,0"))
            assertFalse(header.contains("5,0"))
            assertTrue(header.contains("listening=true"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun liveStreamLineReportsPlayerFirstFrameTransportSurfaceAndVideo() {
        val line = DiagnosticBundle.formatLiveStream(
            nl.xiro.xplorerv.net.RtspUiState(
                playerState = nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_BUFFERING,
                firstFrameRendered = false,
                rtpTransport = "UDP",
                reconnectAttempt = 1,
                surfaceWidth = 1080,
                surfaceHeight = 608,
                videoWidth = 640,
                videoHeight = 360,
            ),
        )
        assertEquals(
            "player=BUFFERING firstFrame=false transport=UDP retry=1 surface=1080x608 video=640x360 error=—",
            line,
        )
        val blank = DiagnosticBundle.formatLiveStream(nl.xiro.xplorerv.net.RtspUiState())
        assertTrue(blank.contains("player=IDLE"))
        assertTrue(blank.contains("firstFrame=false"))
        assertTrue(blank.contains("surface=0x0"))
        assertTrue(blank.contains("video=0x0"))
    }
}
