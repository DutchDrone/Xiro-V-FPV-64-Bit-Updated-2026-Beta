package nl.xiro.xplorerv.net

import org.junit.Assert.assertTrue
import org.junit.Test

class NovatekInterpreterBatteryNoteTest {
    @Test
    fun batterySummarySaysCameraHasNoSeparateBattery() {
        val parsed = NovatekXmlParser.parse(
            """
            <Function>
              <Cmd>3019</Cmd>
              <Status>0</Status>
              <Value>5</Value>
            </Function>
            """.trimIndent(),
        )
        val reading = NovatekInterpreter.interpretNumeric(3019, parsed, null)
        assertTrue(reading.dutchSummary.contains("geen aparte accu"))
        assertTrue(reading.dutchSummary.contains("I2C-vluchtaccu"))
        assertTrue(reading.dutchSummary.contains("laden"))
    }
}
