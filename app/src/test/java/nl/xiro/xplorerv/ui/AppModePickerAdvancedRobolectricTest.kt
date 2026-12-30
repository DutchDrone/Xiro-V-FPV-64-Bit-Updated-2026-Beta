package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import nl.xiro.xplorerv.data.AppMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class AppModePickerAdvancedRobolectricTest {
    @get:Rule(order = 0)
    val firstLaunch = FirstLaunchDutchRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun pickingAdvancedPersistsChoiceAndShowsAdvancedOptions() {
        composeRule.onNodeWithTag("app-mode-picker").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-advanced").performScrollTo().performClick()
        composeRule.onNodeWithText("Start in Geavanceerd").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-start").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Opties").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").assertIsDisplayed()
        val loaded = runBlocking {
            ApplicationProvider.getApplicationContext<XiroApp>().settingsRepository.settings.first()
        }
        assertTrue(loaded.hasChosenAppMode)
        assertEquals(AppMode.ADVANCED, loaded.appMode)
    }
}
