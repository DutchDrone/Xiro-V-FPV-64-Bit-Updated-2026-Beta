package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.ui.fpv.FpvViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class RtspTabRetainRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun tabSwitchKeepsRtspThenActivityStopReleasesPlayerAndWifiLock() {
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        composeRule.onNodeWithText("Vliegen").assertIsDisplayed()
        val vm = ViewModelProvider(composeRule.activity)[FpvViewModel::class.java]
        composeRule.waitUntil(15_000) {
            vm.rtspUi.value.createCount >= 1 && vm.rtspUi.value.running
        }
        val created = vm.rtspUi.value.createCount
        val released = vm.rtspUi.value.releaseCount
        assertTrue(created >= 1)
        composeRule.onNodeWithText("Opties").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Vliegen").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Camera").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Vliegen").performClick()
        composeRule.waitForIdle()
        assertEquals(created, vm.rtspUi.value.createCount)
        assertEquals(released, vm.rtspUi.value.releaseCount)
        assertTrue(vm.rtspUi.value.running)

        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        composeRule.waitForIdle()
        assertTrue(vm.rtspUi.value.releaseCount >= released + 1)
        assertFalse(vm.rtspUi.value.running)
    }
}
