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
class WifiTuningPersistenceRobolectricTest {
    @Test
    fun transportLockBadgeBitrateAndLiveEdgeSurviveReload() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val repo = app.settingsRepository
        repo.save(AppSettings.defaults())
        assertEquals(RtspTransport.AUTO, repo.settings.first().rtspTransportMode)
        repo.update {
            it.copy(
                rtspTransport = RtspTransport.UDP,
                wifiLowLatencyLock = false,
                showWifiHudBadge = false,
                customLiveBitrateMbps = 2.25,
                liveEdgeCatchUpMs = 400,
            )
        }
        val loaded = repo.settings.first()
        assertEquals(RtspTransport.UDP, loaded.rtspTransportMode)
        assertFalse(loaded.wifiLowLatencyLock)
        assertFalse(loaded.showWifiHudBadge)
        assertEquals(2.25, loaded.customLiveBitrateMbps, 0.001)
        assertEquals(400, loaded.liveEdgeCatchUpMs)
        repo.update {
            it.copy(
                rtspTransport = RtspTransport.TCP,
                wifiLowLatencyLock = true,
                showWifiHudBadge = true,
                customLiveBitrateMbps = 4.5,
                liveEdgeCatchUpMs = 800,
            )
        }
        val restored = repo.settings.first()
        assertEquals(RtspTransport.TCP, restored.rtspTransportMode)
        assertTrue(restored.wifiLowLatencyLock)
        assertEquals(800, restored.liveEdgeCatchUpMs)
    }
}
