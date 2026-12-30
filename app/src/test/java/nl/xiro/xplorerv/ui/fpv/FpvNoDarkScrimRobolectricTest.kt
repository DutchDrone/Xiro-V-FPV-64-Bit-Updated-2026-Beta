package nl.xiro.xplorerv.ui.fpv

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertTrue
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.ui.DutchUiTestRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class FpvNoDarkScrimRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun liveTextureHasNoFullScreenDarkScrim() {
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("fpv-texture").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("fpv-texture").assertIsDisplayed()
        composeRule.onNodeWithTag("fpv-video-fit", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("fpv-dark-scrim").assertDoesNotExist()
        val texture = composeRule.onNodeWithTag("fpv-texture").getUnclippedBoundsInRoot()
        val top = composeRule.onNodeWithTag("fpv-hud-top", useUnmergedTree = true).assertExists().getUnclippedBoundsInRoot()
        val bottom = composeRule.onNodeWithTag("fpv-hud-bottom", useUnmergedTree = true).assertExists().getUnclippedBoundsInRoot()
        assertTrue("HUD top must stay a band, not a full-screen scrim", top.height < texture.height / 2)
        assertTrue("HUD bottom must stay a band, not a full-screen scrim", bottom.height < texture.height / 2)
        assertTrue(top.height > 0.dp)
        assertTrue(bottom.height > 0.dp)
    }
}
