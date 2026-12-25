package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HjAnalyzerTest {
    @Test
    fun emptyAndShortFilesAreHandledHonestly() {
        val empty = HjAnalyzer.analyze("leeg.hj", ByteArray(0))
        assertEquals(0, empty.size)
        assertTrue(empty.report.contains("leeg"))
        assertTrue(empty.report.contains(FlightConstants.OFFSETS_UNCONFIRMED_NOTICE))

        val short = HjAnalyzer.analyze("kort.HJ", ByteArray(10) { 7 })
        assertEquals(10, short.size)
        assertTrue(short.report.contains("korter dan 98"))
        assertTrue(short.hexHead.startsWith("07"))
        assertEquals(16, short.sha256Prefix.length)
    }

    @Test
    fun raw98ByteChunksAndOffsetSkipHypothesisAreLabeled() {
        val raw = ByteArray(98 * 3) { idx -> (idx % 98).toByte() }
        val rawReport = HjAnalyzer.analyze("raw.hj", raw).report
        assertTrue(rawReport.contains("Ruwe 98-byte chunks"))
        assertTrue(rawReport.contains("3 frame(s)"))

        val hypothesis = ByteArray(1 + 99 * 2)
        hypothesis[0] = 0x00
        val hypReport = HjAnalyzer.analyze("hyp.hj", hypothesis).report
        assertTrue(hypReport.contains("Hypothese offset=1, skip=99"))
        assertTrue(hypReport.contains("hypothese"))
        assertTrue(hypReport.contains("Hypothese-payload na 1 prefixbyte"))
    }

    @Test
    fun hintScanFindsPlantedLittleEndianLatitude() {
        val bytes = ByteArray(64)
        val latE7 = (52.37 * 1e7).toInt()
        ByteBuffer.wrap(bytes, 8, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(latE7)
        val hint = HjAnalyzer.parseHint("lat", "52.37")!!
        val report = HjAnalyzer.analyze("hint.hj", bytes, listOf(hint)).report
        assertTrue(report.contains("Hint-scan") || report.contains("hint lat"))
        assertTrue(report.contains("off=8"))
        assertTrue(report.contains("i32le"))
    }

    @Test
    fun commaDecimalHintParses() {
        val hint = HjAnalyzer.parseHint("voltage", "15,8")
        assertEquals(15.8, hint!!.value, 0.0001)
    }
}
