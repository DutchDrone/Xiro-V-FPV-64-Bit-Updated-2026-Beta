package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GpsFixSafetyTest {
    private val vector1 = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f")
    private val vector3 = hex("0a6201097e5142328f9c4086c99c40bf7d51427f0e48c0001a0c190a0004ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d00000aba0000000000feffe1c6fe")

    @Test
    fun b23ZeroIsUnsafeRedCross() {
        val first = decode(vector1)
        val noFix = decode(withB23(vector3, 0), first.homeLatitude, first.homeLongitude)
        val tracker = GpsFixSafetyTracker()
        assertFalse(tracker.evaluate(live(noFix, packets = 3), nowMs = 1_000L))
        assertFalse(GpsFixSafety.instantOk(noFix))
    }

    @Test
    fun nanHomeIsUnsafeRedCross() {
        val nanHome = decode(withNanHome(vector1))
        assertTrue(nanHome.homeLatitude == null || nanHome.homeLatitude?.isNaN() == true)
        val tracker = GpsFixSafetyTracker()
        assertFalse(tracker.evaluate(live(nanHome, packets = 1), nowMs = 1_000L))
    }

    @Test
    fun largeJumpOrIndoorDriftIsUnsafeRedCross() {
        val first = decode(vector1)
        val tracker = GpsFixSafetyTracker()
        assertTrue(tracker.evaluate(live(first, packets = 1), nowMs = 1_000L))

        val jumped = decode(shiftLat(vector1, 0.001f), first.homeLatitude, first.homeLongitude)
        assertFalse(tracker.evaluate(live(jumped, packets = 2), nowMs = 1_200L))

        val drift = GpsFixSafetyTracker()
        var lat = first.latitude
        var safe = true
        for (i in 0 until 40) {
            val frame = decode(setLat(vector1, lat), first.homeLatitude, first.homeLongitude)
            safe = drift.evaluate(live(frame, packets = i + 1), nowMs = 1_000L + i * 400L)
            lat += 0.000008f
        }
        assertFalse(safe)
    }

    @Test
    fun steadyValidB23AtLeastFiveIsSafeGreenThumb() {
        val first = decode(vector1)
        assertTrue(first.unconfirmed.b23 >= 5)
        val tracker = GpsFixSafetyTracker()
        var safe = false
        for (i in 0 until 8) {
            safe = tracker.evaluate(live(first, packets = i + 1, hex = "steady-$i"), nowMs = 1_000L + i * 200L)
        }
        assertTrue(safe)
        assertTrue(GpsFixSafety.instantOk(first))
    }

    private fun live(frame: DecodedFlightState, packets: Int, hex: String = ""): Udp6800LiveSnapshot {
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

    private fun withNanHome(raw: ByteArray): ByteArray {
        val copy = raw.copyOf()
        val buf = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
        buf.putFloat(11, Float.NaN)
        buf.putFloat(15, Float.NaN)
        copy[97] = XiroTelemetryDecoder.checksum(copy).toByte()
        return copy
    }

    private fun shiftLat(raw: ByteArray, delta: Float): ByteArray {
        val lat = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).getFloat(3)
        return setLat(raw, lat + delta)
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
