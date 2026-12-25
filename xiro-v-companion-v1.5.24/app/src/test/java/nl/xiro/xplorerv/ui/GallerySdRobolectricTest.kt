package nl.xiro.xplorerv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.ui.camera.FormatSdDialog
import nl.xiro.xplorerv.ui.theme.XiroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class GallerySdRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun sdTabShowsFiltersAndDisablesFormatWhenDisconnected() {
        composeRule.onNodeWithContentDescription("SD", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("gallery-list").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-filter-all").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-filter-videos").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-filter-photos").assertIsDisplayed()
        composeRule.onNodeWithText("Alles (0)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Video's (0)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Foto's (0)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-format").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-format").assertIsNotEnabled()
        composeRule.onNodeWithTag("gallery-format-blocked").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-format-info").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-download-info").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-filter-videos").performClick()
        composeRule.onNodeWithTag("gallery-filter-photos").performClick()
        composeRule.onNodeWithTag("gallery-filter-all").performClick()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class FormatSdDialogRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun formatConfirmStaysDisabledUntilCheckboxTicked() {
        composeRule.setContent {
            XiroTheme {
                var ack by remember { mutableStateOf(false) }
                FormatSdDialog(
                    acknowledged = ack,
                    onAcknowledged = { ack = it },
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }
        composeRule.onNodeWithTag("gallery-format-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Alle foto’s en video’s op de microSD-kaart worden permanent gewist", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("gallery-format-confirm").assertIsNotEnabled()
        composeRule.onNodeWithTag("gallery-format-check").performClick()
        composeRule.onNodeWithTag("gallery-format-confirm").assertIsEnabled()
        composeRule.onNodeWithText("Ik weet zeker dat alles gewist mag worden").assertIsDisplayed()
    }
}
