package nl.xiro.xplorerv.net

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import nl.xiro.xplorerv.ui.fpv.FpvViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class RtspFrameEmissionRegressionTest {
    private lateinit var app: XiroApp
    private lateinit var clock: FakeMonotonicClock

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 20_000L)
        Clocks.monotonic = clock
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        runCatching { app.rtspSession.stopRelease(intentional = true) }
        runCatching { app.udp6800Listener.stop() }
        Clocks.resetForTests()
    }

    @Test
    fun threeHundredRenderedFramesEmitUiAtMostTwice() {
        val session = app.rtspSession
        session.start(AppSettings.defaults().copy(rtspTransport = RtspTransport.TCP), RtspTransport.TCP)
        val afterStart = session.ui.value
        var last = afterStart
        var emissions = 0
        repeat(300) {
            clock.advance(33)
            session.noteRenderedFrame()
            val now = session.ui.value
            if (now != last) {
                emissions += 1
                last = now
            }
        }
        assertTrue(
            "noteRenderedFrame emitted ui $emissions times for 300 frames",
            emissions <= 2,
        )
        assertTrue(session.lastRenderedFrameAt() > 0L)
        assertEquals(FpvHudFormat.PLAYER_LIVE, session.ui.value.playerState)
        assertTrue(session.ui.value.firstFrameRendered)
    }

    @Test
    fun firstRenderedFrameStillMovesConnectingToLiveOnce() {
        val session = app.rtspSession
        session.start(AppSettings.defaults().copy(rtspTransport = RtspTransport.TCP), RtspTransport.TCP)
        assertEquals(FpvHudFormat.PLAYER_CONNECTING, session.ui.value.playerState)
        session.noteRenderedFrame()
        assertEquals(FpvHudFormat.PLAYER_LIVE, session.ui.value.playerState)
        assertTrue(session.ui.value.firstFrameRendered)
        val live = session.ui.value
        clock.advance(33)
        session.noteRenderedFrame()
        assertEquals(live.playerState, session.ui.value.playerState)
        assertTrue(session.lastRenderedFrameAt() >= live.lastRenderedFrameAt)
    }

    @Test
    fun thirtyFpsForTenSecondsKeepsHolderAndAlertObserverBounded() {
        val session = app.rtspSession
        val vm = FpvViewModel(app)
        vm.startRtspWatch()
        session.start(AppSettings.defaults().copy(rtspTransport = RtspTransport.TCP), RtspTransport.TCP)
        shadowOf(Looper.getMainLooper()).idle()

        var lastUi = session.ui.value
        var lastState = vm.state.value
        var uiEmissions = 0
        var stateEmissions = 0
        val started = System.currentTimeMillis()
        var frames = 0
        while (System.currentTimeMillis() - started < 10_000L) {
            clock.advance(33)
            vm.noteVideoFrame()
            shadowOf(Looper.getMainLooper()).idle()
            val ui = session.ui.value
            if (ui != lastUi) {
                uiEmissions += 1
                lastUi = ui
            }
            val state = vm.state.value
            if (state != lastState) {
                stateEmissions += 1
                lastState = state
            }
            frames += 1
            Thread.sleep(33)
        }
        assertTrue("frames=$frames", frames >= 250)
        assertTrue("rtsp ui emissions=$uiEmissions frames=$frames", uiEmissions <= 40)
        assertTrue("fpv state emissions=$stateEmissions", stateEmissions <= 40)
        assertEquals(FpvHudFormat.PLAYER_LIVE, session.ui.value.playerState)
        assertTrue(session.lastRenderedFrameAt() > 0L)
    }
}
