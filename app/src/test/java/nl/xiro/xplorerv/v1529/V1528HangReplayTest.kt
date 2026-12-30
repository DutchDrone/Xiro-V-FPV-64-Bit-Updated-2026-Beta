package nl.xiro.xplorerv.v1529

import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Replays the owner hang. The v1.5.28 watch conditions still miss CONNECTING
 * with no first frame; v1.5.29 checkConnectTimeout recovers it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class V1528HangReplayTest {
    private lateinit var clock: FakeMonotonicClock

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 20_000L)
        Clocks.monotonic = clock
    }

    @After
    fun tearDown() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        runCatching { app.rtspSession.stopRelease() }
        Clocks.resetForTests()
    }

    @Test
    fun connectingHangAfterRecoverFrozenIsMissedByLegacyWatchAndRecoveredByConnectTimeout() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val session = app.rtspSession
        session.start(AppSettings.defaults().copy(rtspTransport = RtspTransport.TCP), RtspTransport.TCP)
        session.noteRenderedFrame()
        clock.advance(LinkHealth.RTSP_FREEZE_MS + 1)
        session.checkFreeze(false)
        assertTrue(session.ui.value.frozen)
        session.recoverFrozen("RTSP FROZEN > ${LinkHealth.RTSP_FREEZE_MS} ms")
        val hung = session.ui.value
        assertTrue(hung.running)
        assertFalse(hung.firstFrameRendered)
        assertEquals(FpvHudFormat.PLAYER_CONNECTING, hung.playerState)
        assertNull(hung.playerError)
        assertFalse(hung.frozen)

        clock.advance(6_000L)
        val latest = session.ui.value
        val now = Clocks.elapsedRealtime()
        val stalledReady = (latest.playerState == FpvHudFormat.PLAYER_DECODER_READY ||
            latest.playerState == FpvHudFormat.PLAYER_LIVE) && latest.lastReadyAt > 0L &&
            now - latest.lastReadyAt > LinkHealth.RTSP_STALL_MS &&
            !latest.firstFrameRendered
        val stalledBuffer = latest.playerState == FpvHudFormat.PLAYER_BUFFERING && latest.bufferingSince > 0L &&
            now - latest.bufferingSince > LinkHealth.RTSP_BUFFER_STALL_MS
        val frozen = latest.frozen
        val fallback = session.shouldFallbackUdpToTcp(now)
        val failed = latest.playerError != null && latest.playerState == FpvHudFormat.PLAYER_ERROR
        val legacyRecovered = stalledReady || stalledBuffer || frozen || fallback || failed
        assertFalse(legacyRecovered)
        assertTrue(session.checkConnectTimeout(recordTransitioning = false, shouldRun = true))
        assertEquals(FpvHudFormat.PLAYER_ERROR, session.ui.value.playerState)
    }
}
