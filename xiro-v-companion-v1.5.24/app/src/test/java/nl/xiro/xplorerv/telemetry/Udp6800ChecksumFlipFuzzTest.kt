package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class Udp6800ChecksumFlipFuzzTest(
    private val index: Int,
) {
    @Test
    fun singleBitFlipOnAnyOfThe98BytesIsRejectedAndGpsStaysRedacted() {
        val original = DamSquareFrames.valid()
        assertTrue(XiroTelemetryDecoder.decode(original) is DecodeResult.Ok)
        val flipped = original.copyOf()
        flipped[index] = (flipped[index].toInt() xor 0x01).toByte()
        val decoded = XiroTelemetryDecoder.decode(flipped)
        assertTrue("flip at b[$index] must fail decode", decoded is DecodeResult.Rejected)
        val reason = (decoded as DecodeResult.Rejected).reason
        if (index in 0..2) {
            assertTrue(reason.contains("header") || reason.contains("checksum"))
        } else {
            assertTrue(reason.contains("checksum") || reason.contains("header"))
        }
        assertFalse(GpsRedactor.isValidUdp6800(flipped))

        val redacted = GpsRedactor.redactUdp6800Frame(flipped)
        assertTrue((3..18).all { redacted[it] == 0.toByte() })
        val report = GpsRedactor.sanitizeText(
            "lat=${DamSquareFrames.LAT} lon=${DamSquareFrames.LON} hex=${DamSquareFrames.hex(flipped)}",
        )
        assertFalse(report.contains("52.37310"))
        assertFalse(report.contains("4.89250"))
        val redactedHex = DamSquareFrames.hex(redacted)
        assertTrue(redactedHex.startsWith("0a6201") || index in 0..2)
        if (index in 0..2) {
            assertFalse(
                "header flip must stay invalid after GPS zeroing",
                GpsRedactor.isValidUdp6800(redacted),
            )
        } else {
            assertEquals(XiroTelemetryDecoder.checksum(redacted), redacted[97].toInt() and 0xFF)
            assertTrue(GpsRedactor.isValidUdp6800(redacted))
            val decodedRedacted = XiroTelemetryDecoder.decode(redacted) as DecodeResult.Ok
            assertEquals(0f, decodedRedacted.frame.latitude)
            assertEquals(0f, decodedRedacted.frame.longitude)
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "byte={0}")
        fun indexes(): List<Array<Int>> = (0..97).map { arrayOf(it) }
    }
}
