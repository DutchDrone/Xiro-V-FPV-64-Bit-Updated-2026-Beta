package nl.xiro.xplorerv.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class SettingsFirmwarePersistenceRobolectricTest {
    @Test
    fun languageAndManualFirmwareSurviveReload() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val repo = app.settingsRepository
        repo.save(
            AppSettings.defaults().copy(
                language = AppLanguage.ENGLISH,
                lastSeenCameraFirmware = "UG3300_C_FW_4.9.1_150827_H",
                manualFcFirmware = "UA3500_FCU_FW_1.0.0_20150710",
                manualGimbalFirmware = "UG3300_PTZ_FW_1.0.0_150519(V)",
                manualExtenderFirmware = "",
            ),
        )
        val loaded = repo.settings.first()
        assertEquals(AppLanguage.ENGLISH, loaded.language)
        assertEquals("UG3300_C_FW_4.9.1_150827_H", loaded.lastSeenCameraFirmware)
        assertEquals("UA3500_FCU_FW_1.0.0_20150710", loaded.manualFcFirmware)
        assertEquals("UG3300_PTZ_FW_1.0.0_150519(V)", loaded.manualGimbalFirmware)
        repo.restoreDefaults()
        val restored = repo.settings.first()
        assertEquals(AppLanguage.ENGLISH, restored.language)
        assertEquals("UG3300_C_FW_4.9.1_150827_H", restored.lastSeenCameraFirmware)
        assertEquals("UA3500_FCU_FW_1.0.0_20150710", restored.manualFcFirmware)
        repo.save(restored.copy(language = AppLanguage.SYSTEM))
        app.localeController.update(AppLanguage.SYSTEM)
    }
}
