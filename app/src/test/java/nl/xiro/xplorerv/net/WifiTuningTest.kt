package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.media.FlightWifiLock
import nl.xiro.xplorerv.media.WifiLockFactory
import nl.xiro.xplorerv.media.WifiLockHandle
import nl.xiro.xplorerv.media.WifiLockPolicy
import nl.xiro.xplorerv.telemetry.LinkHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiTuningTest {
    @Test
    fun autoStartsUdpAndFallsBackAfterTwoPointFiveSeconds() {
        assertEquals(2_500L, LinkHealth.RTSP_UDP_FALLBACK_MS)
        assertFalse(AutoRtspStart.useTcp(RtspTransport.AUTO, forceTcpFallback = false, provenTransport = "TCP"))
        assertTrue(AutoRtspStart.useTcp(RtspTransport.TCP, forceTcpFallback = false, provenTransport = "UDP"))
        assertFalse(AutoRtspStart.useTcp(RtspTransport.UDP, forceTcpFallback = true, provenTransport = "TCP"))
        assertEquals(RtspTransport.AUTO, AppSettings.defaults().rtspTransportMode)
        assertFalse(
            AutoRtspStart.shouldFallback(
                transport = RtspTransport.UDP,
                running = true,
                firstFrameRendered = false,
                startedAtMs = 1_000L,
                nowMs = 5_000L,
                rtpTransport = "UDP",
                alreadyFellBack = false,
                fallbackMs = LinkHealth.RTSP_UDP_FALLBACK_MS,
            ),
        )
        assertFalse(
            AutoRtspStart.shouldFallback(
                transport = RtspTransport.AUTO,
                running = true,
                firstFrameRendered = false,
                startedAtMs = 1_000L,
                nowMs = 3_400L,
                rtpTransport = "UDP",
                alreadyFellBack = false,
                fallbackMs = LinkHealth.RTSP_UDP_FALLBACK_MS,
            ),
        )
        assertTrue(
            AutoRtspStart.shouldFallback(
                transport = RtspTransport.AUTO,
                running = true,
                firstFrameRendered = false,
                startedAtMs = 1_000L,
                nowMs = 3_500L,
                rtpTransport = "UDP",
                alreadyFellBack = false,
                fallbackMs = LinkHealth.RTSP_UDP_FALLBACK_MS,
            ),
        )
        assertTrue(AutoRtspStart.fallbackTargetTcp("UDP"))
    }

    @Test
    fun wifiChannelMapsTwoPointFourAndFiveGhz() {
        assertEquals(1, WifiChannel.fromMhz(2412))
        assertEquals(6, WifiChannel.fromMhz(2437))
        assertEquals(11, WifiChannel.fromMhz(2462))
        assertEquals(13, WifiChannel.fromMhz(2472))
        assertEquals(14, WifiChannel.fromMhz(2484))
        assertEquals(36, WifiChannel.fromMhz(5180))
        assertNull(WifiChannel.fromMhz(2400))
        assertNull(WifiChannel.fromMhz(null))
        assertEquals("−58 dBm · ch 6", WifiRadarFormat.hudBadge(-58, 6))
        assertEquals("— dBm · ch —", WifiRadarFormat.hudBadge(null, null))
    }

    @Test
    fun wifiLockPolicyAndLifecycleStaySafe() {
        assertTrue(WifiLockPolicy.shouldHold(enabled = true, activityStarted = true, droneWifiReady = true))
        assertFalse(WifiLockPolicy.shouldHold(enabled = false, activityStarted = true, droneWifiReady = true))
        assertFalse(WifiLockPolicy.shouldHold(enabled = true, activityStarted = false, droneWifiReady = true))
        assertFalse(WifiLockPolicy.shouldHold(enabled = true, activityStarted = true, droneWifiReady = false))
        assertEquals("WIFI_MODE_FULL_LOW_LATENCY", WifiLockPolicy.modeName(29))
        assertEquals("WIFI_MODE_FULL_HIGH_PERF", WifiLockPolicy.modeName(28))

        var held = false
        var acquires = 0
        var releases = 0
        val lock = FlightWifiLock(
            WifiLockFactory {
                object : WifiLockHandle {
                    override fun acquire() {
                        acquires += 1
                        held = true
                    }
                    override fun release() {
                        releases += 1
                        held = false
                    }
                    override fun isHeld(): Boolean = held
                }
            },
        )
        lock.acquire()
        assertTrue(lock.isHeld())
        lock.releaseAll()
        assertFalse(lock.isHeld())
        assertEquals(0, lock.heldCount())
        assertEquals(1, acquires)
        assertEquals(1, releases)
        lock.releaseAll()
        assertEquals(1, releases)
    }

    @Test
    fun customLiveBitrateSliderMapsMbpsTo2014KbpsWithoutTouchingSd() {
        assertEquals(63, LiveStreamBitrate.kbps(0.5))
        assertEquals(188, LiveStreamBitrate.kbps(1.5))
        assertEquals(375, LiveStreamBitrate.kbps(3.0))
        assertEquals(563, LiveStreamBitrate.kbps(4.5))
        assertEquals(750, LiveStreamBitrate.kbps(6.0))
        assertEquals(63, LiveStreamBitrate.kbps(0.1))
        assertEquals(750, LiveStreamBitrate.kbps(9.0))
        assertEquals("63", LiveStreamBitrate.kbpsString(0.5))
        assertEquals("750", LiveStreamBitrate.kbpsString(6.0))
        assertEquals(4.5, AppSettings.defaults().customLiveBitrateMbps, 0.001)
    }

    @Test
    fun liveEdgeThresholdSanitizesAndCatchUpUsesPersistedValue() {
        assertEquals(200, LiveEdgeThreshold.sanitize(50))
        assertEquals(800, LiveEdgeThreshold.sanitize(800))
        assertEquals(1500, LiveEdgeThreshold.sanitize(1800))
        assertEquals(800, AppSettings.defaults().liveEdgeCatchUpMs)
        assertFalse(LiveEdgeCatchUp.shouldCatchUp(700, 500, live = true, thresholdMs = 800))
        assertTrue(LiveEdgeCatchUp.shouldCatchUp(800, 500, live = true, thresholdMs = 800))
        assertTrue(LiveEdgeCatchUp.shouldCatchUp(400, 500, live = true, thresholdMs = 200))
        assertFalse(LiveEdgeCatchUp.shouldCatchUp(1400, 500, live = true, thresholdMs = 1500))
    }
}
