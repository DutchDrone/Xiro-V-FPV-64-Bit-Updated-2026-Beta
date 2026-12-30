package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
class MainActivityTabsRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun startsOnFlyWithFourTabsAndOptionsStayCompact() {
        composeRule.onNodeWithText("Vliegen").assertIsDisplayed()
        composeRule.onNodeWithText("Camera").assertIsDisplayed()
        composeRule.onAllNodesWithText("SD")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Opties").assertIsDisplayed()
        composeRule.onNodeWithText("Telemetrie").assertDoesNotExist()
        composeRule.onNodeWithText("Meer").assertDoesNotExist()

        composeRule.onNodeWithText("D").assertIsDisplayed()
        composeRule.onNodeWithText("GPS").assertIsDisplayed()
        composeRule.onNodeWithText("SPD").assertIsDisplayed()
        composeRule.onNodeWithText("RES").assertIsDisplayed()
        composeRule.onNodeWithText("SAT —").assertDoesNotExist()
        composeRule.onNodeWithText("Capture").assertDoesNotExist()

        composeRule.onNodeWithText("Camera").performClick()
        composeRule.onNodeWithTag("camera-flight-list").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-ev")
        composeRule.onNodeWithTag("camera-ev").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-hdr")
        composeRule.onNodeWithTag("camera-hdr").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-video")
        composeRule.onNodeWithTag("camera-video").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-stream")
        composeRule.onNodeWithTag("camera-stream").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-stream-auto").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("SD", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("gallery-list").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-free-sd").assertIsDisplayed()

        composeRule.onNodeWithText("Opties").performClick()
        composeRule.onNodeWithTag("options-list").assertIsDisplayed()
        composeRule.onNodeWithTag("options-crosshair").assertIsDisplayed()
        composeRule.onNodeWithTag("options-detection").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").assertIsDisplayed()
        composeRule.onNodeWithText("Opname-bitrate (2013, str KB/s)").assertDoesNotExist()
    }
}
