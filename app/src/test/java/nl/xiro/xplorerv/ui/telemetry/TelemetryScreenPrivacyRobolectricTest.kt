package nl.xiro.xplorerv.ui.telemetry

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.DecodeResult
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.theme.XiroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class TelemetryScreenPrivacyRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun damSquareDroneAndHomeStayHiddenUntilLocationMaskIsToggledOff() {
        composeRule.setContent {
            XiroTheme {
                TelemetryScreen(
                    settings = AppSettings.defaults(),
                    previewState = damSquareState(privacyMaskGps = true),
                )
            }
        }

        composeRule.onNodeWithText("Locatie & Home tonen").performScrollTo().assertIsDisplayed()
        assertHidden("52.373")
        assertHidden("4.892")
        assertHidden("52.372")
        assertHidden("4.899")
        composeRule.onNodeWithTag("telemetry-udp-hex").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0e7e5142", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("86c99c40", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("bf7d5142", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Verborgen", substring = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Locatie & Home tonen").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Locatie & Home maskeren").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("52.37310").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("4.89250").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("52.37280").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("4.89960").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry-udp-hex").performScrollTo()
        composeRule.onNodeWithText("0e7e5142", substring = true).assertExists()
        composeRule.onNodeWithText("86c99c40", substring = true).assertExists()
        composeRule.onNodeWithText("bf7d5142", substring = true).assertExists()
    }

    private fun assertHidden(fragment: String) {
        composeRule.onAllNodesWithText(fragment, substring = true).fetchSemanticsNodes().forEach { node ->
            throw AssertionError("masked telemetry still shows $fragment in $node")
        }
    }

    private fun damSquareState(privacyMaskGps: Boolean): TelemetryUiState {
        val hex = "0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f"
        val raw = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val decoded = XiroTelemetryDecoder.decode(raw)
        check(decoded is DecodeResult.Ok)
        return TelemetryUiState(
            udp6800 = Udp6800LiveSnapshot(
                listening = true,
                stale = false,
                hz = 5.0,
                validPackets = 8,
                lastFrame = decoded.frame,
                lastHex = hex,
            ),
            privacyMaskGps = privacyMaskGps,
            gpsRedactedExport = true,
        )
    }
}
