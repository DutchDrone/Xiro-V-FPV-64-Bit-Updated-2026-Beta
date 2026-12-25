package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GpsSpeedCalculatorTest {
    private val vector1 = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f")

    @Test
    fun normalMovementReportsKmh() {
        val calc = GpsSpeedCalculator()
        val first = decode(vector1)
        assertEquals("—", calc.update(live(first, packets = 1, hex = "a"), nowMs = 1_000L))
        val moved = decode(setLat(vector1, first.latitude + 0.0000354f), first.homeLatitude, first.homeLongitude)
        val label = calc.update(live(moved, packets = 2, hex = "b"), nowMs = 2_000L)
        assertTrue(label.endsWith(" km/h"))
        val kmh = label.removeSuffix(" km/h").toDouble()
        assertTrue("expected ~14 km/h, got $label", kmh in 10.0..20.0)
        assertTrue(!label.contains("52."))
        assertTrue(!label.contains("4.89"))
    }

    @Test
    fun stationaryFixShowsZero() {
        val calc = GpsSpeedCalculator()
        val first = decode(vector1)
        calc.update(live(first, packets = 1, hex = "a"), nowMs = 1_000L)
        val label = calc.update(live(first, packets = 2, hex = "b"), nowMs = 2_000L)
        assertEquals("0.0 km/h", label)
    }

    @Test
    fun weakOrMissingFixIsDash() {
        val calc = GpsSpeedCalculator()
        val first = decode(vector1)
        calc.update(live(first, packets = 1, hex = "a"), nowMs = 1_000L)
        val weak = decode(withB23(vector1, 0), first.homeLatitude, first.homeLongitude)
        assertEquals("—", calc.update(live(weak, packets = 2, hex = "b"), nowMs = 2_000L))
        assertEquals("—", calc.update(null, nowMs = 3_000L))
        assertEquals("—", calc.update(live(first, packets = 3, hex = "c").copy(listening = false), nowMs = 4_000L))
    }

    @Test
    fun impossibleSpikeIsRejected() {
        val calc = GpsSpeedCalculator()
        val first = decode(vector1)
        calc.update(live(first, packets = 1, hex = "a"), nowMs = 1_000L)
        calc.update(live(first, packets = 2, hex = "b"), nowMs = 2_000L)
        val jumped = decode(setLat(vector1, first.latitude + 0.01f), first.homeLatitude, first.homeLongitude)
        val label = calc.update(live(jumped, packets = 3, hex = "c"), nowMs = 2_200L)
        assertEquals("0.0 km/h", label)
    }

    @Test
    fun staleFramesResetToDash() {
        val calc = GpsSpeedCalculator()
        val first = decode(vector1)
        calc.update(live(first, packets = 1, hex = "a"), nowMs = 1_000L)
        calc.update(live(first, packets = 2, hex = "b"), nowMs = 2_000L)
        val stale = live(first, packets = 3, hex = "c").copy(stale = true, ageMs = 2_500L)
        assertEquals("—", calc.update(stale, nowMs = 5_000L))
    }

    private fun live(
        frame: DecodedFlightState,
        packets: Int,
        hex: String,
    ): Udp6800LiveSnapshot {
        return Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            validPackets = packets,
            lastFrame = frame,
            lastHex = hex,
            ageMs = 40L,
        )
    }

    private fun decode(
        data: ByteArray,
        homeLat: Float? = null,
        homeLon: Float? = null,
    ): DecodedFlightState {
        val result = XiroTelemetryDecoder.decode(data, homeLat, homeLon)
        check(result is DecodeResult.Ok)
        return result.frame
    }

    private fun withB23(raw: ByteArray, value: Int): ByteArray {
        val copy = raw.copyOf()
        copy[23] = value.toByte()
        copy[97] = XiroTelemetryDecoder.checksum(copy).toByte()
        return copy
    }

    private fun setLat(raw: ByteArray, lat: Float): ByteArray {
        val copy = raw.copyOf()
        ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN).putFloat(3, lat)
        copy[97] = XiroTelemetryDecoder.checksum(copy).toByte()
        return copy
    }

    private fun hex(text: String): ByteArray =
        text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
