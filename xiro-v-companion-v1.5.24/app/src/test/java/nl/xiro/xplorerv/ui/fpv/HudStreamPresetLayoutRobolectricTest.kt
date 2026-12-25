package nl.xiro.xplorerv.ui.fpv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpRect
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
class HudStreamPresetLayoutRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun portraitHudShowsAutoAndDistinctBitratesWithBannerBelowPresets() {
        assertHudLayout()
    }

    private fun assertHudLayout() {
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    FpvHudOverlay(
                        model = hudModel(),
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
        composeRule.onNodeWithTag("fpv-stream-preset-auto").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-stream-preset-range").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-stream-preset-balanced").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-stream-preset-sharp").assertIsDisplayed()
        composeRule.onNodeWithText("Bereik · 188 KB/s").assertIsDisplayed()
        composeRule.onNodeWithText("Gebalanceerd · 375 KB/s").assertIsDisplayed()
        composeRule.onNodeWithText("Scherp · 563 KB/s").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-photo-hint").assertIsDisplayed()

        val top = composeRule.onNodeWithTag("fpv-hud-top").getUnclippedBoundsInRoot()
        val presets = composeRule.onNodeWithTag("fpv-stream-preset-strip").getUnclippedBoundsInRoot()
        val banner = composeRule.onNodeWithTag("fpv-photo-hint").getUnclippedBoundsInRoot()
        val photo = composeRule.onNodeWithTag("fpv-photo").getUnclippedBoundsInRoot()
        assertTrue("presets sit below the status pill", presets.top >= top.bottom)
        assertTrue("error banner sits below presets", banner.top >= presets.bottom)
        assertFalse("banner overlaps presets", overlaps(banner, presets))
        assertFalse("banner overlaps status pill", overlaps(banner, top))
        assertFalse("banner overlaps photo shutter", overlaps(banner, photo))
    }

    private fun hudModel() = FpvHudModel(
        hudVisible = true,
        fullscreen = false,
        liveRefresh = true,
        wifi = null,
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
        statusChips = listOf("2005=6", "2010=3"),
        clockWarning = false,
        captureListening = false,
        capturePill = "",
        captureBytesSent = 0,
        cameraOnline = true,
        lastXmlError = "Foto cmd=1001 mislukt: ConnectException",
        streamStatsVisible = true,
        wasLive = true,
        streamPreset = "range",
        liveBitrateKb = "188",
    )

    private fun overlaps(a: DpRect, b: DpRect): Boolean {
        return a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "nl-w891dp-h411dp-land-xxhdpi")
class HudStreamPresetLandscapeRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun landscapeHudKeepsBannerBelowPresetsAndClearOfShutter() {
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    FpvHudOverlay(
                        model = FpvHudModel(
                            hudVisible = true,
                            fullscreen = true,
                            liveRefresh = true,
                            wifi = null,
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
                            statusChips = listOf("2005=6", "2010=3"),
                            clockWarning = false,
                            captureListening = false,
                            capturePill = "",
                            captureBytesSent = 0,
                            cameraOnline = true,
                            lastXmlError = "Foto cmd=1001 Status=-5",
                            streamStatsVisible = true,
                            wasLive = true,
                            streamPreset = "sharp",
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
        composeRule.onNodeWithTag("fpv-stream-preset-auto").assertIsDisplayed()
        composeRule.onNodeWithText("Bereik · 188 KB/s").assertIsDisplayed()
        composeRule.onNodeWithText("Gebalanceerd · 375 KB/s").assertIsDisplayed()
        composeRule.onNodeWithText("Scherp · 563 KB/s").assertIsDisplayed()
        val presets = composeRule.onNodeWithTag("fpv-stream-preset-strip").getUnclippedBoundsInRoot()
        val banner = composeRule.onNodeWithTag("fpv-photo-hint").getUnclippedBoundsInRoot()
        val photo = composeRule.onNodeWithTag("fpv-photo").getUnclippedBoundsInRoot()
        val top = composeRule.onNodeWithTag("fpv-hud-top").getUnclippedBoundsInRoot()
        assertTrue(banner.top >= presets.bottom)
        assertFalse(overlaps(banner, presets))
        assertFalse(overlaps(banner, top))
        assertFalse(overlaps(banner, photo))
    }

    private fun overlaps(a: DpRect, b: DpRect): Boolean {
        return a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
    }
}
