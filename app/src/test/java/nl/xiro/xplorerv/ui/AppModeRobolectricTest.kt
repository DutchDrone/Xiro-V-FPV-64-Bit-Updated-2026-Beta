package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
import nl.xiro.xplorerv.data.AppLanguage
import nl.xiro.xplorerv.data.AppMode
import nl.xiro.xplorerv.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class AppModeFirstLaunchRobolectricTest {
    @get:Rule(order = 0)
    val firstLaunch = FirstLaunchDutchRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun firstLaunchShowsPickerAndPersistsSimpleChoice() {
        composeRule.onNodeWithTag("app-mode-picker").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-lang").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-lang-nl").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-lang-en").assertIsDisplayed()
        composeRule.onNodeWithText("Gewoon vliegen, nul drama.").assertIsDisplayed()
        composeRule.onNodeWithText("Aanbevolen").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-simple").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-advanced").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Alle toeters en bellen.").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-compare").performScrollTo().performClick()
        composeRule.onNodeWithTag("app-mode-compare-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-compare-safety").assertIsDisplayed()
        composeRule.onNodeWithText("zelfs op eigenwijs", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("app-mode-compare-close").performClick()
        composeRule.onNodeWithTag("app-mode-simple").performScrollTo().performClick()
        composeRule.onNodeWithTag("app-mode-start").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Vliegen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Vliegen").assertIsDisplayed()
        val loaded = runBlocking {
            ApplicationProvider.getApplicationContext<XiroApp>().settingsRepository.settings.first()
        }
        assertTrue(loaded.hasChosenAppMode)
        assertEquals(AppMode.SIMPLE, loaded.appMode)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class AppModeSimpleGateRobolectricTest {
    @get:Rule(order = 0)
    val simpleUi = SimpleDutchRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun simpleModeHidesFormatAndAdvancedButKeepsSafetyAndSwitcher() {
        composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-tune").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("SD", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("gallery-list").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-format").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery-filter-all").assertIsDisplayed()
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.onNodeWithTag("options-app-mode").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-gps-erase")
        composeRule.onNodeWithTag("options-gps-erase").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-gps-mask")
        composeRule.onNodeWithTag("options-gps-mask").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-voice")
        composeRule.onNodeWithTag("options-voice").assertIsDisplayed()
        composeRule.onNodeWithTag("options-advanced").assertDoesNotExist()
        composeRule.onNodeWithTag("options-hitbox-settings").assertDoesNotExist()
        composeRule.scrollOptionsTo("options-switch-advanced")
        composeRule.onNodeWithTag("options-switch-advanced").assertIsDisplayed()
        composeRule.scrollOptionsTo("options-app-mode")
        composeRule.onNodeWithTag("options-app-mode-info").performClick()
        composeRule.onNodeWithTag("options-app-mode-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("zelfs op eigenwijs", substring = true).assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
class AppModeEnglishCompareRobolectricTest {
    @get:Rule(order = 0)
    val englishUi = EnglishAdvancedRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun compareInfoSheetRendersInEnglish() {
        composeRule.onNodeWithText("Options").performClick()
        composeRule.onNodeWithTag("options-app-mode").assertIsDisplayed()
        composeRule.onNodeWithTag("options-app-mode-info").performClick()
        composeRule.onNodeWithTag("options-app-mode-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Just fly, zero drama.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("All safety features", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("stay ON in both modes", substring = true).assertIsDisplayed()
    }
}

class FirstLaunchDutchRule : ExternalResource() {
    override fun before() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<XiroApp>()
            app.settingsRepository.save(
                AppSettings.defaults().copy(
                    language = AppLanguage.DUTCH,
                    hasChosenAppMode = false,
                    appMode = AppMode.SIMPLE,
                ),
            )
            app.localeController.update(AppLanguage.DUTCH)
        }
    }
}

class SimpleDutchRule : ExternalResource() {
    override fun before() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<XiroApp>()
            app.settingsRepository.save(
                AppSettings.defaults().copy(
                    language = AppLanguage.DUTCH,
                    hasChosenAppMode = true,
                    appMode = AppMode.SIMPLE,
                ),
            )
            app.localeController.update(AppLanguage.DUTCH)
        }
    }
}

class EnglishAdvancedRule : ExternalResource() {
    override fun before() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<XiroApp>()
            app.settingsRepository.save(
                AppSettings.defaults().copy(
                    language = AppLanguage.ENGLISH,
                    hasChosenAppMode = true,
                    appMode = AppMode.ADVANCED,
                ),
            )
            app.localeController.update(AppLanguage.ENGLISH)
        }
    }
}
