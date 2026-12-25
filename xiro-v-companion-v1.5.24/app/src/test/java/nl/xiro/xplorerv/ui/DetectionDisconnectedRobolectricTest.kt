package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.vision.ObjectDetectorEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class DetectionDisconnectedRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun togglingDetectionWhileDisconnectedDoesNotCrashAndPersists() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-detection")
        composeRule.onNodeWithTag("options-detection-on").performClick()
        waitForDetectionValue("Aan · Groen · 50% · Alles")

        composeRule.onNodeWithText("Vliegen").performClick()
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithText("HitBox · Wacht").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("fpv-texture").assertIsDisplayed()
        composeRule.onNodeWithText("HitBox · Wacht").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-detection-note", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed()

        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-detection")
        composeRule.onNodeWithTag("options-detection-off").performClick()
        waitForDetectionValue("Uit")
        composeRule.onNodeWithText("Vliegen").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("HitBox · Wacht").assertDoesNotExist()
        composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        val storedOff = runBlocking { app.settingsRepository.settings.first() }
        assertFalse(storedOff.detectionEnabled)

        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-detection")
        composeRule.onNodeWithTag("options-detection-on").performClick()
        waitForDetectionValue("Aan · Groen · 50% · Alles")
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithText("HitBox · Wacht").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("HitBox · Wacht").assertIsDisplayed()
        val storedOn = runBlocking { app.settingsRepository.settings.first() }
        assertTrue(storedOn.detectionEnabled)

        ObjectDetectorEngine.tryCreate(app)

        runBlocking {
            app.settingsRepository.update { it.copy(detectionEnabled = false) }
        }
    }

    private fun waitForDetectionValue(expected: String) {
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.scrollOptionsTo("options-detection")
                composeRule.onNodeWithTag("options-detection-value").assertTextEquals(expected)
                true
            }.getOrDefault(false)
        }
    }
}
