package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class AdvancedExportPortraitRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun portraitAdvancedKeepsCaptureDirectlyUnderCopyAndShare() {
        openAdvanced()
        assertExportCard()
        composeRule.scrollAdvancedTo("wifi-tuning-transport")
        composeRule.onNodeWithTag("wifi-tuning-transport-auto").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-udp").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-tcp").assertIsDisplayed()
        composeRule.onNodeWithText("✓ Auto").assertIsDisplayed()
    }

    private fun openAdvanced() {
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").performClick()
        composeRule.onNodeWithTag("advanced-home").assertIsDisplayed()
    }

    private fun assertExportCard() {
        composeRule.onNodeWithTag("advanced-unified-export").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-copy-all").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-share-all").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-passive-capture").assertIsDisplayed()
        val copy = composeRule.onNodeWithTag("advanced-copy-all").getUnclippedBoundsInRoot()
        val share = composeRule.onNodeWithTag("advanced-share-all").getUnclippedBoundsInRoot()
        val capture = composeRule.onNodeWithTag("advanced-passive-capture").getUnclippedBoundsInRoot()
        assertTrue(capture.top >= copy.bottom)
        assertTrue(capture.top >= share.bottom)
        composeRule.onNodeWithText("Kopieer alles").assertIsDisplayed()
        composeRule.onNodeWithText("Deel alles").assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class AdvancedExportLandscapeRobolectricTest {
    @get:Rule(order = 0)
    val english = LandscapeEnglishAdvancedRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun landscapeAdvancedKeepsCaptureUnderExportButtonsAndAutoTransport() {
        composeRule.onNodeWithText("Options").performClick()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").performClick()
        composeRule.onNodeWithTag("advanced-copy-all").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-share-all").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-passive-capture").assertIsDisplayed()
        val copy = composeRule.onNodeWithTag("advanced-copy-all").getUnclippedBoundsInRoot()
        val capture = composeRule.onNodeWithTag("advanced-passive-capture").getUnclippedBoundsInRoot()
        assertTrue(capture.top >= copy.bottom)
        composeRule.onNodeWithText("Copy all").assertIsDisplayed()
        composeRule.onNodeWithText("Share all").assertIsDisplayed()
        composeRule.scrollAdvancedTo("wifi-tuning-transport")
        composeRule.onNodeWithTag("wifi-tuning-transport-auto").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-udp").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi-tuning-transport-tcp").assertIsDisplayed()
    }
}

class LandscapeEnglishAdvancedRule : org.junit.rules.ExternalResource() {
    override fun before() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<nl.xiro.xplorerv.XiroApp>()
            app.settingsRepository.save(
                nl.xiro.xplorerv.data.AppSettings.defaults().copy(
                    language = nl.xiro.xplorerv.data.AppLanguage.ENGLISH,
                    hasChosenAppMode = true,
                    appMode = nl.xiro.xplorerv.data.AppMode.ADVANCED,
                ),
            )
            app.localeController.update(nl.xiro.xplorerv.data.AppLanguage.ENGLISH)
        }
    }
}
