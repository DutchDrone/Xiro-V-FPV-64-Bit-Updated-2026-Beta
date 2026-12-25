package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BitrateAndResolutionTest {
    @Test
    fun kbPerSecConvertsToMbpsAndBack() {
        assertEquals(12.0, BitrateMath.kbPerSecToMbps(1500.0), 0.0001)
        assertEquals(16.0, BitrateMath.kbPerSecToMbps(2000.0), 0.0001)
        assertEquals(20.0, BitrateMath.kbPerSecToMbps(2500.0), 0.0001)
        assertEquals(24.0, BitrateMath.kbPerSecToMbps(3000.0), 0.0001)
        assertEquals(30.0, BitrateMath.kbPerSecToMbps(3750.0), 0.0001)
        assertEquals(36.0, BitrateMath.kbPerSecToMbps(4500.0), 0.0001)
        assertEquals(1500.0, BitrateMath.mbpsToKbPerSec(12.0), 0.0001)
        assertEquals("12", BitrateMath.formatMbps("1500"))
        assertEquals("11.6", BitrateMath.formatMbps("1450"))
        assertEquals(
            listOf("1500", "2000", "2500", "3000", "3750", "4500"),
            MovieBitratePresets.ALL.map { it.kbPerSec },
        )
        assertEquals("12 Mbps (1500 KB/s)", MovieBitratePresets.ALL.first().label())
    }

    @Test
    fun cmd2009DeltaDetectsDropAndCappedNoChange() {
        val dropped = BitrateVerify.delta(
            beforeSeconds = 3600,
            afterSeconds = 1920,
            requestedKbPerSec = "1500",
            previousKbPerSec = "800",
        )
        assertEquals(-1680L, dropped.deltaSeconds)
        assertEquals(BitrateVerifyOutcome.DROPPED, dropped.outcome)

        val capped = BitrateVerify.delta(
            beforeSeconds = 3600,
            afterSeconds = 3600,
            requestedKbPerSec = "4500",
            previousKbPerSec = "1500",
        )
        assertEquals(0L, capped.deltaSeconds)
        assertEquals(BitrateVerifyOutcome.UNCHANGED_OR_CAPPED, capped.outcome)

        val unknown = BitrateVerify.delta(null, 1000)
        assertEquals(BitrateVerifyOutcome.UNKNOWN, unknown.outcome)

        val note = BitrateVerify.note(
            requestedKbPerSec = "4500",
            writeError = null,
            writeStatus = "0",
            previousKbPerSec = "1500",
            reportedKbPerSec = "4500",
            beforeError = null,
            afterError = null,
            delta = capped,
            dutch = false,
        )
        assertTrue(note.contains("cmd=2009 before=3600 s, after=3600 s, delta=0 s"))
        assertTrue(note.contains("No change"))
        assertFalse(note.contains("took effect"))
    }

    @Test
    fun movieSizePresetsInclude480p120AndNo1080p60() {
        val labels = NovatekCameraWrites.MOVIE_SIZE_LABELED_PRESETS.map { it.labelEn }
        assertTrue(labels.any { it.startsWith("1080p 30 fps") })
        assertTrue(labels.any { it.startsWith("720p 60 fps") })
        assertTrue(labels.any { it.startsWith("720p 30 fps") })
        assertTrue(labels.any { it.contains("480p 120 fps (Slow-Mo)") })
        assertFalse(labels.any { it.contains("1080p 60") || it.contains("1080p60") })
        assertEquals("3", NovatekCameraWrites.MOVIE_SIZE_LABELED_PRESETS.last().par)
        assertTrue(NovatekCameraWrites.MOVIE_SIZE_LABELED_PRESETS.all { it.labelEn.contains("par=") && it.labelEn.contains("?") })
        assertTrue(NovatekCameraWrites.MOVIE_SIZE_LABELED_PRESETS.last().labelNl.contains("480p 120 fps (Slow-Mo)"))
    }

    @Test
    fun cmd2009ParserPrefersValueOverStatusZero() {
        val parsed = NovatekXmlParser.parse(
            """
            <Function>
              <Cmd>2009</Cmd>
              <Status>0</Status>
              <Value>1920</Value>
            </Function>
            """.trimIndent(),
        )
        assertEquals("1920", MovieResolutionVerify.cmdValuePreferValue(parsed, 2009))
        assertEquals("0", MovieResolutionVerify.cmdValue(parsed, 2009))
        assertEquals(1920L, BitrateVerify.parseSeconds(MovieResolutionVerify.cmdValuePreferValue(parsed, 2009)))
    }
}
