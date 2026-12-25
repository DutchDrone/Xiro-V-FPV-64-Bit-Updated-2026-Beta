package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.ui.fpv.SharpeningLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingValueFormatTest {
    @Test
    fun photoSizeStaysParUntilUg3300MappingIsConfirmed() {
        assertEquals("par=1", SettingValueFormat.photoSize("1"))
        assertEquals("—", SettingValueFormat.photoSize(null))
        assertTrue(SettingValueFormat.UNCONFIRMED_UG3300_EN.contains("unconfirmed"))
        assertTrue(SettingValueFormat.UNCONFIRMED_UG3300_NL.contains("niet bevestigd"))
    }

    @Test
    fun videoBitrateBufferAndFlickerShowConcreteNumbers() {
        assertEquals("1920×1080 @ 30 fps · 16:9", SettingValueFormat.video("0"))
        assertEquals("1280×720 @ 60 fps · 16:9", SettingValueFormat.video("1"))
        assertEquals("12 Mbps · 1500 KB/s", SettingValueFormat.bitrate("1500"))
        assertTrue(SettingValueFormat.bitrateWithRate("1500").contains("MB/min"))
        assertEquals("1000 / 2500 / 250 / 500 ms", SettingValueFormat.buffer(BufferPreset.BALANCED))
        assertEquals("400 / 1200 / 200 / 350 ms", SettingValueFormat.buffer(BufferPreset.ULTRA))
        assertEquals("1500 / 3500 / 400 / 800 ms", SettingValueFormat.buffer(BufferPreset.SMOOTH))
        assertEquals("50 Hz (EU)", SettingValueFormat.flicker("0"))
        assertEquals("60 Hz (US)", SettingValueFormat.flicker("1"))
        assertEquals("Off / 0", SettingValueFormat.sharpening(SharpeningLevel.OFF, dutch = false))
        assertEquals("Uit / 0", SettingValueFormat.sharpening(SharpeningLevel.OFF, dutch = true))
        assertEquals("1.0×", SettingValueFormat.cameraZoom("0"))
        assertEquals("par=6", SettingValueFormat.proImage("6"))
    }

    @Test
    fun streamPresetShowsConfiguredParAndKbps() {
        val balanced = SettingValueFormat.streamPreset("balanced", dutch = false)
        assertTrue(balanced.contains("2010 par=2"))
        assertTrue(balanced.contains("375 KB/s"))
        assertTrue(balanced.contains("3 Mbps") || balanced.contains("3.0 Mbps"))
        val range = SettingValueFormat.streamPreset("range", dutch = true)
        assertTrue(range.contains("2010 par=3"))
        assertTrue(range.contains("188 KB/s"))
        assertTrue(range.contains("1.5 Mbps"))
        val sharp = SettingValueFormat.streamPreset("sharp", dutch = false)
        assertTrue(sharp.contains("2010 par=0"))
        assertTrue(sharp.contains("563 KB/s"))
        assertTrue(sharp.contains("4.5 Mbps"))
        assertEquals(
            setOf("188 KB/s", "375 KB/s", "563 KB/s"),
            StreamQuickPresets.ALL.map { "${it.liveBitrateKbps} KB/s" }.toSet(),
        )
        assertTrue(SettingValueFormat.streamPreset("auto", dutch = false).contains("Auto"))
    }

    @Test
    fun remainingEstimateUsesFreeBytesAndBitrate() {
        assertEquals("—", RecordCapacity.remainingEstimateLabel(null, "1500"))
        val label = RecordCapacity.remainingEstimateLabel(7131168768, "1500")
        assertTrue(label.startsWith("~"))
        assertTrue(label.endsWith("m"))
    }

    @Test
    fun syncCompareMarksConfirmedMismatchAndUnconfirmed() {
        assertEquals(SyncMark.CONFIRMED, CameraSyncCompare.mark("1", "1"))
        assertEquals(SyncMark.MISMATCH, CameraSyncCompare.mark("1", "0"))
        assertEquals(SyncMark.UNCONFIRMED, CameraSyncCompare.mark("1", null))
        val rows = CameraSyncCompare.compare(
            expected = mapOf(2002 to "1", 2013 to "1500"),
            readback3014 = mapOf(2002 to "1"),
        )
        assertEquals(SyncMark.CONFIRMED, rows.first { it.cmd == 2002 }.mark)
        assertEquals("?", rows.first { it.cmd == 2013 }.badge())
    }
}
