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
class SettingsFlightPersistenceRobolectricTest {
    @Test
    fun crosshairDetectionGpsAndStreamSurviveReload() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val repo = app.settingsRepository
        repo.update {
            it.copy(
                crosshairEnabled = true,
                detectionEnabled = true,
                gpsMasked = false,
                gpsRedacted = false,
                streamStatsVisible = false,
                liveRefreshEnabled = false,
                streamPreset = "auto",
                bufferPreset = "smooth",
                sharpening = "low",
            )
        }
        val loaded = repo.settings.first()
        assertTrue(loaded.crosshairEnabled)
        assertTrue(loaded.detectionEnabled)
        assertFalse(loaded.gpsMasked)
        assertFalse(loaded.gpsRedacted)
        assertFalse(loaded.streamStatsVisible)
        assertFalse(loaded.liveRefreshEnabled)
        assertEquals("auto", loaded.streamPreset)
        assertEquals("smooth", loaded.bufferPreset)
        assertEquals("low", loaded.sharpening)
        repo.update { it.copy(detectionEnabled = false, crosshairEnabled = false, gpsMasked = true, gpsRedacted = true) }
        val again = repo.settings.first()
        assertFalse(again.detectionEnabled)
        assertFalse(again.crosshairEnabled)
        assertTrue(again.gpsMasked)
        repo.save(again.copy(language = AppLanguage.DUTCH, detectionEnabled = false, crosshairEnabled = false))
        app.localeController.update(AppLanguage.DUTCH)
    }
}
