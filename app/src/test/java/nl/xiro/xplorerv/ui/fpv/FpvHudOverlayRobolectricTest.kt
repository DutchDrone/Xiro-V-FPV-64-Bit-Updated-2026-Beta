package nl.xiro.xplorerv.ui.fpv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.telemetry.DecodeResult
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.theme.XiroTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class FpvHudOverlayRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hudStripsStayCompactAndControlsLiveInSheet() {
        composeRule.setContent {
            XiroTheme {
                var hud by remember { mutableStateOf(true) }
                var fullscreen by remember { mutableStateOf(false) }
                var privacy by remember { mutableStateOf(true) }
                var crosshair by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize()) {
                    FpvHudOverlay(
                        model = FpvHudModel(
                            hudVisible = hud,
                            fullscreen = fullscreen,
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
                                mobileDataActive = true,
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
                            freeSdBytes = 7131168768,
                            remainingPhotos = 1958,
                            camReg = 1,
                            firmware = "UG3300_C_FW_4.9.1_150827_H",
                            statusChips = listOf("2005=6", "2010=3"),
                            clockWarning = true,
                            captureListening = false,
                            capturePill = "6666: 0 B · 6662: 0 B · 6660: 0 B",
                            captureBytesSent = 0,
                            udp6800 = liveDamSquare(),
                            privacyMaskGps = privacy,
                            gpsRedactedExport = true,
                            crosshair = crosshair,
                            cameraOnline = true,
                            wasLive = true,
                        ),
                        onToggleHud = { hud = !hud },
                        onToggleFullscreen = { fullscreen = !fullscreen },
                        onToggleLiveRefresh = {},
                        onPhoto = {},
                        onToggleRecord = {},
                        onMode = {},
                        onTimeSync = {},
                        onToggleCapture = {},
                        onShareCapture = {},
                        onOpenTelemetry = {},
                        onTogglePrivacy = { privacy = !privacy },
                        onToggleCrosshair = { crosshair = !crosshair },
                    )
                }
            }
        }

        val top = composeRule.onNodeWithTag("fpv-hud-top").assertIsDisplayed().getUnclippedBoundsInRoot()
        val bottom = composeRule.onNodeWithTag("fpv-hud-bottom").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("top strip ${top.height} > 44.dp", top.height <= 44.dp)
        assertTrue("bottom strip ${bottom.height} > 48.dp", bottom.height <= 48.dp)

        composeRule.onNodeWithTag("fpv-heading").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-flight-d").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-gps-safety").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-flight-gps").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-speed").assertIsDisplayed()
        composeRule.onNodeWithText("D").assertIsDisplayed()
        composeRule.onNodeWithText("GPS").assertIsDisplayed()
        composeRule.onNodeWithText("SPD").assertIsDisplayed()
        composeRule.onNodeWithText("SD").assertIsDisplayed()
        composeRule.onNodeWithText("RES").assertIsDisplayed()
        composeRule.onNodeWithText("720p·30").assertIsDisplayed()
        composeRule.onNodeWithText("7,13 GB", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(FpvHudFormat.MASKED_GPS).assertIsDisplayed()
        composeRule.onNodeWithText("52.373", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("4.892", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("4.893", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("52.372", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("4.899", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("483 m").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-home-arrow").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-photo").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-record").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-clock-dot").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-tune").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-fullscreen").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-detection-note").assertDoesNotExist()

        composeRule.onNodeWithText("SAT —").assertDoesNotExist()
        composeRule.onNodeWithText("H —").assertDoesNotExist()
        composeRule.onNodeWithText("V —").assertDoesNotExist()
        composeRule.onNodeWithText("GMB —").assertDoesNotExist()
        composeRule.onNodeWithText("Capture").assertDoesNotExist()
        composeRule.onNodeWithText("b[83]").assertDoesNotExist()
        composeRule.onNodeWithText("min", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Foto").assertDoesNotExist()
        composeRule.onNodeWithText("HUD uit").assertDoesNotExist()
        composeRule.onNodeWithText("Volledig scherm").assertDoesNotExist()
        composeRule.onNodeWithText("Cameraklok 1969/1970 of niet gezet").assertDoesNotExist()
        composeRule.onNodeWithText("Anonieme export (GPS wissen)").assertDoesNotExist()
        composeRule.onNodeWithTag("fpv-sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("fpv-capture").assertDoesNotExist()
        composeRule.onNodeWithText("BEELD WEG").assertDoesNotExist()
        composeRule.onNodeWithText("NO VIDEO").assertDoesNotExist()

        composeRule.onNodeWithTag("fpv-flight-gps").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("52.373", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-flight-gps").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(FpvHudFormat.MASKED_GPS).assertIsDisplayed()
        composeRule.onNodeWithText("52.373", substring = true).assertDoesNotExist()

        composeRule.onNodeWithTag("fpv-tune").performClick()
        composeRule.onNodeWithTag("fpv-sheet-content").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-hud-toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-crosshair-toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-home-line").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("52.372", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("4.899", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("fpv-detect-toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("fpv-capture").assertDoesNotExist()
        composeRule.onNodeWithTag("fpv-zoom-2").assertIsDisplayed()
    }

    @Test
    fun hudSurvivesHomeGpsAppearingWhileCameraRtspIsUnreachable() {
        var live by mutableStateOf(liveWithoutHome())
        var playerState by mutableStateOf(FpvHudFormat.PLAYER_ERROR)
        var playerError by mutableStateOf<String?>("SocketTimeoutException: failed to connect to /192.168.1.254:554")
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    FpvHudOverlay(
                        model = FpvHudModel(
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
                            playerState = playerState,
                            videoWidth = null,
                            videoHeight = null,
                            videoFps = null,
                            videoCodec = null,
                            latencyMs = null,
                            playerError = playerError,
                            heartbeatOk = false,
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
                            capturePill = "6666: 0 B · 6662: 0 B · 6660: 0 B",
                            captureBytesSent = 0,
                            udp6800 = live,
                            privacyMaskGps = true,
                            gpsRedactedExport = true,
                            cameraOnline = false,
                            reconnectAttempt = 2,
                            wasLive = false,
                        ),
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

        composeRule.onNodeWithTag("fpv-hud-top").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-home-arrow").assertDoesNotExist()
        composeRule.onNodeWithText("52.373", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("4.899", substring = true).assertDoesNotExist()

        live = liveDamSquare()
        playerState = FpvHudFormat.PLAYER_BUFFERING
        playerError = "RTSP timeout"
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fpv-hud-bottom").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-home-arrow").assertIsDisplayed()
        composeRule.onNodeWithText("483 m").assertIsDisplayed()
        composeRule.onNodeWithText(FpvHudFormat.MASKED_GPS).assertIsDisplayed()
        composeRule.onNodeWithText("52.373", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("52.372", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("4.899", substring = true).assertDoesNotExist()
    }

    private fun liveWithoutHome(): Udp6800LiveSnapshot {
        val raw = "0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f"
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        for (i in 11..18) raw[i] = 0
        raw[29] = 0
        raw[97] = XiroTelemetryDecoder.checksum(raw).toByte()
        val decoded = XiroTelemetryDecoder.decode(raw)
        check(decoded is DecodeResult.Ok)
        return Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            hz = 5.0,
            validPackets = 5,
            lastFrame = decoded.frame,
            ageMs = 40L,
        )
    }

    private fun liveDamSquare(): Udp6800LiveSnapshot {
        val raw = "0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f"
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val decoded = XiroTelemetryDecoder.decode(raw)
        check(decoded is DecodeResult.Ok)
        return Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            hz = 5.0,
            validPackets = 8,
            lastFrame = decoded.frame,
            ageMs = 40L,
        )
    }
}
