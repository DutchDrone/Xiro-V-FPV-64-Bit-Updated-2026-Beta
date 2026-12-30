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
import nl.xiro.xplorerv.vision.DetectionBox
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class HitBoxOverlayLayoutRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hitBoxStatusSlotDoesNotOverlapHudStatsOrControls() {
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    DetectionOverlay(
                        boxes = listOf(DetectionBox(0.1f, 0.05f, 0.4f, 0.3f, "persoon", 0.87f)),
                        topInsetPx = 180f,
                        bottomInsetPx = 80f,
                    )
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
                            playerState = "Live",
                            videoWidth = 1280,
                            videoHeight = 720,
                            videoFps = 30f,
                            videoCodec = "avc1",
                            latencyMs = 20,
                            playerError = null,
                            heartbeatOk = true,
                            modeRaw = null,
                            recording = false,
                            recordingSeconds = null,
                            freeSdBytes = 7131168768,
                            remainingPhotos = 10,
                            camReg = 1,
                            firmware = "UG3300",
                            statusChips = emptyList(),
                            clockWarning = false,
                            captureListening = false,
                            capturePill = "",
                            captureBytesSent = 0,
                            cameraOnline = true,
                            detectionOn = true,
                            detectionNote = "HitBox · Wacht",
                            streamStatsVisible = true,
                            wasLive = true,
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

        val badge = composeRule.onNodeWithTag("fpv-detection-note").assertIsDisplayed().getUnclippedBoundsInRoot()
        val chip = composeRule.onNodeWithTag("fpv-detect-chip").assertIsDisplayed().getUnclippedBoundsInRoot()
        val top = composeRule.onNodeWithTag("fpv-hud-top").assertIsDisplayed().getUnclippedBoundsInRoot()
        val stats = composeRule.onNodeWithTag("fpv-stream-stats").assertIsDisplayed().getUnclippedBoundsInRoot()
        val bottom = composeRule.onNodeWithTag("fpv-hud-bottom").assertIsDisplayed().getUnclippedBoundsInRoot()
        val photo = composeRule.onNodeWithTag("fpv-photo").assertIsDisplayed().getUnclippedBoundsInRoot()
        val record = composeRule.onNodeWithTag("fpv-record").assertIsDisplayed().getUnclippedBoundsInRoot()
        val speed = composeRule.onNodeWithTag("fpv-speed").assertIsDisplayed().getUnclippedBoundsInRoot()
        val ai = composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed().getUnclippedBoundsInRoot()
        val stack = composeRule.onNodeWithTag("fpv-hud-top-stack").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Portrait HitBox stays inside the dedicated top stack slot", inside(badge, stack))
        val wifi = composeRule.onNodeWithTag("fpv-wifi").assertIsDisplayed().getUnclippedBoundsInRoot()
        val heading = composeRule.onNodeWithTag("fpv-heading").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Portrait keeps HitBox below the top telemetry bar", badge.top >= top.bottom)
        assertTrue("Portrait HitBox chip stays with the dedicated slot", chip.top >= top.bottom)
        assertTrue("Portrait HitBox sits below stream stats", badge.top >= stats.bottom)
        listOf(stats, bottom, photo, record, speed, ai, wifi, heading, top).forEach { other ->
            assertFalse("HitBox badge overlaps $other", overlaps(badge, other))
        }
        assertFalse("AI toggle overlaps top HUD", overlaps(ai, top))
        assertFalse("AI toggle overlaps photo shutter", overlaps(ai, photo))
        assertFalse("AI toggle overlaps record shutter", overlaps(ai, record))
    }

    private fun overlaps(a: DpRect, b: DpRect): Boolean {
        return a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
    }

    private fun inside(inner: DpRect, outer: DpRect): Boolean {
        return inner.left >= outer.left && inner.right <= outer.right &&
            inner.top >= outer.top && inner.bottom <= outer.bottom
    }
}
