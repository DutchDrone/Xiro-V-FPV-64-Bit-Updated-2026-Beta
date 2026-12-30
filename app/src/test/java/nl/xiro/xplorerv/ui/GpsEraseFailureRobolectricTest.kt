package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.gps.EncryptedGpsStore
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class GpsEraseFailureRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun failedEraseDoesNotShowSuccessToast() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val file = File(app.filesDir, EncryptedGpsStore.FILE_NAME)
        file.delete()
        check(file.mkdirs())
        File(file, "held").writeText("x")

        composeRule.onNodeWithText("Opties").performClick()
        composeRule.scrollOptionsTo("options-gps-erase")
        composeRule.onNodeWithTag("options-gps-erase-button").performClick()
        composeRule.onNodeWithTag("options-gps-erase-confirm").performClick()
        composeRule.waitUntil(5_000) {
            app.gpsStore.lastError != null || ShadowToast.getLatestToast() != null
        }

        val toast = ShadowToast.getTextOfLatestToast().orEmpty()
        assertFalse(toast.contains("GPS-data gewist"))
    }
}
