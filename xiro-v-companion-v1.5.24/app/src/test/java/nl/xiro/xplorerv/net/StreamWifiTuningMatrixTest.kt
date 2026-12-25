package nl.xiro.xplorerv.net

import kotlinx.coroutines.runBlocking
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
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.roundToInt

class StreamWifiTuningMatrixTest {
    @Test
    fun presetsKeepDistinct2010And2014TargetsAndNeverTouch2013() = runBlocking {
        val range = StreamQuickPresets.byId("range")!!
        val balanced = StreamQuickPresets.byId("balanced")!!
        val sharp = StreamQuickPresets.byId("sharp")!!
        assertEquals("3", range.liveSizePar)
        assertEquals("188", range.liveBitrateKbps)
        assertEquals("2", balanced.liveSizePar)
        assertEquals("0", balanced.fallbackLiveSizePar)
        assertEquals("375", balanced.liveBitrateKbps)
        assertEquals("0", sharp.liveSizePar)
        assertEquals("563", sharp.liveBitrateKbps)
        assertEquals(188, LiveStreamBitrate.kbps(1.5))
        assertEquals(375, LiveStreamBitrate.kbps(3.0))
        assertEquals(563, LiveStreamBitrate.kbps(4.5))

        listOf(range, balanced, sharp).forEach { preset ->
            val ports = RecordingPorts(rejectPar = if (preset.id == "balanced") "2" else null)
            val outcome = StreamChangeSequencer(ports).apply(
                liveSizePar = preset.liveSizePar,
                liveBitrateKbps = preset.liveBitrateKbps,
                recording = false,
                transitioning = false,
                fallbackLiveSizePar = preset.fallbackLiveSizePar,
            )
            assertTrue(outcome.ok)
            assertTrue(ports.httpCalls.none { it.startsWith("2013") })
            assertTrue(ports.httpCalls.contains("2014:${preset.liveBitrateKbps}"))
            assertEquals("2015:0", ports.httpCalls.first())
            assertEquals("2015:1", ports.httpCalls.last())
            if (preset.id == "balanced") {
                assertEquals("0", outcome.appliedLiveSizePar)
                assertTrue(ports.httpCalls.contains("2010:2"))
                assertTrue(ports.httpCalls.contains("2010:0"))
            }
        }
    }

    @Test
    fun failed2015StopStillSends2010Then2014Then2015Start() = runBlocking {
        val ports = RecordingPorts(failStopLive = true)
        val outcome = StreamChangeSequencer(ports).apply(
            liveSizePar = "3",
            liveBitrateKbps = "188",
            recording = false,
            transitioning = false,
        )
        assertTrue(outcome.ok)
        assertEquals(listOf("2015:0", "2010:3", "2014:188", "2015:1"), ports.httpCalls)
        assertTrue(ports.rtspStarted)
    }

