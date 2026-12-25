package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsRedactorTest {
    private val vector1 = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f")
    private val vector2 = hex("0a6201137e5142c58f9c400000803f0000803fe0804840051a0c190a0003ff969d9695959998c10000bcff059500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d00001e460000000000feff09027b")
    private val vector4 = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ffbebe6e80a5a58ac10000bcff049500a702000200002d0001001ff6ffdbfffbffffff000000000e098d010000a70000002900020005000076ba0000000001feffe1c687")

    @Test
    fun zerosAircraftGpsAndHomeMuxWhenUtcSecondMod3IsNotZero() {
        assertEquals(1, vector1[29].toInt() and 0xFF)
        val redacted = GpsRedactor.redactUdp6800Frame(vector1)
        assertTrue(redacted.sliceArray(3..10).all { it == 0.toByte() })
        assertTrue(redacted.sliceArray(11..18).all { it == 0.toByte() })
        assertEquals(XiroTelemetryDecoder.checksum(redacted), redacted[97].toInt() and 0xFF)
        assertPreservedTelemetry(vector1, redacted)
        assertTrue(GpsRedactor.isValidUdp6800(redacted))
        assertTrue(XiroTelemetryDecoder.decode(redacted) is DecodeResult.Ok)
    }

    @Test
    fun zerosHomeMuxOnEveryUtcSecondIncludingMod3Zero() {
        assertEquals(0, (vector2[29].toInt() and 0xFF) % 3)
        val redacted = GpsRedactor.redactUdp6800Frame(vector2)
        assertTrue(redacted.sliceArray(3..10).all { it == 0.toByte() })
        assertTrue(redacted.sliceArray(11..18).all { it == 0.toByte() })
        assertEquals(XiroTelemetryDecoder.checksum(redacted), redacted[97].toInt() and 0xFF)
        assertPreservedTelemetry(vector2, redacted)
    }

    @Test
    fun damSquareBytesInDroneAndHomeSlotsAreFullyZeroedWhenRedacted() {
        val frame = vector2.copyOf()
        putLeFloat(frame, 3, 52.37310f)
        putLeFloat(frame, 7, 4.89250f)
        putLeFloat(frame, 11, 4.89960f)
        putLeFloat(frame, 15, 52.37280f)
        frame[29] = 3
        frame[97] = XiroTelemetryDecoder.checksum(frame).toByte()
        val redacted = GpsRedactor.redactUdp6800Frame(frame)
        assertTrue(redacted.sliceArray(3..10).all { it == 0.toByte() })
        assertTrue(redacted.sliceArray(11..18).all { it == 0.toByte() })
        assertTrue((3..18).all { redacted[it] == 0.toByte() })
        assertEquals(XiroTelemetryDecoder.checksum(redacted), redacted[97].toInt() and 0xFF)
        val json = TelemetryJsonl.packetLine(
            TelemetryPacket(
                ts = "2026-12-25T10:00:03.000+00:00",
                t = 1.102,
                proto = "udp",
                endpoint = "udp-bind:6800",
                dir = "device->host",
                src = "192.168.2.254",
                sport = 44142,
                dst = "local",
                dport = 6800,
                data = frame,
            ),
        )
        val redactedLine = GpsRedactor.redactCaptureJsonlLine(json)
        val hex = Regex("\"hex\":\"([0-9a-f]+)\"").find(redactedLine)!!.groupValues[1]
        val exported = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertTrue((3..18).all { exported[it] == 0.toByte() })
        assertTrue(redactedLine.contains("\"gps_redacted\":true"))
    }

    @Test
    fun vector4KeepsRcBatterySwitchAndHeading() {
        val redacted = GpsRedactor.redactUdp6800Frame(vector4)
        assertTrue(redacted.sliceArray(3..10).all { it == 0.toByte() })
        assertTrue(redacted.sliceArray(11..18).all { it == 0.toByte() })
        assertEquals(XiroTelemetryDecoder.checksum(redacted), redacted[97].toInt() and 0xFF)
        assertPreservedTelemetry(vector4, redacted)
        val decoded = XiroTelemetryDecoder.decode(redacted) as DecodeResult.Ok
        assertEquals(listOf(1900, 1900, 1100, 1280), decoded.frame.rcInput)
        assertEquals(45, decoded.frame.candidateBatteryPct)
        assertEquals(14, decoded.frame.candidateB69)
        assertEquals(2318, decoded.frame.candidateB69to70)
        assertEquals(1, decoded.frame.switchA)
        assertEquals(5, decoded.frame.b83)
    }

    @Test
    fun jsonlHexIsRedactedAndFlaggedWithoutLocationMetadata() {
        val packet = TelemetryPacket(
            ts = "2026-12-25T10:00:01.000+00:00",
            t = 1.0,
            proto = "udp",
            endpoint = "udp-bind:6800",
            dir = "device->host",
            src = "192.168.2.254",
            sport = 6800,
            dst = "local",
            dport = 6800,
            data = vector1,
        )
        val withMeta = TelemetryJsonl.packetLine(packet).dropLast(1) +
            ",\"latitude\":52.37310,\"longitude\":4.89250,\"homeLatitude\":52.37280,\"homeLongitude\":4.89960}"
        val redacted = GpsRedactor.redactCaptureJsonlLine(withMeta)
        assertTrue(redacted.contains("\"gps_redacted\":true"))
        assertFalse(redacted.contains("latitude"))
        assertFalse(redacted.contains("longitude"))
        assertFalse(redacted.contains("52.373"))
        assertFalse(redacted.contains("4.892"))
        assertFalse(redacted.contains("52.372"))
        assertFalse(redacted.contains("4.899"))
        val hex = Regex("\"hex\":\"([0-9a-f]+)\"").find(redacted)!!.groupValues[1]
        val frame = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertTrue(frame.sliceArray(3..10).all { it == 0.toByte() })
        assertTrue(frame.sliceArray(11..18).all { it == 0.toByte() })
        assertEquals(XiroTelemetryDecoder.checksum(frame), frame[97].toInt() and 0xFF)
        assertPreservedTelemetry(vector1, frame)

        val event = """{"ts":"2026-12-25T10:00:01Z","t":0.1,"event":"udp_bound","endpoint":"0.0.0.0:6800"}"""
        assertEquals(event, GpsRedactor.redactCaptureJsonlLine(event))
    }

    @Test
    fun previewHexHidesDamSquareGpsAndHomeBytesWhenMasked() {
        val hex = vector1.joinToString("") { "%02x".format(it) }
        val masked = GpsRedactor.previewHex(hex, masked = true, max = 98)
        val revealed = GpsRedactor.previewHex(hex, masked = false, max = 98)
        assertFalse(masked.contains("0e7e5142"))
        assertFalse(masked.contains("86c99c40"))
        assertFalse(masked.contains("bf7d5142"))
        assertTrue(revealed.contains("0e7e5142"))
        assertTrue(revealed.contains("86c99c40"))
        assertTrue(revealed.contains("bf7d5142"))
        val truncated = GpsRedactor.previewHex(hex.take(64) + "...", masked = true, max = 32)
        assertFalse(truncated.contains("0e7e5142"))
        assertFalse(truncated.contains("86c99c40"))
    }

    @Test
    fun invalidChecksumFramesStillZeroGpsAndHomeBytes() {
        val short = vector1.copyOf(40)
        val redactedShort = GpsRedactor.redactUdp6800Frame(short)
        assertTrue(redactedShort.sliceArray(3..10).all { it == 0.toByte() })
        assertTrue(redactedShort.sliceArray(11..18).all { it == 0.toByte() })
        val bad = vector1.copyOf()
        bad[97] = (bad[97] + 1).toByte()
        val redactedBad = GpsRedactor.redactUdp6800Frame(bad)
        assertTrue((3..18).all { redactedBad[it] == 0.toByte() })
        assertEquals(XiroTelemetryDecoder.checksum(redactedBad), redactedBad[97].toInt() and 0xFF)
    }

    private fun assertPreservedTelemetry(original: ByteArray, redacted: ByteArray) {
        assertArrayEquals(original.sliceArray(19..96), redacted.sliceArray(19..96))
        for (i in 31..37) assertEquals(original[i], redacted[i])
        assertEquals(original[43], redacted[43])
        assertEquals(original[52], redacted[52])
        assertEquals(original[54], redacted[54])
        assertEquals(original[69], redacted[69])
        assertEquals(original[83], redacted[83])
        assertEquals(original[86], redacted[86])
        assertEquals(original[87], redacted[87])
    }

    private fun hex(text: String): ByteArray =
        text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun putLeFloat(target: ByteArray, offset: Int, value: Float) {
        val bits = value.toRawBits()
        target[offset] = bits.toByte()
        target[offset + 1] = (bits shr 8).toByte()
        target[offset + 2] = (bits shr 16).toByte()
        target[offset + 3] = (bits shr 24).toByte()
    }
}
