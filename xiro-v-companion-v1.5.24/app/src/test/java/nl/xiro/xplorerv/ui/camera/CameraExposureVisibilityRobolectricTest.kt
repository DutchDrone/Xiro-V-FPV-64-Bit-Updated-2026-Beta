package nl.xiro.xplorerv.ui.camera

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.MainActivity
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppLanguage
import nl.xiro.xplorerv.data.AppMode
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.ui.scrollCameraTo
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class CameraExposureSimpleRobolectricTest {
    @get:Rule(order = 0)
    val simpleUi = SimpleCameraDutchRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun simpleCameraShowsEvHdrStreamAndPhotoWithoutIso() {
        composeRule.onNodeWithText("Camera").performClick()
        composeRule.scrollCameraTo("camera-ev")
        composeRule.onNodeWithTag("camera-ev").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-hdr")
        composeRule.onNodeWithTag("camera-hdr").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-stream")
        composeRule.onNodeWithTag("camera-stream").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-photo-shutter")
        composeRule.onNodeWithTag("camera-photo-shutter").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-iso").assertDoesNotExist()
        composeRule.onNodeWithTag("camera-wb").assertDoesNotExist()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "nl-w411dp-h891dp-xxhdpi")
class CameraExposureAdvancedRobolectricTest {
    @get:Rule(order = 0)
    val dutchUi = nl.xiro.xplorerv.ui.DutchUiTestRule()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun advancedCameraShowsEvHdrIsoAndImageControls() {
        composeRule.onNodeWithText("Camera").performClick()
        composeRule.scrollCameraTo("camera-ev")
        composeRule.onNodeWithTag("camera-ev").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-hdr")
        composeRule.onNodeWithTag("camera-hdr").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-iso")
        composeRule.onNodeWithTag("camera-iso").assertIsDisplayed()
        composeRule.onNodeWithText("ISO (par onbevestigd op HW)").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-wb")
        composeRule.onNodeWithTag("camera-wb").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-hw-sharpness")
        composeRule.onNodeWithTag("camera-hw-sharpness").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-metering")
        composeRule.onNodeWithTag("camera-metering").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-flicker")
        composeRule.onNodeWithTag("camera-flicker").assertIsDisplayed()
        composeRule.scrollCameraTo("camera-photo-shutter")
        composeRule.onNodeWithTag("camera-photo-shutter").assertIsDisplayed()
    }
}

class SimpleCameraDutchRule : ExternalResource() {
    override fun before() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<XiroApp>()
            app.settingsRepository.save(
                AppSettings.defaults().copy(
                    language = AppLanguage.DUTCH,
                    appMode = AppMode.SIMPLE,
                    hasChosenAppMode = true,
                ),
            )
            app.localeController.update(AppLanguage.DUTCH)
        }
    }
}
