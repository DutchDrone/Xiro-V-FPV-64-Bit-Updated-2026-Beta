package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovatekInterpreterTest {
    @Test
    fun parsesCmd3002SupportedCommandList() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" ?>
            <Function>
              <Cmd>1001</Cmd>
              <Cmd>1002</Cmd>
              <Cmd>1003</Cmd>
              <Cmd>2001</Cmd>
              <Cmd>3002</Cmd>
              <Cmd>3016</Cmd>
              <Cmd>3017</Cmd>
              <Cmd>3019</Cmd>
              <Cmd>4001</Cmd>
            </Function>
        """.trimIndent()
        val parsed = NovatekXmlParser.parse(xml)
        val ids = NovatekInterpreter.supportedCommandIds(parsed)
        assertEquals(listOf(1001, 1002, 1003, 2001, 3002, 3016, 3017, 3019, 4001), ids)
        val summary = NovatekInterpreter.capabilitySummary(ids)
        assertTrue(summary.contains("9 ondersteunde commando's"))
        assertTrue(summary.contains("3019"))
        assertFalse(summary.contains("2025"))
    }

    @Test
    fun parsesDiskFreePhotoCountAndBattery() {
        val disk = NovatekXmlParser.parse(
            """
            <Function>
              <Cmd>3017</Cmd>
              <Status>0</Status>
              <Value>5159288832</Value>
            </Function>
            """.trimIndent(),
        )
        val diskReading = NovatekInterpreter.interpretNumeric(3017, disk, null)
        assertEquals(5159288832L, diskReading.numericValue)
        assertTrue(diskReading.dutchSummary.contains("Vrije SD-ruimte"))
        assertTrue(diskReading.supported)

        val photos = NovatekXmlParser.parse(
            """
            <Function>
              <Cmd>1003</Cmd>
              <Status>0</Status>
              <Value>378</Value>
            </Function>
            """.trimIndent(),
        )
        val photoReading = NovatekInterpreter.interpretNumeric(1003, photos, null)
        assertEquals(378L, photoReading.numericValue)
        assertTrue(photoReading.dutchSummary.contains("378"))

        val battery = NovatekXmlParser.parse(
            """
            <Function>
              <Cmd>3019</Cmd>
              <Status>0</Status>
              <Value>5</Value>
            </Function>
            """.trimIndent(),
        )
        val batteryReading = NovatekInterpreter.interpretNumeric(3019, battery, null)
        assertEquals(5L, batteryReading.numericValue)
        assertTrue(batteryReading.dutchSummary.contains("laden"))
        assertEquals("vol", NovatekInterpreter.batteryLabel(0))
        assertEquals("medium", NovatekInterpreter.batteryLabel(1))
        assertEquals("laag", NovatekInterpreter.batteryLabel(2))
        assertEquals("leeg", NovatekInterpreter.batteryLabel(3))
        assertEquals("uitgeput", NovatekInterpreter.batteryLabel(4))
    }

    @Test
    fun errorStatusIsNotTreatedAsSupport() {
        val parsed = NovatekXmlParser.parse(
            """
            <Function>
              <Cmd>3019</Cmd>
              <Status>-256</Status>
            </Function>
            """.trimIndent(),
        )
        val reading = NovatekInterpreter.interpretNumeric(3019, parsed, null)
        assertTrue(reading.error)
        assertFalse(reading.supported)
        assertTrue(reading.dutchSummary.contains("niet ondersteund") || reading.dutchSummary.contains("fout"))
    }

    @Test
    fun missingCommandIn3002IsGatedHonestly() {
        val note = NovatekInterpreter.gateNote(2025, setOf(1001, 3014))
        assertTrue(note!!.contains("niet in de cmd=3002-lijst"))
        assertEquals(null, NovatekInterpreter.gateNote(1001, setOf(1001, 3014)))
    }
}
