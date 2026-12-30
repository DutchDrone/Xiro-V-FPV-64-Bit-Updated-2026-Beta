package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class StreamAlertOptionsRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun optionsShowBeepAndVibrateDefaultsAndToggles() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        runBlocking { app.settingsRepository.restoreDefaults() }
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-stream-beep")
        composeRule.onNodeWithTag("options-stream-beep").assertIsDisplayed()
        composeRule.onNodeWithText("Waarschuwingstoon").assertIsDisplayed()
        composeRule.onNodeWithTag("options-stream-beep-value").assertTextEquals("Aan")
        composeRule.onNodeWithTag("options-stream-beep-info").performClick()
        composeRule.onNodeWithTag("options-stream-beep-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("2 s", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("options-stream-beep-info-close").performClick()
        composeRule.onNodeWithTag("options-stream-beep-off").performClick()
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.onNodeWithTag("options-stream-beep-value").assertTextEquals("Uit")
                true
            }.getOrDefault(false)
        }
        composeRule.scrollOptionsTo("options-stream-vibrate")
        composeRule.onNodeWithText("Trillen").assertIsDisplayed()
        composeRule.onNodeWithTag("options-stream-vibrate-value").assertTextEquals("Aan")
        composeRule.onNodeWithTag("options-stream-vibrate-off").performClick()
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.onNodeWithTag("options-stream-vibrate-value").assertTextEquals("Uit")
                true
            }.getOrDefault(false)
        }
        val stored = runBlocking { app.settingsRepository.settings.first() }
        assertFalse(stored.streamAlertBeepEnabled)
        assertFalse(stored.streamAlertVibrateEnabled)
        runBlocking { app.settingsRepository.restoreDefaults() }
        val restored = runBlocking { app.settingsRepository.settings.first() }
        assertTrue(restored.streamAlertBeepEnabled)
        assertTrue(restored.streamAlertVibrateEnabled)
    }
}
