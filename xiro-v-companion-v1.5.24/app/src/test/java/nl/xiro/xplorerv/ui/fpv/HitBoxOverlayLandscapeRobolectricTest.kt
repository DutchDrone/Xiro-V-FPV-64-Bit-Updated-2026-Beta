package nl.xiro.xplorerv.ui.fpv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
@Config(sdk = [34], qualifiers = "nl-w891dp-h411dp-land-xxhdpi")
class HitBoxOverlayLandscapeRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun landscapeHitBoxStatusDoesNotOverlapHudOrControls() {
        composeRule.setContent {
            XiroTheme {
                Box(Modifier.fillMaxSize()) {
                    FpvHudOverlay(
                        model = FpvHudModel(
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
                            recording = true,
                            recordingSeconds = 12,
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
                            detectionOn = true,
                            detectionNote = "HitBox · 2",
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
        val top = composeRule.onNodeWithTag("fpv-hud-top").assertIsDisplayed().getUnclippedBoundsInRoot()
        val ai = composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Landscape parks HitBox inside the top telemetry bar", inside(badge, top))
        listOf("fpv-stream-stats", "fpv-hud-bottom", "fpv-photo", "fpv-record", "fpv-speed", "fpv-battery", "fpv-wifi").forEach { tag ->
            val other = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertFalse("HitBox badge overlaps $tag", overlaps(badge, other))
        }
        assertFalse("HitBox badge overlaps AI toggle", overlaps(badge, ai))
        val photo = composeRule.onNodeWithTag("fpv-photo").getUnclippedBoundsInRoot()
        val record = composeRule.onNodeWithTag("fpv-record").getUnclippedBoundsInRoot()
        assertFalse("AI toggle overlaps photo shutter", overlaps(ai, photo))
        assertFalse("AI toggle overlaps record shutter", overlaps(ai, record))
        composeRule.onNodeWithTag("fpv-detect-chip").assertIsDisplayed()
    }

    private fun overlaps(a: DpRect, b: DpRect): Boolean {
        return a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
    }

    private fun inside(inner: DpRect, outer: DpRect): Boolean {
        return inner.left >= outer.left && inner.right <= outer.right &&
            inner.top >= outer.top && inner.bottom <= outer.bottom
    }
}