    @Test
    fun autoUdpTcpStateMachineAndRapidSwitchingStayHonest() {
        assertEquals(RtspTransport.AUTO, AppSettings.defaults().rtspTransportMode)
        assertEquals(2_500L, LinkHealth.RTSP_UDP_FALLBACK_MS)
        val sequence = listOf(
            RtspTransport.AUTO,
            RtspTransport.UDP,
            RtspTransport.TCP,
            RtspTransport.AUTO,
            RtspTransport.TCP,
            RtspTransport.UDP,
        )
        sequence.forEach { mode ->
            when (mode) {
                RtspTransport.AUTO -> {
                    assertFalse(AutoRtspStart.useTcp(mode, forceTcpFallback = false, provenTransport = "TCP"))
                    assertTrue(AutoRtspStart.useTcp(mode, forceTcpFallback = true, provenTransport = "UDP"))
                    assertTrue(
                        AutoRtspStart.shouldFallback(
                            transport = mode,
                            running = true,
                            firstFrameRendered = false,
                            startedAtMs = 1_000L,
                            nowMs = 3_500L,
                            rtpTransport = "UDP",
                            alreadyFellBack = false,
                            fallbackMs = LinkHealth.RTSP_UDP_FALLBACK_MS,
                        ),
                    )
                }
                RtspTransport.UDP -> {
                    assertFalse(AutoRtspStart.useTcp(mode, forceTcpFallback = true, provenTransport = "TCP"))
                    assertFalse(
                        AutoRtspStart.shouldFallback(
                            transport = mode,
                            running = true,
                            firstFrameRendered = false,
                            startedAtMs = 1_000L,
                            nowMs = 9_000L,
                            rtpTransport = "UDP",
                            alreadyFellBack = false,
                            fallbackMs = LinkHealth.RTSP_UDP_FALLBACK_MS,
                        ),
                    )
                }
                RtspTransport.TCP -> {
                    assertTrue(AutoRtspStart.useTcp(mode, forceTcpFallback = false, provenTransport = "UDP"))
                    assertFalse(
                        AutoRtspStart.shouldFallback(
                            transport = mode,
                            running = true,
                            firstFrameRendered = false,
                            startedAtMs = 1_000L,
                            nowMs = 9_000L,
                            rtpTransport = "TCP",
                            alreadyFellBack = false,
                            fallbackMs = LinkHealth.RTSP_UDP_FALLBACK_MS,
                        ),
                    )
                }
            }
        }
        assertFalse(
            AutoRtspStart.shouldFallback(
                transport = RtspTransport.AUTO,
                running = true,
                firstFrameRendered = true,
                startedAtMs = 1_000L,
                nowMs = 8_000L,
                rtpTransport = "UDP",
                alreadyFellBack = false,
                fallbackMs = 2_500L,
            ),
        )
        assertTrue(AutoRtspStart.fallbackTargetTcp("UDP"))
        assertFalse(AutoRtspStart.fallbackTargetTcp("TCP"))
    }

    @Test
    fun liveEdgeThresholdClampsAndCatchUpUsesSanitizedValue() {
        assertEquals(200, LiveEdgeThreshold.sanitize(0))
        assertEquals(200, LiveEdgeThreshold.sanitize(200))
        assertEquals(800, LiveEdgeThreshold.sanitize(800))
        assertEquals(1500, LiveEdgeThreshold.sanitize(1500))
        assertEquals(1500, LiveEdgeThreshold.sanitize(9_000))
        assertEquals(800, AppSettings.defaults().liveEdgeCatchUpMs)
        assertFalse(LiveEdgeCatchUp.shouldCatchUp(199, 500, live = true, thresholdMs = 50))
        assertTrue(LiveEdgeCatchUp.shouldCatchUp(200, 500, live = true, thresholdMs = 50))
        assertFalse(LiveEdgeCatchUp.shouldCatchUp(1499, 500, live = true, thresholdMs = 9_000))
        assertTrue(LiveEdgeCatchUp.shouldCatchUp(1500, 500, live = true, thresholdMs = 9_000))
        assertFalse(LiveEdgeCatchUp.shouldCatchUp(800, 500, live = false, thresholdMs = 800))
    }

    @Test
    fun wifiLockAcquireReleaseIsIdempotentAndSecurityExceptionSafe() {
        var acquires = 0
        var releases = 0
        var held = false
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
        lock.acquire()
        assertEquals(2, lock.heldCount())
        assertTrue(lock.isHeld())
        lock.release()
        assertEquals(1, lock.heldCount())
        lock.releaseAll()
        lock.releaseAll()
        lock.release()
        assertEquals(0, lock.heldCount())
        assertFalse(lock.isHeld())
        assertEquals(1, acquires)
        assertEquals(1, releases)

        val denied = FlightWifiLock(
            WifiLockFactory {
                object : WifiLockHandle {
                    override fun acquire() {
                        throw SecurityException("WIFI_STATE denied")
                    }
                    override fun release() {}
                    override fun isHeld(): Boolean = false
                }
            },
        )
        denied.acquire()
        assertFalse(denied.isHeld())
        assertEquals(0, denied.heldCount())
        assertTrue(denied.snapshot().lastError!!.contains("SecurityException"))
        denied.releaseAll()
        assertFalse(WifiLockPolicy.shouldHold(enabled = true, activityStarted = true, droneWifiReady = false))
        assertTrue(WifiLockPolicy.shouldHold(enabled = true, activityStarted = true, droneWifiReady = true))
    }

