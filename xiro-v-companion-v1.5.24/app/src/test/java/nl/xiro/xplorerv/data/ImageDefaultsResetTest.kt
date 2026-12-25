package nl.xiro.xplorerv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageDefaultsResetTest {
    @Test
    fun resetKeepsLanguageGpsAndBatteryAlerts() {
        val current = AppSettings(
            language = AppLanguage.ENGLISH,
            gpsMasked = false,
            gpsRedacted = false,
            batteryVibrateEnabled = false,
            batterySoundEnabled = true,
            sharpening = "medium",
            streamPreset = "sharp",
            bufferPreset = "ultra",
            rtspTransport = RtspTransport.UDP,
            crosshairEnabled = true,
        )
        val reset = ImageDefaultsReset.apply(current)
        assertEquals(AppLanguage.ENGLISH, reset.language)
        assertTrue(reset.gpsMasked)
        assertTrue(reset.gpsRedacted)
        assertFalse(reset.batteryVibrateEnabled)
        assertTrue(reset.batterySoundEnabled)
        assertEquals("off", reset.sharpening)
        assertEquals("sharp", reset.streamPreset)
        assertEquals("balanced", reset.bufferPreset)
        assertEquals(RtspTransport.AUTO, reset.rtspTransport)
        assertTrue(reset.wifiLowLatencyLock)
        assertEquals(800, reset.liveEdgeCatchUpMs)
        assertTrue(reset.crosshairEnabled)
        assertFalse(reset.photoAutoModeSwitch)
        assertEquals("0", reset.photoModePar)
        assertFalse(reset.decoderLowLatency)
    }
}
