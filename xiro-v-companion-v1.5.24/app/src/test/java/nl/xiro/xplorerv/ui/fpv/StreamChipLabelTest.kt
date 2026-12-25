package nl.xiro.xplorerv.ui.fpv

import nl.xiro.xplorerv.net.StreamQuickPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamChipLabelTest {
    @Test
    fun chipShowsPresetSpsParAndMeasuredBitrate() {
        val label = streamChipLabel(
            presetId = "sharp",
            dutch = true,
            spsWidth = 640,
            spsHeight = 360,
            liveSizePar = "3",
            measuredBitrateBps = 1_600_000,
        )
        assertTrue(label.contains("Scherp"))
        assertTrue(label.contains("640×360"))
        assertTrue(label.contains("2010=3"))
        assertTrue(label.contains("1.6 Mbps"))
    }

    @Test
    fun chipShowsDistinctDeclaredPresetBitrates() {
        val range = streamChipLabel("range", dutch = true, liveBitrateKbps = StreamQuickPresets.RANGE_KBPS)
        val balanced = streamChipLabel("balanced", dutch = true, liveBitrateKbps = StreamQuickPresets.BALANCED_KBPS)
        val sharp = streamChipLabel("sharp", dutch = true, liveBitrateKbps = StreamQuickPresets.SHARP_KBPS)
        assertTrue(range.contains("2014=188"))
        assertTrue(balanced.contains("2014=375"))
        assertTrue(sharp.contains("2014=563"))
        assertEquals(3, setOf(range, balanced, sharp).size)
    }

    @Test
    fun autoLoweredChipNamesTheReducedSps() {
        val label = streamChipLabel(
            presetId = "auto",
            dutch = true,
            spsWidth = 640,
            spsHeight = 360,
            adaptiveSteppedDown = true,
        )
        assertEquals("Stream · Auto: 640×360 (verlaagd)", label)
    }
}
