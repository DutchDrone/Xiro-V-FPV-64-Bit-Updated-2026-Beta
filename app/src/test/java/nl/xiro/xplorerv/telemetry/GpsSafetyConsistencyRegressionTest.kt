package nl.xiro.xplorerv.telemetry

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.ui.fpv.FpvHudModel
import nl.xiro.xplorerv.ui.fpv.FpvHudOverlay
import nl.xiro.xplorerv.ui.fpv.FpvUiState
import nl.xiro.xplorerv.ui.theme.XiroTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class, qualifiers = "en-w411dp-h891dp-xxhdpi")
class GpsSafetyConsistencyRegressionTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.flightLog.clear()
        app.gpsFixSafety.reset()
    }

    @Test
    fun sameJumpInputIsAcceptedInstantlyAndRejectedByTracker() {
        val settings = AppSettings.defaults()
        assertTrue(settings.gpsMasked)
        assertTrue(settings.gpsRedacted)

        val steady = live(DamSquareFrames.valid(utcSecond = 1), packets = 1)
        val jumped = live(shiftedDamFrame(), packets = 2)
        val tracker = GpsFixSafetyTracker()

        assertTrue(GpsFixSafety.instantOk(steady))
        assertTrue(tracker.evaluate(steady, nowMs = 1_000L))
        assertTrue(GpsFixSafety.instantOk(jumped))
        assertFalse(tracker.evaluate(jumped, nowMs = 1_200L))
    }

    @Test
    fun hudVoiceHistoryAndSpeedShareOneDecisionForTheSameJump() {
        val settings = AppSettings.defaults()
        val steadyFrame = decode(DamSquareFrames.valid(utcSecond = 1))
        val jumpedFrame = decode(shiftedDamFrame())
        val hudTracker = GpsFixSafetyTracker()
        val telemetryTracker = GpsFixSafetyTracker()

        var now = 1_000L
        tick(settings, steadyFrame, packets = 1, nowMs = now)
        val hudSafeSteady = hudTracker.evaluate(live(steadyFrame, 1), now)
        val telemetrySafeSteady = telemetryTracker.evaluate(live(steadyFrame, 1), now)
        assertTrue(hudSafeSteady)
        assertTrue(telemetrySafeSteady)

        now = 1_200L
        tick(settings, jumpedFrame, packets = 2, nowMs = now)
        val hudSafe = hudTracker.evaluate(live(jumpedFrame, 2), now)
        val telemetrySafe = telemetryTracker.evaluate(live(jumpedFrame, 2), now)
        assertFalse(hudSafe)
        assertEquals(hudSafe, telemetrySafe)

        var packets = 3
        while (now < 22_000L) {
            now += 500L
            tick(settings, jumpedFrame, packets = packets, nowMs = now)
            packets += 1
        }
        app.flightSafety.finishSession(nowMs = now)
        val entry = app.flightLog.readAll().single()
        assertTrue(
            "flight history must record the GPS loss that HUD already rejected",
            entry.gpsLostCount >= 1,
        )
        assertEquals("WARNING", entry.peakAlert)
    }

    @Test
    fun finishSessionDoesNotHideAJumpThatHappenedWhileStopped() {
        val settings = AppSettings.defaults()
        val steady = decode(DamSquareFrames.valid(utcSecond = 1))
        val jumped = decode(shiftedDamFrame())
        tick(settings, steady, packets = 1, nowMs = 1_000L)
        assertTrue(app.gpsFixSafety.lastSafe())
        app.flightSafety.finishSession(nowMs = 1_100L)
        tick(settings, jumped, packets = 2, nowMs = 1_200L)
        assertFalse(app.gpsFixSafety.lastSafe())
    }

    @Test
    fun recomposingHudMustKeepTheRejectedJumpUnsafe() {
        val settings = AppSettings.defaults()
        val steady = decode(DamSquareFrames.valid(utcSecond = 1))
        val jumped = decode(shiftedDamFrame())
        tick(settings, steady, packets = 1, nowMs = 1_000L)
        tick(settings, jumped, packets = 2, nowMs = 1_200L)

        var snapshot by mutableStateOf(live(jumped, 2))
        var gpsFixSafe by mutableStateOf(app.gpsFixSafety.lastSafe())
        var showHud by mutableStateOf(true)
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    if (showHud) {
                        FpvHudOverlay(
                            model = hudModel(snapshot, gpsFixSafe),
                            onToggleHud = {},
                            onToggleFullscreen = {},
                            onToggleLiveRefresh = {},
                            onPhoto = {},
                            onToggleRecord = {},
                            onMode = {},
                            onTimeSync = {},
                            onToggleCapture = {},
                            onShareCapture = {},
                            onOpenTelemetry = {},
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithContentDescription("GPS fix not safe").assertExists()

        showHud = false
        composeRule.waitForIdle()
        showHud = true
        snapshot = live(jumped, 2)
        gpsFixSafe = app.gpsFixSafety.lastSafe()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("GPS fix not safe").assertExists()
    }

    private fun tick(settings: AppSettings, frame: DecodedFlightState, packets: Int, nowMs: Long) {
        app.flightSafety.onTick(
            settings = settings,
            state = FpvUiState(udp6800 = live(frame, packets)),
            playerState = "Live",
            playerError = null,
            wasLive = true,
            reconnectAttempt = 0,
            rssiDbm = -50,
            adaptiveSteppedDown = false,
            nowMs = nowMs,
        )
    }

    private fun live(frame: ByteArray, packets: Int): Udp6800LiveSnapshot = live(decode(frame), packets)

    private fun live(frame: DecodedFlightState, packets: Int): Udp6800LiveSnapshot {
        return Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            validPackets = packets,
            lastFrame = frame,
            lastHex = DamSquareFrames.hex(DamSquareFrames.valid(utcSecond = packets.coerceAtMost(59))),
            ageMs = 40L,
        )
    }

    private fun shiftedDamFrame(): ByteArray {
        val raw = DamSquareFrames.valid(utcSecond = 2)
        val lat = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).getFloat(3)
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).putFloat(3, lat + 0.001f)
        raw[97] = XiroTelemetryDecoder.checksum(raw).toByte()
        return raw
    }

    private fun decode(data: ByteArray): DecodedFlightState {
        val result = XiroTelemetryDecoder.decode(data)
        check(result is DecodeResult.Ok)
        return result.frame
    }

    private fun hudModel(udp: Udp6800LiveSnapshot, gpsFixSafe: Boolean): FpvHudModel {
        return FpvHudModel(
            hudVisible = true,
            fullscreen = false,
            liveRefresh = true,
            wifi = WifiSnapshot(
                wifiConnected = true,
                ssid = "XIRO",
                ssidPermissionGranted = true,
                deviceIp = "192.168.2.100",
                gateway = "192.168.2.254",
                subnet = "255.255.255.0",
                wifiBound = true,
                boundNetworkLabel = "wifi",
                mobileDataActive = false,
                note = null,
                rssiDbm = -52,
                signalBars = 4,
            ),
            playerState = "Live",
            videoWidth = 1280,
            videoHeight = 720,
            videoFps = 30f,
            videoCodec = "avc1.4D001F",
            latencyMs = 23,
            playerError = null,
            heartbeatOk = true,
            modeRaw = null,
            recording = false,
            recordingSeconds = null,
            freeSdBytes = null,
            remainingPhotos = null,
            camReg = null,
            firmware = null,
            statusChips = emptyList(),
            clockWarning = false,
            captureListening = false,
            capturePill = "",
            captureBytesSent = 0,
            udp6800 = udp,
            gpsFixSafe = gpsFixSafe,
            privacyMaskGps = true,
            gpsRedactedExport = true,
            wasLive = true,
        )
    }
}
