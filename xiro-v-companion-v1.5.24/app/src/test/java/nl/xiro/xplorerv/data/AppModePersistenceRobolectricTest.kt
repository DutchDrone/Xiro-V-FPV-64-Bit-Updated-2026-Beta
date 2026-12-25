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
class AppModePersistenceRobolectricTest {
    @Test
    fun choosingAndSwitchingModeNeverWipesOtherSettings() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val repo = app.settingsRepository
        repo.update {
            it.copy(
                hasChosenAppMode = false,
                appMode = AppMode.SIMPLE,
                hitBoxColor = "cyan",
                detectionEnabled = true,
                voiceAlertsEnabled = false,
                voiceVolumePct = 42,
                gpsMasked = false,
                gpsRedacted = true,
                streamPreset = "sharp",
                sharpening = "low",
                autoSyncDateTime = false,
            )
        }
        val first = repo.settings.first()
        assertFalse(first.hasChosenAppMode)
        assertEquals(AppMode.SIMPLE, first.appMode)

        repo.update { it.copy(appMode = AppMode.ADVANCED, hasChosenAppMode = true) }
        repo.update { it.copy(appMode = AppMode.SIMPLE) }
        repo.update { it.copy(appMode = AppMode.ADVANCED) }
        val loaded = repo.settings.first()
        assertTrue(loaded.hasChosenAppMode)
        assertEquals(AppMode.ADVANCED, loaded.appMode)
        assertEquals("cyan", loaded.hitBoxColor)
        assertTrue(loaded.detectionEnabled)
        assertFalse(loaded.voiceAlertsEnabled)
        assertEquals(42, loaded.voiceVolumePct)
        assertFalse(loaded.gpsMasked)
        assertTrue(loaded.gpsRedacted)
        assertEquals("sharp", loaded.streamPreset)
        assertEquals("low", loaded.sharpening)
        assertFalse(loaded.autoSyncDateTime)
    }
}
