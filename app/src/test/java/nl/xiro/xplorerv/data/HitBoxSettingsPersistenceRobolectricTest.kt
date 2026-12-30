package nl.xiro.xplorerv.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class HitBoxSettingsPersistenceRobolectricTest {
    @Test
    fun hitBoxCustomizationSurvivesReloadAndRestoreDefaults() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val repo = app.settingsRepository
        repo.update {
            it.copy(
                detectionEnabled = true,
                hitBoxColor = "cyan",
                hitBoxBoxStyle = "corners",
                hitBoxStroke = "thick",
                hitBoxLabelMode = "name",
                hitBoxCenterDot = true,
                hitBoxConfidencePct = 65,
                hitBoxCategory = "vehicles",
                hitBoxMaxBoxes = 3,
                hitBoxFps = "smooth",
                hitBoxPersonAlert = true,
                hitBoxTapHighlight = false,
                hitBoxModel = "lite2",
            )
        }
        val loaded = repo.settings.first()
        assertTrue(loaded.detectionEnabled)
        assertEquals("cyan", loaded.hitBoxColor)
        assertEquals("corners", loaded.hitBoxBoxStyle)
        assertEquals("thick", loaded.hitBoxStroke)
        assertEquals("name", loaded.hitBoxLabelMode)
        assertTrue(loaded.hitBoxCenterDot)
        assertEquals(65, loaded.hitBoxConfidencePct)
        assertEquals("vehicles,air", loaded.hitBoxCategory)
        assertTrue(loaded.hitBoxSteerArrow)
        assertTrue(loaded.streamAlertBeepEnabled)
        assertTrue(loaded.streamAlertVibrateEnabled)
        assertEquals(3, loaded.hitBoxMaxBoxes)
        assertEquals("smooth", loaded.hitBoxFps)
        assertTrue(loaded.hitBoxPersonAlert)
        assertFalse(loaded.hitBoxTapHighlight)
        assertEquals("lite2", loaded.hitBoxModel)

        repo.restoreDefaults()
        val restored = repo.settings.first()
        assertFalse(restored.detectionEnabled)
        assertEquals("green", restored.hitBoxColor)
        assertEquals("full", restored.hitBoxBoxStyle)
        assertEquals("normal", restored.hitBoxStroke)
        assertEquals("name_pct", restored.hitBoxLabelMode)
        assertFalse(restored.hitBoxCenterDot)
        assertEquals(50, restored.hitBoxConfidencePct)
        assertEquals("all", restored.hitBoxCategory)
        assertEquals(5, restored.hitBoxMaxBoxes)
        assertEquals("normal", restored.hitBoxFps)
        assertFalse(restored.hitBoxPersonAlert)
        assertTrue(restored.hitBoxTapHighlight)
        assertTrue(restored.hitBoxSteerArrow)
        assertEquals("lite0", restored.hitBoxModel)
        assertTrue(restored.streamAlertBeepEnabled)
        assertTrue(restored.streamAlertVibrateEnabled)
    }
}
