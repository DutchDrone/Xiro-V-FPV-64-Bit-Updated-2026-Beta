package nl.xiro.xplorerv.v1530

import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.diag.UnifiedLogExport
import nl.xiro.xplorerv.diag.UnifiedLogInput
import nl.xiro.xplorerv.net.LiveEdgeCatchUp
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class V1530OwnerLogRegressionTest {
    private lateinit var clock: FakeMonotonicClock

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 20_000L)
        Clocks.monotonic = clock
        assertTrue(AppSettings.defaults().gpsMasked)
        assertTrue(AppSettings.defaults().gpsRedacted)
        assertFalse(AppSettings.defaults().photoAutoModeSwitch)
    }

    @After
    fun tearDown() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        runCatching { app.rtspSession.stopRelease() }
        Clocks.resetForTests()
    }

    @Test
    fun ownerLogReplayBuffered1033Gap405OnTcpDoesNotSeekAndKeepsSpeed1() {
        val bufferedMs = 1_033L
        val gapMs = 405L
        val thresholdMs = AppSettings.defaults().liveEdgeCatchUpMs
        assertEquals(800, thresholdMs)
        assertTrue(
            "owner-log values still match the v1.5.29 catch-up trigger",
            LiveEdgeCatchUp.shouldCatchUp(bufferedMs, gapMs, live = true, thresholdMs = thresholdMs.toLong()),
        )

        val holder = readMain("java/nl/xiro/xplorerv/net/RtspSessionHolder.kt")
        assertFalse(
            "v1.5.29 catch-up invoked seekToDefaultPosition; v1.5.30 must not",
            holder.contains("seekToDefaultPosition"),
        )
        assertFalse(holder.contains("seekTo("))
        assertFalse(holder.contains("playbackParameters"))
        assertFalse(holder.contains("setPlaybackParameters"))
        assertFalse(holder.contains("maybeCatchUpLiveEdge"))

        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val session = app.rtspSession
        val settings = AppSettings.defaults().copy(rtspTransport = RtspTransport.TCP)
        session.start(settings, RtspTransport.TCP)
        session.noteRenderedFrame()
        assertTrue(session.ui.value.firstFrameRendered)
        assertEquals("TCP", session.ui.value.rtpTransport)
        clock.advance(gapMs)
        session.liveBufferedOverrideMs = bufferedMs
        session.refreshMeasuredStats()
        assertEquals(bufferedMs, session.lastBufferedDurationMs)
        assertEquals(1.0f, session.rtspPlaybackSpeed)
        assertEquals(0, session.rtspSeekCount)
        assertFalse(session.ui.value.frozen)
    }

    @Test
    fun rtspPlayerNeverSeeksOrChangesPlaybackSpeedOutsideRestartOrStop() {
        val holder = readMain("java/nl/xiro/xplorerv/net/RtspSessionHolder.kt")
        val mainRoot = File("src/main/java/nl/xiro/xplorerv").takeIf { it.exists() }
            ?: File("app/src/main/java/nl/xiro/xplorerv")
        val hits = mutableListOf<String>()
        mainRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            if (text.contains("seekToDefaultPosition") ||
                Regex("""\bseekTo\s*\(""").containsMatchIn(text) ||
                text.contains("setPlaybackParameters") ||
                text.contains("playbackParameters")
            ) {
                hits += file.path
            }
        }
        assertTrue("RTSP seek or playback-speed calls remain: $hits", hits.isEmpty())
        assertFalse(holder.contains("seekToDefaultPosition"))
        assertFalse(holder.contains(".seekTo("))
        assertFalse(holder.contains("playbackParameters"))
        assertTrue(holder.contains("fun start("))
        assertTrue(holder.contains("fun stopRelease("))
        assertTrue(holder.contains("fun recoverFrozen("))
        assertTrue(holder.contains("fun restartAfterError("))
        assertTrue(holder.contains("fun fallbackTransport("))
    }

    @Test
    fun liveEdgeSliderIsGoneAndExportShowsCatchUpOff() {
        val advanced = readMain("java/nl/xiro/xplorerv/ui/meer/AdvancedScreen.kt")
        assertFalse(advanced.contains("wifi-tuning-live-edge"))
        assertFalse(advanced.contains("Live-edge"))
        assertFalse(advanced.contains("liveEdgeCatchUpMs"))
        val export = UnifiedLogExport.render(
            UnifiedLogInput(
                generatedAtMs = 1_735_171_200_000L,
                versionName = "1.5.30",
                versionCode = 36,
                packageName = "nl.xiro.xplorerv",
                deviceManufacturer = "Robolectric",
                deviceModel = "test",
                sdkInt = 34,
                settings = AppSettings.defaults(),
                wifiDbm = -27,
                wifiMbps = 144,
                wifiChannel = 6,
                wifiFrequencyMhz = 2437,
                wifiLockAcquired = true,
                wifiBound = true,
                bindState = "CONFIRMED",
                rtspTransport = "TCP",
                videoWidth = 640,
                videoHeight = 360,
                fps = 30f,
                kbps = 2000,
                sdpAsKbps = 2000,
                cmd3002 = "<Cmd>3002</Cmd>",
                cmd3014 = "<Cmd>3014</Cmd>",
                liveSize2010 = "3",
                liveBitrate2014 = "563",
                sdFree = "7131168768",
                cameraWrites = "cmd=2014 requested=563",
                linkEvents = "rtsp info: live",
                udp = Udp6800LiveSnapshot(
                    listening = true,
                    validPackets = 1,
                    hz = 4.8,
                    lastFrame = null,
                    lastHex = "",
                    jsonl = "",
                    bytesSent = 0,
                ),
                tcpStats = emptyList(),
                tcpBytesSent = 0,
                udpBytesSent = 0,
            ),
            gpsRedacted = true,
        )
        assertTrue(export.contains("liveCatchUp=off"))
        assertFalse(export.contains("liveEdgeCatchUpMs="))
        assertEquals(800, AppSettings.defaults().liveEdgeCatchUpMs)
    }

    private fun readMain(relative: String): String {
        val file = File("src/main/$relative").takeIf { it.exists() } ?: File("app/src/main/$relative")
        return file.readText()
    }
}
