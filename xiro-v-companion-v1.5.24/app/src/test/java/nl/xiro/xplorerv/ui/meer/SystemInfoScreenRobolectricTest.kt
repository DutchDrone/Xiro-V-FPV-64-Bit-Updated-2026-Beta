package nl.xiro.xplorerv.ui.meer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.firmware.FirmwareReferenceCatalog
import nl.xiro.xplorerv.ui.DutchUiTestRule
import nl.xiro.xplorerv.ui.scrollOptionsTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class SystemInfoScreenRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun systemInfoShowsCameraArchiveUrlAsReferenceLinkWithoutAutoDownload() {
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").performClick()
        composeRule.onNodeWithTag("system-info-row").assertIsDisplayed()
        composeRule.onNodeWithText("Firmwareversies").assertDoesNotExist()
        composeRule.onNodeWithTag("system-info-row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("system-info").assertIsDisplayed()
        composeRule.onNodeWithText("Systeeminfo").assertIsDisplayed()
        composeRule.onNodeWithTag("system-info-camera-url").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(FirmwareReferenceCatalog.CAMERA_URL).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Downloaden").assertDoesNotExist()
        composeRule.onNodeWithText("Firmware flashen").assertDoesNotExist()
        composeRule.onNodeWithText("Flash firmware").assertDoesNotExist()
        composeRule.onAllNodesWithText("Alleen ter referentie", substring = true)[0].performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Geen officiële FW uitgebracht").performScrollTo().assertIsDisplayed()
    }
}
