package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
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
class GpsEraseSafetyRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun eraseGpsSitsUnderSafetyBelowGpsMaskAndVoiceShowsActiveValue() {
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-gps-mask")
        composeRule.onNodeWithTag("options-gps-mask").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-gps-erase")
        composeRule.onNodeWithTag("options-gps-erase").assertIsDisplayed()
        composeRule.onNodeWithTag("options-gps-erase-button").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-voice")
        composeRule.onNodeWithTag("options-voice").assertIsDisplayed()
        composeRule.onNodeWithTag("options-voice-value").assertIsDisplayed()
        composeRule.onNodeWithText("Aan · NL").assertIsDisplayed()
        composeRule.onNodeWithTag("options-gps-erase-info").performClick()
        composeRule.onNodeWithTag("options-gps-erase-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("options-gps-erase-info-sheet").assertIsDisplayed()
        composeRule.onAllNodesWithText("AES-256-GCM", substring = true)[0].assertIsDisplayed()
    }
}
