package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class XiroTelemetryDecoderTest {
    private val vector1 = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f")
    private val vector2 = hex("0a6201137e5142c58f9c400000803f0000803fe0804840051a0c190a0003ff969d9695959998c10000bcff059500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d00001e460000000000feff09027b")
    private val vector3 = hex("0a6201097e5142328f9c4086c99c40bf7d51427f0e48c0001a0c190a0004ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d00000aba0000000000feffe1c6fe")
    private val vector4 = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ffbebe6e80a5a58ac10000bcff049500a702000200002d0001001ff6ffdbfffbffffff000000000e098d010000a70000002900020005000076ba0000000001feffe1c687")

    @Test
    fun decodesThreeAnonymizedDamSquareVectors() {
        val first = ok(vector1)
        assertClose(52.37310f, first.latitude, 0.00002f)
        assertClose(4.89250f, first.longitude, 0.00002f)
        assertTrue(first.homeUpdated)
        assertClose(4.89960f, first.homeLongitude!!, 0.00002f)
        assertClose(52.37280f, first.homeLatitude!!, 0.00002f)
        assertEquals(1, first.utc.second % 3)
        assertEquals(4, first.muxIndex)
        assertClose(-178.02, first.headingDegRaw, 0.02)
        assertTrue(first.headingDeltaDeg < 0.02)
        assertEquals("Z", first.headingCardinal)
        assertEquals(182, kotlin.math.round(first.headingDeg).toInt())
        assertEquals("182° Z", XiroTelemetryDecoder.headingLabel(first))
        assertNotNull(first.distanceToHomeMeters)
        assertTrue(abs(first.distanceToHomeMeters!! - 483.0) < 5.0)
        val relative = XiroTelemetryDecoder.homeRelativeBearingDeg(first)
        assertNotNull(relative)
        assertTrue(relative!! in 0.0..360.0)
        assertTrue(XiroTelemetryDecoder.homeRelativeBearingDeg(first.copy(homeLatitude = null, homeLongitude = null)) == null)
        assertEquals("2026-12-25 10:00:01 UTC", first.utc.isoUtc())

        val second = ok(vector2, first.homeLatitude, first.homeLongitude)
        assertEquals(0, second.utc.second % 3)
        assertEquals(5, second.muxIndex)
        assertEquals(1.0f, second.muxFloatA)
        assertEquals(1.0f, second.muxFloatB)
        assertFalse(second.homeUpdated)
        assertClose(first.homeLatitude!!, second.homeLatitude!!, 0.00002f)
        assertClose(first.homeLongitude!!, second.homeLongitude!!, 0.00002f)
        assertClose(179.50, second.headingDegRaw, 0.02)
        assertTrue(second.headingDeltaDeg < 0.02)
        assertNotNull(second.distanceToHomeMeters)

        val third = ok(vector3, second.homeLatitude, second.homeLongitude)
        assertEquals(1, third.utc.second % 3)
        assertTrue(third.homeUpdated)
        assertEquals(0, third.unconfirmed.b23)
        assertTrue(abs(third.distanceToHomeMeters!! - 484.0) < 5.0)
        assertEquals(5, first.unconfirmed.b23)
        assertEquals(397, first.unconfirmed.b71to72)
        assertEquals(listOf(1500, 1570, 1500, 1490), first.rcInput)
        assertEquals(listOf(1490, 1530, 1520), first.rcOutput)
        assertEquals(3, first.switchA)
        assertEquals(29, first.switchB)
        assertEquals("M3", XiroTelemetryDecoder.switchLabel(first))
        assertEquals(29, first.b83)
        assertEquals(29, first.b83to84)
        assertEquals(48, first.candidateBatteryPct)
        assertEquals("~48%", XiroTelemetryDecoder.candidateBatteryLabel(first))
        assertEquals(20, first.candidateB69)
        assertEquals(2324, first.candidateB69to70)
        assertEquals("b[69..70]: 2324 (~11,62 V?)", XiroTelemetryDecoder.candidateRemainLabel(first))
    }

    @Test
    fun decodesAnonymizedVector4StickAndSwitchFields() {
        val frame = ok(vector4)
        assertEquals(0x87, vector4[97].toInt() and 0xFF)
        assertTrue(frame.homeUpdated)
        assertClose(52.37310f, frame.latitude, 0.00002f)
        assertEquals(listOf(1900, 1900, 1100, 1280), frame.rcInput)
        assertEquals(listOf(1650, 1650, 1380), frame.rcOutput)
        assertEquals(45, frame.candidateBatteryPct)
        assertEquals("~45%", XiroTelemetryDecoder.candidateBatteryLabel(frame))
        assertEquals(14, frame.candidateB69)
        assertEquals(2318, frame.candidateB69to70)
        assertEquals("b[69..70]: 2318 (~11,59 V?)", XiroTelemetryDecoder.candidateRemainLabel(frame))
        assertEquals(1, frame.switchA)
        assertEquals(5, frame.b83)
        assertEquals(5, frame.b83to84)
        assertEquals("M1", XiroTelemetryDecoder.switchLabel(frame))
        assertEquals(1, frame.unconfirmed.b92)
        assertEquals(1, frame.switchA)
        assertTrue(frame.switchA != frame.b83)
        assertEquals(182, kotlin.math.round(frame.headingDeg).toInt())
        assertNotNull(frame.distanceToHomeMeters)
        assertTrue(abs(frame.distanceToHomeMeters!! - 483.0) < 5.0)
    }

    @Test
    fun rejectsBadLengthHeaderAndChecksum() {
        val short = vector1.copyOf(40)
        assertTrue(XiroTelemetryDecoder.decode(short) is DecodeResult.Rejected)

        val badHeader = vector1.copyOf()
        badHeader[0] = 0x0B
        val header = XiroTelemetryDecoder.decode(badHeader)
        assertTrue(header is DecodeResult.Rejected)
        assertTrue((header as DecodeResult.Rejected).reason.contains("header"))

        val badSum = vector1.copyOf()
        badSum[97] = (badSum[97] + 1).toByte()
        val checksum = XiroTelemetryDecoder.decode(badSum)
        assertTrue(checksum is DecodeResult.Rejected)
        assertTrue((checksum as DecodeResult.Rejected).reason.contains("checksum"))
    }

    @Test
    fun homeSlotIgnoresMuxOnesAndKeepsPreviousFix() {
        val mux = ok(vector2)
        assertNull(mux.homeLatitude)
        assertFalse(XiroTelemetryDecoder.saneHome(1.0f, 1.0f))
        assertFalse(XiroTelemetryDecoder.saneHome(57.5f, -83.5f))
        assertEquals("••.•••", XiroTelemetryDecoder.maskCoord(52.37310f))
        assertFalse(XiroTelemetryDecoder.maskCoord(52.37310f).any { it.isDigit() })
    }

    @Test
    fun capture4ParsesU16VoltageCandidateI16AndNanMux() {
        val nan = vector2.copyOf()
        val nanBytes = byteArrayOf(0x00, 0x00, 0xc0.toByte(), 0x7f)
        nanBytes.copyInto(nan, 11)
        nanBytes.copyInto(nan, 15)
        nan[97] = XiroTelemetryDecoder.checksum(nan).toByte()
        val mux = ok(nan)
        assertEquals(0, mux.utc.second % 3)
        assertTrue(mux.muxFloatA.isNaN())
        assertTrue(mux.muxFloatB.isNaN())
        assertEquals("—", XiroTelemetryDecoder.formatMuxFloat(mux.muxFloatA))
        assertEquals("—", XiroTelemetryDecoder.formatMuxFloat(mux.muxFloatB))
        assertFalse(mux.homeUpdated)

        val reboot = vector4.copyOf()
        reboot[83] = 0x8E.toByte()
        reboot[84] = 0xF9.toByte()
        reboot[97] = XiroTelemetryDecoder.checksum(reboot).toByte()
        val shifted = ok(reboot)
        assertEquals(-1650, shifted.b83to84)
        assertEquals("b[83..84]: -1650", XiroTelemetryDecoder.candidateB83Label(shifted))
        assertEquals(2318, shifted.candidateB69to70)
    }

    private fun ok(data: ByteArray, homeLat: Float? = null, homeLon: Float? = null): DecodedFlightState {
        val result = XiroTelemetryDecoder.decode(data, homeLat, homeLon)
        assertTrue(result is DecodeResult.Ok)
        return (result as DecodeResult.Ok).frame
    }

    private fun hex(text: String): ByteArray =
        text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun assertClose(expected: Float, actual: Float, eps: Float) {
        assertTrue("expected $expected got $actual", abs(expected - actual) <= eps)
    }

    private fun assertClose(expected: Double, actual: Double, eps: Double) {
        assertTrue("expected $expected got $actual", abs(expected - actual) <= eps)
    }
}
