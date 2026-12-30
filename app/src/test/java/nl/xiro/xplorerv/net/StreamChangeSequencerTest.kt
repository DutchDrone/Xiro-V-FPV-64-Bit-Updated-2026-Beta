package nl.xiro.xplorerv.net

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamChangeSequencerTest {
    @Test
    fun idleChangeStopsLiveViewSendsAndRestartsOnce() = runBlocking {
        val ports = FakePorts()
        val outcome = StreamChangeSequencer(ports).apply(
            liveSizePar = "0",
            liveBitrateKbps = StreamQuickPresets.SHARP_KBPS,
            recording = false,
            transitioning = false,
        )
        assertTrue(outcome.ok)
        assertEquals(1, outcome.sent2010)
        assertEquals(1, outcome.sent2014)
        assertEquals(2, outcome.sent2015)
        assertEquals(1, outcome.rtspRestarts)
        assertEquals(
            listOf(
                "WAIT_CONFIRMED",
                "WAIT_INFLIGHT",
                "PAUSE_POLLS",
                "RTSP_STOP",
                "CMD_2015_STOP",
                "CMD_2010",
                "CMD_2014",
                "SETTLE",
                "CMD_2015_START",
                "RTSP_START",
                "RESUME_POLLS",
            ),
            outcome.steps,
        )
        assertEquals(listOf("2015:0", "2010:0", "2014:563", "2015:1"), ports.httpCalls)
        assertTrue(ports.rtspStopped)
        assertTrue(ports.rtspStarted)
    }

    @Test
    fun failedLiveViewStopStillStartsLiveViewAndReopensRtsp() = runBlocking {
        val ports = FakePorts(failStopLive = true)
        val outcome = StreamChangeSequencer(ports).apply(
            liveSizePar = "3",
            liveBitrateKbps = StreamQuickPresets.RANGE_KBPS,
            recording = false,
            transitioning = false,
        )
        assertTrue(outcome.ok)
        assertEquals(listOf("2015:0", "2010:3", "2014:188", "2015:1"), ports.httpCalls)
        assertTrue(ports.rtspStarted)
        assertEquals(1, outcome.rtspRestarts)
    }

    @Test
    fun balancedFallsBackToConfirmed720pWhenPar2IsRejected() = runBlocking {
        val ports = FakePorts(rejectPar = "2")
        val preset = StreamQuickPresets.byId("balanced")!!
        val outcome = StreamChangeSequencer(ports).apply(
            liveSizePar = preset.liveSizePar,
            liveBitrateKbps = preset.liveBitrateKbps,
            recording = false,
            transitioning = false,
            fallbackLiveSizePar = preset.fallbackLiveSizePar,
        )
        assertTrue(outcome.ok)
        assertEquals("0", outcome.appliedLiveSizePar)
        assertEquals(listOf("2015:0", "2010:2", "2010:0", "2014:375", "2015:1"), ports.httpCalls)
    }

    @Test
    fun customLiveBitrateApplySends2014OnlyAndNever2013() = runBlocking {
        val ports = FakePorts()
        val kbps = LiveStreamBitrate.kbpsString(0.5)
        val outcome = StreamChangeSequencer(ports).apply(
            liveSizePar = null,
            liveBitrateKbps = kbps,
            recording = false,
            transitioning = false,
        )
        assertTrue(outcome.ok)
        assertEquals(0, outcome.sent2010)
        assertEquals(1, outcome.sent2014)
        assertEquals(2, outcome.sent2015)
        assertEquals(listOf("2015:0", "2014:63", "2015:1"), ports.httpCalls)
        assertTrue(ports.httpCalls.none { it.startsWith("2013") })
        val high = FakePorts()
        StreamChangeSequencer(high).apply(
            liveSizePar = null,
            liveBitrateKbps = LiveStreamBitrate.kbpsString(6.0),
            recording = false,
            transitioning = false,
        )
        assertEquals(listOf("2015:0", "2014:750", "2015:1"), high.httpCalls)
        assertTrue(high.httpCalls.none { it.startsWith("2013") })
    }

    @Test
    fun recordingBlocksWithoutSending2010Or2014() = runBlocking {
        val ports = FakePorts()
        val outcome = StreamChangeSequencer(ports).apply(
            liveSizePar = "3",
            liveBitrateKbps = "800",
            recording = true,
            transitioning = false,
            dutch = true,
        )
        assertTrue(outcome.blocked)
        assertEquals(0, outcome.sent2010)
        assertEquals(0, outcome.sent2014)
        assertEquals(0, outcome.sent2015)
        assertTrue(ports.httpCalls.isEmpty())
        assertEquals("Stop eerst de opname om streamresolutie te wisselen", outcome.error)
        assertFalse(ports.rtspStopped)
    }

    private class FakePorts(
        private val failStopLive: Boolean = false,
        private val rejectPar: String? = null,
    ) : RecordTransitionSequencer.Ports {
        val httpCalls = mutableListOf<String>()
        var rtspStopped = false
        var rtspStarted = false
        override suspend fun waitInflight(timeoutMs: Long) = true
        override fun pausePolls() {}
        override fun resumePolls() {}
        override suspend fun stopRtsp() {
            rtspStopped = true
        }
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
