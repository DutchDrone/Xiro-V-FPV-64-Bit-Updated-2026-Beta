package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class SettingInfoRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun cameraAndAdvancedShowConcreteValuesAndInfoSheets() {
        composeRule.onNodeWithText("Camera").performClick()
        composeRule.scrollCameraTo("camera-ev")
        composeRule.onNodeWithTag("camera-ev").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-hdr")
        composeRule.onNodeWithTag("camera-hdr").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-iso")
        composeRule.onNodeWithTag("camera-iso").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-photo-size")
        composeRule.onNodeWithTag("camera-photo-size-value").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-photo-size-info").performClick()
        composeRule.onNodeWithTag("camera-photo-size-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Wat doet het").assertIsDisplayed()
        composeRule.onNodeWithText("exacte mapping niet bevestigd op UG3300", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("camera-photo-size-info-close").performClick()

        composeRule.scrollCameraTo("camera-bitrate")
        composeRule.onNodeWithTag("camera-bitrate-info").performClick()
        composeRule.onNodeWithTag("camera-bitrate-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Wat doet het").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-bitrate-info-close").performClick()

        composeRule.scrollCameraTo("camera-flicker")
        composeRule.onAllNodesWithText("50 Hz (EU)")[0].assertIsDisplayed()
        composeRule.onAllNodesWithText("60 Hz (US)")[0].assertIsDisplayed()

        composeRule.onNodeWithText("Opties").performClick()
        composeRule.onNodeWithTag("options-battery-value").assertIsDisplayed()
        composeRule.onNodeWithText("Aan · 30%/20%").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").performClick()
        composeRule.scrollAdvancedTo("advanced-buffer")
        composeRule.onNodeWithTag("advanced-buffer-value").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-buffer-value").assertTextEquals("1000 / 2500 / 250 / 500 ms")
        composeRule.onNodeWithTag("advanced-buffer-info").performClick()
        composeRule.onNodeWithTag("advanced-buffer-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Afweging").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-buffer-info-close").performClick()
        composeRule.onNodeWithTag("advanced-buffer-info-sheet").assertDoesNotExist()
    }
}
