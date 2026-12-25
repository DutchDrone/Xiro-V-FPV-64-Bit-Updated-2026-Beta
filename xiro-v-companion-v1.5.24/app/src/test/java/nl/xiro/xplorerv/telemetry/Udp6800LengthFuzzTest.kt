package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class Udp6800LengthFuzzTest(
    private val length: Int,
) {
    @Test
    fun decoderRejectsEveryNon98ByteLengthAndRedactorNeverLeaksGps() {
        val valid = DamSquareFrames.valid()
        val frame = when {
            length <= 0 -> ByteArray(0)
            length < valid.size -> valid.copyOf(length)
            else -> valid + ByteArray(length - valid.size) { 0x5A }
        }
        assertEquals(length, frame.size)
        val decoded = XiroTelemetryDecoder.decode(frame)
        assertTrue("len=$length must be rejected", decoded is DecodeResult.Rejected)
        assertTrue((decoded as DecodeResult.Rejected).reason.contains("lengte"))

        val redacted = GpsRedactor.redactUdp6800Frame(frame)
        assertEquals(length, redacted.size)
        if (length > 3) {
            val lastDrone = minOf(10, redacted.lastIndex)
            if (lastDrone >= 3) {
                assertTrue((3..lastDrone).all { redacted[it] == 0.toByte() })
            }
        }
        if (length > 11) {
            val lastHome = minOf(18, redacted.lastIndex)
            assertTrue((11..lastHome).all { redacted[it] == 0.toByte() })
        }
        val leaked = DamSquareFrames.hex(redacted)
        assertTrue(!leaked.contains("52.373"))
        val originalGpsHex = DamSquareFrames.hex(DamSquareFrames.gpsFloatBytes(valid))
        if (length >= 19) {
            assertTrue(
                "redacted frame must not keep Dam Square GPS bytes at len=$length",
                !DamSquareFrames.hex(redacted).contains(originalGpsHex),
            )
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "len={0}")
        fun lengths(): List<Array<Int>> {
            val truncated = (0..97).map { arrayOf(it) }
            val oversized = (99..512).map { arrayOf(it) }
            return truncated + oversized
        }
    }
}
