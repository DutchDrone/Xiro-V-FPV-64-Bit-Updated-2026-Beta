package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class HitBoxSettingsRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun hitBoxSettingsShowPreviewPersistAndBackToOptions() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        runBlocking {
            app.settingsRepository.update {
                it.copy(
                    detectionEnabled = false,
                    hitBoxColor = "green",
                    hitBoxBoxStyle = "full",
                    hitBoxConfidencePct = 50,
                    hitBoxCategory = "all",
                )
            }
        }
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-detection")
        composeRule.onNodeWithTag("options-detection-value").assertTextEquals("Uit")
        composeRule.scrollOptionsTo("options-hitbox-settings")
        composeRule.onNodeWithTag("options-hitbox-settings").performClick()
        composeRule.onNodeWithTag("hitbox-settings").assertIsDisplayed()
        composeRule.onNodeWithTag("hitbox-preview").assertIsDisplayed()
        composeRule.onNodeWithTag("hitbox-preview-label").assertIsDisplayed()
        composeRule.onNodeWithText("Live voorbeeld").assertIsDisplayed()

        composeRule.scrollHitBoxSettingsTo("hitbox-color-yellow")
        composeRule.onNodeWithTag("hitbox-color-yellow").performClick()
        waitForTagText("hitbox-color-value", "Geel")
        composeRule.scrollHitBoxSettingsTo("hitbox-style-corners")
        composeRule.onNodeWithTag("hitbox-style-corners").performClick()
        waitForTagText("hitbox-style-value", "Hoekjes")
        composeRule.scrollHitBoxSettingsTo("hitbox-confidence-65")
        composeRule.onNodeWithTag("hitbox-confidence-65").performClick()
        waitForTagText("hitbox-confidence-value", "65%")
        waitForTagText("hitbox-category-value", "Alles")
        listOf("vehicles", "air", "animals", "street", "sport", "belongings", "other").forEachIndexed { index, group ->
            composeRule.scrollHitBoxSettingsTo("hitbox-category-$group")
            composeRule.onNodeWithTag("hitbox-category-$group").performClick()
            val expected = if (index == 6) "Personen" else "${7 - index} categorieën"
            waitForTagText("hitbox-category-value", expected)
        }
        composeRule.scrollHitBoxSettingsTo("hitbox-model")
        composeRule.onNodeWithTag("hitbox-model-lite2").performClick()
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.onNodeWithTag("hitbox-model-value").assertTextEquals(
                    nl.xiro.xplorerv.vision.HitBoxModel.LITE2.chipName(dutch = true) +
                        " · " + nl.xiro.xplorerv.vision.HitBoxModel.LITE2.detail(dutch = true),
                )
                true
            }.getOrDefault(false)
        }
        composeRule.scrollHitBoxSettingsTo("hitbox-tap-highlight")
        composeRule.onNodeWithTag("hitbox-tap-highlight-info").performClick()
        composeRule.onNodeWithTag("hitbox-tap-highlight-info-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Puur visueel op de telefoon", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("hitbox-tap-highlight-info-close").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("hitbox-tap-highlight-info-sheet").fetchSemanticsNodes().isEmpty()
        }

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("options-list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("options-list").assertIsDisplayed()
        composeRule.onNodeWithTag("hitbox-settings").assertDoesNotExist()
        assertFalse(composeRule.activity.isFinishing)

        composeRule.scrollOptionsTo("options-detection")
        composeRule.onNodeWithTag("options-detection-on").performClick()
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.onNodeWithTag("options-detection-value")
                    .assertTextEquals("Aan · Geel · 65% · Personen")
                true
            }.getOrDefault(false)
        }

        val stored = runBlocking { app.settingsRepository.settings.first() }
        assertEquals("yellow", stored.hitBoxColor)
        assertEquals("corners", stored.hitBoxBoxStyle)
        assertEquals(65, stored.hitBoxConfidencePct)
        assertEquals("people", stored.hitBoxCategory)
        assertEquals("lite2", stored.hitBoxModel)

        runBlocking { app.settingsRepository.restoreDefaults() }
        app.localeController.update(nl.xiro.xplorerv.data.AppLanguage.DUTCH)
    }

    @Test
    fun flyAiToggleTurnsHitBoxOnAndShowsSingleTopChip() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        runBlocking { app.settingsRepository.update { it.copy(detectionEnabled = false) } }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("fpv-ai-toggle").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-detection-note", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("fpv-ai-toggle").performClick()
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("fpv-detection-note", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithTag("fpv-detection-note", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-detect-chip", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("HitBox · Wacht").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-ai-toggle").performClick()
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("fpv-detection-note", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        }
        composeRule.onNodeWithTag("fpv-ai-toggle").assertIsDisplayed()
        runBlocking { app.settingsRepository.update { it.copy(detectionEnabled = false) } }
    }

    private fun waitForTagText(tag: String, expected: String) {
        composeRule.waitUntil(8_000) {
            runCatching {
                composeRule.onNodeWithTag(tag).assertTextEquals(expected)
                true
            }.getOrDefault(false)
        }
    }
}
