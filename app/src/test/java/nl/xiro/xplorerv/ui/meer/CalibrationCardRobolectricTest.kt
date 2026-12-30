package nl.xiro.xplorerv.ui.meer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.ui.DutchUiTestRule
import nl.xiro.xplorerv.ui.scrollAdvancedTo
import nl.xiro.xplorerv.ui.scrollOptionsTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class CalibrationCardRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun calibrationStaysCollapsedUntilOpenedInsideAdvancedOnly() {
        composeRule.onNodeWithTag("advanced-calibration").assertDoesNotExist()
        composeRule.onNodeWithText("Camera").performClick()
        composeRule.onNodeWithTag("advanced-calibration").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("SD", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("advanced-calibration").assertDoesNotExist()
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.onNodeWithTag("advanced-calibration").assertDoesNotExist()
        composeRule.onNodeWithText("Kalibratie", substring = true).assertDoesNotExist()

        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").performClick()
        composeRule.scrollAdvancedTo("advanced-calibration-toggle")
        composeRule.onNodeWithTag("advanced-calibration-toggle").assertIsDisplayed()
        composeRule.onNodeWithText("Alleen via zender (geen app-commando)").assertDoesNotExist()
        composeRule.onNodeWithTag("advanced-calibration-toggle").performClick()
        composeRule.onNodeWithText("Alleen via zender (geen app-commando)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Officiële kompas-video").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Officiële gimbal-video").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Drone herstarten.", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-calibration-compass-video").performScrollTo().performClick()
        composeRule.onNodeWithTag("advanced-calibration-gimbal-video").performScrollTo().performClick()
        composeRule.onNodeWithTag("advanced-home").assertIsDisplayed()
    }

    @Test
    fun missingBrowserDoesNotCrashWhenOpeningCalibrationLinks() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        openExternal(app, COMPASS_VIDEO_URL)
        openExternal(app, GIMBAL_VIDEO_URL)
        openExternal(app, "not-a-valid-url")
    }
}
