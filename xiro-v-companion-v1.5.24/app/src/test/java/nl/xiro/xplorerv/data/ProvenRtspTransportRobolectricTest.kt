package nl.xiro.xplorerv.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.net.DroneNetworkPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProvenRtspTransportRobolectricTest {
    @Test
    fun provenTcpSurvivesSimulatedAppRestart() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val fingerprint = DroneNetworkPolicy.fingerprint("192.168.1.254", "192.168.1.254")
        val first = SettingsRepository(context)
        assertNull(first.provenTransport(fingerprint))
        first.rememberProvenTransport(fingerprint, "TCP")
        val restarted = SettingsRepository(context)
        assertEquals("TCP", restarted.provenTransport(fingerprint))
        restarted.rememberProvenTransport(fingerprint, "UDP")
        assertEquals("UDP", SettingsRepository(context).provenTransport(fingerprint))
    }
}
