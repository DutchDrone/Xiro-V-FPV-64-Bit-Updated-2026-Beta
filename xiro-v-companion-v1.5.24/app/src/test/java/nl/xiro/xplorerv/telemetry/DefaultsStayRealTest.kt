package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DefaultsStayRealTest {
    @Test
    fun productionDefaultsRemainRealXplorerVAddresses() {
        val defaults = AppSettings.defaults()
        assertEquals("192.168.1.254", defaults.cameraIp)
        assertEquals("192.168.2.254", defaults.flightControllerIp)
        assertEquals("192.168.1.3", defaults.repeaterIp)
        assertEquals("rtsp://192.168.1.254:554/xxx.mov", defaults.rtspUrl)
        assertFalse(defaults.cameraIp.contains("127.0.0.1"))
        assertFalse(defaults.rtspUrl.contains("10.0.2.2"))
        assertFalse(defaults.probeFourKRepeater)
        assertFalse(defaults.probeTcp7088)
    }
}
