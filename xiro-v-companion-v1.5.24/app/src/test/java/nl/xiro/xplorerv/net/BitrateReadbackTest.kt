package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BitrateReadbackTest {
    @Test
    fun prefersStringOverStatusSoPresetsStayDistinct() {
        val xml = """
            <Function>
              <Cmd>2014</Cmd>
              <Status>6</Status>
              <String>188</String>
            </Function>
        """.trimIndent()
        assertEquals("188", BitrateReadback.kbPerSec(NovatekXmlParser.parse(xml), 2014))
    }

    @Test
    fun usesValueWhenStringIsMissingAndIgnoresStatus() {
        val xml = """
            <Function>
              <Cmd>2014</Cmd>
              <Status>6</Status>
              <Value>375</Value>
            </Function>
        """.trimIndent()
        assertEquals("375", BitrateReadback.kbPerSec(NovatekXmlParser.parse(xml), 2014))
    }

    @Test
    fun statusOnlyResponseIsNotTreatedAsKbps() {
        val xml = """
            <Function>
              <Cmd>2014</Cmd>
              <Status>6</Status>
            </Function>
        """.trimIndent()
        assertNull(BitrateReadback.kbPerSec(NovatekXmlParser.parse(xml), 2014))
        assertEquals("6", MovieResolutionVerify.cmdValue(NovatekXmlParser.parse(xml), 2014))
    }

    @Test
    fun syncComparePrefersDedicated2014ReadbackOver3014Status() {
        val rows = CameraSyncCompare.compare(
            expected = mapOf(2014 to "563"),
            readback3014 = mapOf(2014 to "6"),
            extraReadback = mapOf(2014 to "563"),
        )
        assertEquals("563", rows.first { it.cmd == 2014 }.reported)
        assertEquals(SyncMark.CONFIRMED, rows.first { it.cmd == 2014 }.mark)
    }
}
