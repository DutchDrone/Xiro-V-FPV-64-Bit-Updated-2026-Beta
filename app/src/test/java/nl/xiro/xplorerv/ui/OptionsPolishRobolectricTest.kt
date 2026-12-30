package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class OptionsPolishDutchRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun advancedOptionsShowSubtitlesPillsAndNewSettings() {
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.onNodeWithTag("options-list").assertIsDisplayed()
        composeRule.onNodeWithTag("options-section-mode").assertIsDisplayed()
        composeRule.onNodeWithTag("options-app-mode-subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("options-app-mode-value").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-gps-mask")
        composeRule.onNodeWithTag("options-gps-mask-subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("options-gps-mask-value").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-voice")
        composeRule.onNodeWithTag("options-voice-subtitle").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").assertIsDisplayed()
        composeRule.onNodeWithTag("options-advanced").performClick()
        composeRule.onNodeWithTag("advanced-home").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-unified-export").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-copy-all").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-share-all").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-passive-capture").assertIsDisplayed()
        composeRule.scrollAdvancedTo("wifi-tuning-transport")
        composeRule.onNodeWithTag("wifi-tuning-transport").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-auto").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-udp").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-tcp").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-value").assertIsDisplayed()
        composeRule.onNodeWithText("✓ Auto").assertIsDisplayed()
        composeRule.scrollAdvancedTo("advanced-low-latency")
        composeRule.onNodeWithTag("advanced-low-latency").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-low-latency-subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-low-latency-value").assertIsDisplayed()
        composeRule.scrollAdvancedTo("advanced-photo-auto")
        composeRule.onNodeWithTag("advanced-photo-auto").assertIsDisplayed()
        composeRule.scrollAdvancedTo("advanced-photo-polarity")
        composeRule.onNodeWithTag("advanced-photo-polarity").assertIsDisplayed()
        composeRule.scrollAdvancedTo("advanced-adaptive-stream")
        composeRule.onNodeWithTag("advanced-adaptive-stream-subtitle").assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OptionsPolishEnglishSimpleRobolectricTest {
    @get:Rule(order = 0)
    val englishUi = EnglishSimpleRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun simpleOptionsStayShortAndExplainedInEnglish() {
        composeRule.onNodeWithText("Options").performClick()
        composeRule.scrollOptionsTo("options-detection")
        composeRule.onNodeWithTag("options-detection-subtitle").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-gps-mask")
        composeRule.onNodeWithTag("options-gps-mask-subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("options-advanced").assertDoesNotExist()
        composeRule.scrollOptionsTo("options-switch-advanced")
        composeRule.onNodeWithTag("options-switch-advanced").assertIsDisplayed()
        composeRule.onNodeWithTag("options-switch-advanced-subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("options-hitbox-settings").assertDoesNotExist()
    }
}

class EnglishSimpleRule : org.junit.rules.ExternalResource() {
    override fun before() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<nl.xiro.xplorerv.XiroApp>()
            app.settingsRepository.save(
                nl.xiro.xplorerv.data.AppSettings.defaults().copy(
                    language = nl.xiro.xplorerv.data.AppLanguage.ENGLISH,
                    hasChosenAppMode = true,
                    appMode = nl.xiro.xplorerv.data.AppMode.SIMPLE,
                ),
            )
            app.localeController.update(nl.xiro.xplorerv.data.AppLanguage.ENGLISH)
        }
    }
}
