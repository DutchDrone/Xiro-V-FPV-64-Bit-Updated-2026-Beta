package nl.xiro.xplorerv.ui

import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.ui.fpv.FpvViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class BackNavigationRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun advancedBackReturnsToOptionsWithoutFinishing() {
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-advanced")
        composeRule.onNodeWithTag("options-advanced").performClick()
        composeRule.onNodeWithTag("advanced-home").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("options-list").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-home").assertDoesNotExist()
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun cameraSdAndOptionsBackReturnToFlyWithoutFinishing() {
        composeRule.onNodeWithText("Camera").performClick()
        composeRule.onNodeWithTag("camera-flight-list").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithText("D").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)

        composeRule.onNodeWithContentDescription("SD", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("gallery-list").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithText("D").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)

        composeRule.onNodeWithText("Opties").performClick()
        composeRule.onNodeWithTag("options-list").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithText("D").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun flySingleBackHintsAndSecondBackWithinTwoSecondsFinishes() {
        composeRule.onNodeWithText("D").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("back-exit-hint").assertIsDisplayed()
        composeRule.onAllNodesWithText("Druk nogmaals op terug om te sluiten")[0].assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)

        pressBack()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun flySecondBackAfterWindowDoesNotFinishAndResetsHint() {
        composeRule.onNodeWithText("D").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("back-exit-hint").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)

        ShadowSystemClock.advanceBy(Duration.ofMillis(2_100))
        pressBack()
        composeRule.onNodeWithTag("back-exit-hint").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)
        assertTrue(SystemClock.elapsedRealtime() >= 2_100L)
    }

    @Test
    fun flyBackWhileRecordingOpensConfirmAndStayKeepsAppOpen() {
        val viewModel = ViewModelProvider(composeRule.activity)[FpvViewModel::class.java]
        composeRule.runOnIdle { viewModel.setRecordingGuessForTest(true) }
        composeRule.waitForIdle()

        pressBack()
        composeRule.onNodeWithTag("back-exit-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("back-exit-stay").assertIsDisplayed()
        composeRule.onNodeWithTag("back-exit-stop").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)

        composeRule.onNodeWithTag("back-exit-stay").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("back-exit-dialog").assertDoesNotExist()
        composeRule.onNodeWithText("D").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)
        assertTrue(viewModel.state.value.recordingGuess)
    }

    private fun pressBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }
}
