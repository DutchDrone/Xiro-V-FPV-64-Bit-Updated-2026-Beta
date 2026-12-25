package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.net.SocketFactory

class PhotoNetworkGateTest {
    @Test
    fun confirmedDroneWifiDoesNotBlockCameraSockets() {
        val bound = SocketFactory.getDefault()
        val allowed = DroneTrafficGate.socketFactory(
            confirmed = true,
            boundFactory = bound,
            testBypass = false,
            defaultFactory = SocketFactory.getDefault(),
        )
        assertEquals(bound, allowed)
        assertFalse(allowed is BlockingSocketFactory)
    }

    @Test
    fun unconfirmedGateErrorIsNamedInPhotoFailure() {
        val result = HttpProbeResult(
            url = "http://192.168.1.254/?custom=1&cmd=1001",
            success = false,
            code = null,
            body = null,
            contentType = null,
            latencyMs = 12,
            error = "drone Wi-Fi not confirmed",
        )
        val message = PhotoCapture.resultMessage(1001, result, null, dutch = true)
        assertTrue(message.contains("drone-Wi-Fi niet bevestigd"))
        assertFalse(PhotoCapture.succeeded(result, null))
    }
}
