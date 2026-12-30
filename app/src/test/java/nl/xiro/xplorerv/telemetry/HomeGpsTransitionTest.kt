package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGpsTransitionTest {
    private val vector1 = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f")

    @Test
    fun homeBytesGoingFromZeroToNonZeroStaySafeForHudAndSafety() {
        val zeroHome = vector1.copyOf()
        for (i in 11..18) zeroHome[i] = 0
        zeroHome[29] = 0
        zeroHome[97] = XiroTelemetryDecoder.checksum(zeroHome).toByte()
        val before = XiroTelemetryDecoder.decode(zeroHome) as DecodeResult.Ok
        val after = XiroTelemetryDecoder.decode(vector1, before.frame.homeLatitude, before.frame.homeLongitude) as DecodeResult.Ok
        assertNotNull(after.frame.homeLatitude)
        assertNotNull(after.frame.homeLongitude)
        val live = Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            lastFrame = after.frame,
            validPackets = 6,
            hz = 5.0,
            ageMs = 40L,
        )
        FpvHudFormat.homeLine(live, privacyMaskGps = true)
        FpvHudFormat.compactDistance(live)
        FpvHudFormat.compactHeading(live)
        FpvHudFormat.homeRelativeBearingDeg(live)
        GpsFixSafety.instantOk(live)
        GpsFixSafetyTracker().evaluate(live)
        GpsSpeedCalculator().update(live)
        val redacted = GpsRedactor.redactUdp6800Frame(vector1)
        assertTrue((3..18).all { redacted[it] == 0.toByte() })
    }

    private fun hex(text: String): ByteArray =
        text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
