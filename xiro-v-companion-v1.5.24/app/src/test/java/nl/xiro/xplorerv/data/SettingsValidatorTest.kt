package nl.xiro.xplorerv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsValidatorTest {
    @Test
    fun defaultsMatchXplorerVConstants() {
        val defaults = AppSettings.defaults()
        assertEquals("192.168.1.254", defaults.cameraIp)
        assertEquals("192.168.2.254", defaults.flightControllerIp)
        assertEquals("192.168.1.3", defaults.repeaterIp)
        assertEquals("rtsp://192.168.1.254:554/xxx.mov", defaults.rtspUrl)
        assertEquals(2000, defaults.requestTimeoutMs)
        assertTrue(defaults.autoBindDroneWifi)
        assertEquals(RtspTransport.AUTO, defaults.rtspTransport)
        assertEquals(RtspTransport.AUTO, defaults.rtspTransportMode)
        assertTrue(defaults.wifiLowLatencyLock)
        assertTrue(defaults.showWifiHudBadge)
        assertEquals(800, defaults.liveEdgeCatchUpMs)
        assertTrue(defaults.autoSyncDateTime)
        assertTrue(defaults.batteryVibrateEnabled)
        assertTrue(defaults.batterySoundEnabled)
        assertFalse(defaults.heartbeatEnabled)
        assertEquals(5000, defaults.heartbeatIntervalMs)
    }

    @Test
    fun acceptsValidSettings() {
        val validation = SettingsValidator.validate(
            cameraIp = "192.168.1.254",
            flightControllerIp = "192.168.2.254",
            repeaterIp = "192.168.1.3",
            rtspUrl = "rtsp://192.168.1.254:554/xxx.mov",
            timeoutRaw = "2000",
        )
        assertTrue(validation.isValid)
    }

    @Test
    fun rejectsInvalidIpRtspAndTimeout() {
        val validation = SettingsValidator.validate(
            cameraIp = "999.1.1.1",
            flightControllerIp = "abc",
            repeaterIp = "192.168.1",
            rtspUrl = "http://192.168.1.254/xxx.mov",
            timeoutRaw = "50",
        )
        assertFalse(validation.isValid)
        assertNotNull(validation.cameraIpError)
        assertNotNull(validation.flightControllerIpError)
        assertNotNull(validation.repeaterIpError)
        assertNotNull(validation.rtspUrlError)
        assertNotNull(validation.timeoutError)
    }

    @Test
    fun timeoutBoundsAndSanitize() {
        assertEquals(500, SettingsValidator.parseTimeoutMs("500"))
        assertEquals(15000, SettingsValidator.parseTimeoutMs("15000"))
        assertNull(SettingsValidator.parseTimeoutMs("499"))
        assertNull(SettingsValidator.parseTimeoutMs("15001"))
        assertNull(SettingsValidator.parseTimeoutMs("abc"))

        val sanitized = SettingsValidator.sanitize(
            AppSettings(
                cameraIp = "  ",
                flightControllerIp = "999.1.1.1",
                repeaterIp = "not-an-ip",
                requestTimeoutMs = 10,
            ),
        )
        assertEquals(AppSettings.Defaults.CAMERA_IP, sanitized.cameraIp)
        assertEquals(AppSettings.Defaults.FLIGHT_CONTROLLER_IP, sanitized.flightControllerIp)
        assertEquals(AppSettings.Defaults.REPEATER_IP, sanitized.repeaterIp)
        assertEquals(AppSettings.Defaults.MIN_TIMEOUT_MS, sanitized.requestTimeoutMs)
    }

    @Test
    fun transportStorageRoundTrip() {
        assertEquals(RtspTransport.TCP, RtspTransport.fromStorage("tcp"))
        assertEquals(RtspTransport.UDP, RtspTransport.fromStorage("UDP"))
        assertEquals(RtspTransport.AUTO, RtspTransport.fromStorage("nope"))
        assertEquals(RtspTransport.AUTO, RtspTransport.fromStorage(null))
        assertEquals(RtspTransport.AUTO, RtspTransport.fromStorage("auto"))
    }
}
