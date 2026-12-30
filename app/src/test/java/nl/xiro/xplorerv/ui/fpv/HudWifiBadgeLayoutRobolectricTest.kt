package nl.xiro.xplorerv.ui.fpv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.ui.theme.XiroTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class HudWifiBadgePortraitRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun portraitWifiBadgeAndTransportStayInsideTopStackWithoutOverlap() {
        setHud(showBadge = true)
        assertHud()
    }

    private fun setHud(showBadge: Boolean) {
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    FpvHudOverlay(
                        model = hudModel(showBadge),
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

    private fun assertHud() {
        composeRule.onNodeWithTag("fpv-hud-top").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-rtsp-transport").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-wifi").assertIsDisplayed()
        val top = composeRule.onNodeWithTag("fpv-hud-top").getUnclippedBoundsInRoot()
        val presets = composeRule.onNodeWithTag("fpv-stream-preset-strip").getUnclippedBoundsInRoot()
        val photo = composeRule.onNodeWithTag("fpv-photo").getUnclippedBoundsInRoot()
        assertTrue(presets.top >= top.bottom)
        assertFalse(overlaps(top, presets))
        assertFalse(overlaps(top, photo))
        assertFalse(overlaps(presets, photo))
    }

    private fun hudModel(showBadge: Boolean) = FpvHudModel(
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
            rssiDbm = -58,
            linkSpeedMbps = 72,
            frequencyMhz = 2437,
            channel = 6,
        ),
        playerState = "Live",
        videoWidth = 1280,
        videoHeight = 720,
        videoFps = 30f,
        videoCodec = null,
        latencyMs = null,
        playerError = null,
        heartbeatOk = true,
        modeRaw = null,
        recording = false,
        recordingSeconds = null,
        freeSdBytes = 2_000_000_000,
        remainingPhotos = 10,
        camReg = 1,
        firmware = null,
        statusChips = emptyList(),
        clockWarning = false,
        captureListening = false,
        capturePill = "",
        captureBytesSent = 0,
        cameraOnline = true,
        streamStatsVisible = true,
        wasLive = true,
        showWifiHudBadge = showBadge,
        rtspTransportLabel = "UDP",
    )

    private fun overlaps(a: DpRect, b: DpRect): Boolean {
        return a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class HudWifiBadgeLandscapeRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun landscapeWifiBadgeDoesNotCollideWithPresetsOrShutter() {
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    FpvHudOverlay(
                        model = FpvHudModel(
                            hudVisible = true,
                            fullscreen = true,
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
                                rssiDbm = -58,
                                linkSpeedMbps = 72,
                                frequencyMhz = 2437,
                                channel = 6,
                            ),
                            playerState = "Live",
                            videoWidth = 1280,
                            videoHeight = 720,
                            videoFps = 30f,
                            videoCodec = null,
                            latencyMs = null,
                            playerError = null,
                            heartbeatOk = true,
                            modeRaw = null,
                            recording = false,
                            recordingSeconds = null,
                            freeSdBytes = 2_000_000_000,
                            remainingPhotos = 10,
                            camReg = 1,
                            firmware = null,
                            statusChips = emptyList(),
                            clockWarning = false,
                            captureListening = false,
                            capturePill = "",
                            captureBytesSent = 0,
                            cameraOnline = true,
                            streamStatsVisible = true,
                            wasLive = true,
                            showWifiHudBadge = true,
                            rtspTransportLabel = "UDP",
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
        composeRule.onNodeWithTag("fpv-wifi").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-rtsp-transport").assertIsDisplayed()
        val top = composeRule.onNodeWithTag("fpv-hud-top").getUnclippedBoundsInRoot()
        val presets = composeRule.onNodeWithTag("fpv-stream-preset-strip").getUnclippedBoundsInRoot()
        val photo = composeRule.onNodeWithTag("fpv-photo").getUnclippedBoundsInRoot()
        assertTrue(presets.top >= top.bottom)
        assertFalse(top.left < presets.right && top.right > presets.left && top.top < presets.bottom && top.bottom > presets.top)
        assertFalse(presets.left < photo.right && presets.right > photo.left && presets.top < photo.bottom && presets.bottom > photo.top)
    }
}