    @Test
    fun sdpBandwidthParsesPresetAndCustomBitrates() {
        assertEquals(1504, SdpBandwidth.asKbps("v=0\r\nb=AS:1504\r\n"))
        assertEquals(3000, SdpBandwidth.asKbps("b=AS:3000"))
        assertEquals(4504, SdpBandwidth.asKbps("m=video 0 RTP/AVP 96\r\nb=AS:4504\r\n"))
        assertNull(SdpBandwidth.asKbps("b=AS:0"))
        assertNull(SdpBandwidth.asKbps("no bandwidth"))
        assertEquals(504, LiveStreamBitrate.kbps(0.5) * 8)
        assertEquals(6000, LiveStreamBitrate.kbps(6.0) * 8)
    }

    private class RecordingPorts(
        private val failStopLive: Boolean = false,
        private val rejectPar: String? = null,
    ) : RecordTransitionSequencer.Ports {
        val httpCalls = mutableListOf<String>()
        var rtspStarted = false
        override suspend fun waitInflight(timeoutMs: Long) = true
        override fun pausePolls() {}
        override fun resumePolls() {}
        override suspend fun stopRtsp() {}
        override suspend fun startRtspOnce() {
            rtspStarted = true
        }
        override suspend fun waitRtspLive(timeoutMs: Long) {}
        override suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String?): HttpProbeResult {
            httpCalls += if (str != null) "$cmd:$str" else "$cmd:$par"
            val status = when {
                cmd == 2015 && par == "0" && failStopLive -> "-1"
                cmd == 2010 && par == rejectPar -> "-21"
                else -> "0"
            }
            return HttpProbeResult("u", true, 200, "<Function><Cmd>$cmd</Cmd><Status>$status</Status></Function>", null, 5, null)
        }
        override fun log(step: String, detail: String) {}
        override suspend fun delayMs(ms: Long) {}
        override fun nowMs(): Long = 0L
    }
}

@RunWith(Parameterized::class)
class LiveBitrateSliderStepTest(
    private val mbps: Double,
) {
    @Test
    fun everySliderStepMapsTo2014KbpsAndNeverSdBitrate() {
        val clean = LiveStreamBitrate.sanitizeMbps(mbps)
        val kbps = LiveStreamBitrate.kbps(mbps)
        assertEquals(clean, mbps, 0.0001)
        assertEquals((clean * 125.0).roundToInt(), kbps)
        if (mbps == 0.5) assertEquals(63, kbps)
        if (mbps == 1.5) assertEquals(188, kbps)
        if (mbps == 3.0) assertEquals(375, kbps)
        if (mbps == 4.5) assertEquals(563, kbps)
        if (mbps == 6.0) assertEquals(750, kbps)
        assertTrue(kbps in 63..750)
        val url = NovatekUrlBuilder.commandUrl("192.168.1.254", NovatekCommands.LIVE_BITRATE, str = kbps.toString())
        assertTrue(url.contains("cmd=2014"))
        assertTrue(url.contains("str=$kbps"))
        assertFalse(url.contains("cmd=2013"))
        assertFalse(url.contains("2013"))
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "mbps={0}")
        fun steps(): List<Array<Double>> =
            (0..22).map { arrayOf(LiveStreamBitrate.MIN_MBPS + it * LiveStreamBitrate.STEP_MBPS) }
    }
}

@RunWith(Parameterized::class)
class WifiChannelMappingTest(
    private val frequencyMhz: Int?,
    private val expected: Int?,
) {
    @Test
    fun frequencyMapsToChannelOrNull() {
        assertEquals(expected, WifiChannel.fromMhz(frequencyMhz))
        if (expected == null) {
            assertEquals("ch —", WifiChannel.label(WifiChannel.fromMhz(frequencyMhz)))
        } else {
            assertEquals("ch $expected", WifiChannel.label(expected))
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "mhz={0} ch={1}")
        fun rows(): List<Array<Any?>> {
            val rows = mutableListOf<Array<Any?>>()
            for (ch in 1..13) {
                rows += arrayOf(2412 + (ch - 1) * 5, ch)
            }
            rows += arrayOf(2484, 14)
            listOf(5180 to 36, 5200 to 40, 5745 to 149, 5825 to 165).forEach { (mhz, ch) ->
                rows += arrayOf(mhz, ch)
            }
            listOf(null, 0, -1, 2400, 2413, 2473, 2483, 2485, 5001, 5905).forEach { bad ->
                rows += arrayOf(bad, null)
            }
            return rows
        }
    }
}
