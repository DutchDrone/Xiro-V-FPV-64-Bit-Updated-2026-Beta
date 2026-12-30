package nl.xiro.xplorerv.ui.fpv

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.ui.DutchUiTestRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class StreamResolutionPickerRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun chipOpensSheetAndSelectsPreset() {
        val app = composeRule.activity.application as XiroApp
        runBlocking { app.settingsRepository.update { it.copy(streamPreset = "balanced") } }
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("fpv-stream-chip", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithTag("fpv-stream-chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fpv-stream-hint", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-stream-option-auto", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithTag("fpv-stream-sheet").fetchSemanticsNodes().isEmpty() &&
                runCatching {
                    composeRule.onNodeWithText("Stream · Auto", substring = true).assertIsDisplayed()
                    true
                }.getOrDefault(false)
        }
        composeRule.waitForIdle()
        assertEquals("auto", runBlocking { app.settingsRepository.settings.first().streamPreset })
    }
}
