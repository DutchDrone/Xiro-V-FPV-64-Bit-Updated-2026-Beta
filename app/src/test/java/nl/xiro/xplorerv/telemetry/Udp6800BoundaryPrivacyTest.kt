package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.ui.fpv.AlertSeverity
import nl.xiro.xplorerv.ui.fpv.HudAlertEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Udp6800BoundaryPrivacyTest {
    @Test
    fun damSquareFrameDecodesAndRedactsWithoutLeakingCoordinates() {
        val frame = DamSquareFrames.valid()
        val ok = XiroTelemetryDecoder.decode(frame) as DecodeResult.Ok
        assertEquals(DamSquareFrames.LAT, ok.frame.latitude, 0.00002f)
        assertEquals(DamSquareFrames.LON, ok.frame.longitude, 0.00002f)
        assertTrue(ok.frame.homeUpdated)
        assertEquals(DamSquareFrames.HOME_LAT, ok.frame.homeLatitude!!, 0.00002f)
        assertEquals(DamSquareFrames.HOME_LON, ok.frame.homeLongitude!!, 0.00002f)

        val redacted = GpsRedactor.redactUdp6800Frame(frame)
        assertTrue((3..18).all { redacted[it] == 0.toByte() })
        val redactedOk = XiroTelemetryDecoder.decode(redacted) as DecodeResult.Ok
        assertEquals(0f, redactedOk.frame.latitude)
        assertEquals(0f, redactedOk.frame.longitude)
        val json = """{"hex":"${DamSquareFrames.hex(frame)}","latitude":52.37310,"longitude":4.89250,"homeLatitude":52.37280,"homeLongitude":4.89960}"""
        val redactedJson = GpsRedactor.redactCaptureJsonlLine(json)
        assertFalse(redactedJson.contains("52.373"))
        assertFalse(redactedJson.contains("4.892"))
        assertFalse(redactedJson.contains("52.372"))
        assertFalse(redactedJson.contains("4.899"))
        assertTrue(redactedJson.contains("\"gps_redacted\":true"))
        val exported = Regex("\"hex\":\"([0-9a-f]+)\"").find(redactedJson)!!.groupValues[1]
        val exportedBytes = exported.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertTrue((3..18).all { exportedBytes[it] == 0.toByte() })
    }

    @Test
    fun gpsBoundaryCoordinatesAreClassifiedWithoutInventingFixes() {
        assertTrue(XiroTelemetryDecoder.saneAircraft(90.0f, 180.0f))
        assertTrue(XiroTelemetryDecoder.saneAircraft(-90.0f, -180.0f))
        assertTrue(XiroTelemetryDecoder.saneAircraft(DamSquareFrames.LAT, DamSquareFrames.LON))
        assertFalse(XiroTelemetryDecoder.saneAircraft(0f, 0f))
        assertFalse(XiroTelemetryDecoder.saneAircraft(90.1f, 4.89f))
        assertFalse(XiroTelemetryDecoder.saneAircraft(52.37f, 180.1f))
        assertFalse(XiroTelemetryDecoder.saneAircraft(Float.NaN, DamSquareFrames.LON))
        assertFalse(XiroTelemetryDecoder.saneAircraft(DamSquareFrames.LAT, Float.POSITIVE_INFINITY))
        assertFalse(XiroTelemetryDecoder.saneHome(1.0f, 1.0f))
        assertFalse(XiroTelemetryDecoder.saneHome(57.5f, -83.5f))
        assertTrue(XiroTelemetryDecoder.saneHome(DamSquareFrames.HOME_LAT, DamSquareFrames.HOME_LON))

        val pole = DamSquareFrames.valid(lat = 90.0f, lon = 180.0f, utcSecond = 1)
        val poleOk = XiroTelemetryDecoder.decode(pole) as DecodeResult.Ok
        assertEquals(90.0f, poleOk.frame.latitude)
        assertEquals(180.0f, poleOk.frame.longitude)
        assertNotNull(poleOk.frame.distanceToHomeMeters)

        val zero = DamSquareFrames.valid(lat = 0f, lon = 0f)
        val zeroOk = XiroTelemetryDecoder.decode(zero) as DecodeResult.Ok
        assertNull(zeroOk.frame.distanceToHomeMeters)
    }

    @Test
    fun headingAndSatelliteExtremesStayFiniteOrDash() {
        val north = DamSquareFrames.valid(headingDeg = 0.0)
        val northOk = XiroTelemetryDecoder.decode(north) as DecodeResult.Ok
        assertEquals("N", northOk.frame.headingCardinal)
        val wrap = DamSquareFrames.valid(headingDeg = 359.6)
        val wrapOk = XiroTelemetryDecoder.decode(wrap) as DecodeResult.Ok
        assertTrue(wrapOk.frame.headingDeg in 0.0..360.0)
        assertEquals("—", XiroTelemetryDecoder.headingLabel(null))
        assertEquals("N", XiroTelemetryDecoder.cardinal(0.0))
        assertEquals("Z", XiroTelemetryDecoder.cardinal(180.0))
        assertEquals("—", XiroTelemetryDecoder.cardinal(Double.NaN))

        val sats0 = DamSquareFrames.valid(satellitesHint = 0)
        val sats0Ok = XiroTelemetryDecoder.decode(sats0) as DecodeResult.Ok
        assertEquals(0, sats0Ok.frame.unconfirmed.b23)
        val live = Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            lastFrame = sats0Ok.frame,
            lastHex = DamSquareFrames.hex(sats0),
            validPackets = 1,
        )
        assertFalse(GpsSpeedCalculator.usable(live))
        val sats5 = DamSquareFrames.valid(satellitesHint = 5)
        val sats5Ok = XiroTelemetryDecoder.decode(sats5) as DecodeResult.Ok
        assertEquals(5, sats5Ok.frame.unconfirmed.b23)
    }

    @Test
    fun batteryByteOutsideZeroToHundredIsNotTreatedAsPercent() {
        val over = DamSquareFrames.valid(batteryPct = 140)
        val overOk = XiroTelemetryDecoder.decode(over) as DecodeResult.Ok
        assertNull(overOk.frame.candidateBatteryPct)
        assertEquals("—", XiroTelemetryDecoder.candidateBatteryLabel(overOk.frame))
        val full = DamSquareFrames.valid(batteryPct = 100)
        assertEquals(100, (XiroTelemetryDecoder.decode(full) as DecodeResult.Ok).frame.candidateBatteryPct)
        val empty = DamSquareFrames.valid(batteryPct = 0)
        assertEquals(0, (XiroTelemetryDecoder.decode(empty) as DecodeResult.Ok).frame.candidateBatteryPct)
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(0))
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(20))
        assertEquals(AlertSeverity.WARNING, HudAlertEvaluator.batterySeverity(21))
        assertEquals(AlertSeverity.WARNING, HudAlertEvaluator.batterySeverity(30))
        assertEquals(AlertSeverity.NORMAL, HudAlertEvaluator.batterySeverity(31))
        assertTrue(HudAlertEvaluator.batteryShouldBlink(AlertSeverity.CRITICAL))
    }

    @Test
    fun speedCalculatorRejectsImpossibleJumpsAndKeepsPrivacy() {
        val calc = GpsSpeedCalculator()
        val first = snapshotAt(DamSquareFrames.valid(), packets = 1)
        assertEquals("—", calc.update(first, nowMs = 1_000L))
        val jumped = DamSquareFrames.valid(lat = 52.47310f, lon = 4.89250f)
        val second = snapshotAt(jumped, packets = 2)
        assertEquals("—", calc.update(second, nowMs = 1_400L))
        calc.reset()
        val a = snapshotAt(DamSquareFrames.valid(), packets = 1)
        calc.update(a, nowMs = 2_000L)
        val nearby = DamSquareFrames.valid(lat = 52.37320f, lon = 4.89250f)
        val label = calc.update(snapshotAt(nearby, packets = 2), nowMs = 2_400L)
        assertTrue(label == "—" || label.endsWith("km/h"))
        assertFalse(label.contains("52.373"))
        assertFalse(label.contains("4.892"))
    }

    private fun snapshotAt(frame: ByteArray, packets: Int): Udp6800LiveSnapshot {
        val decoded = (XiroTelemetryDecoder.decode(frame) as DecodeResult.Ok).frame
        return Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            validPackets = packets,
            lastFrame = decoded,
            lastHex = DamSquareFrames.hex(frame),
            ageMs = 0L,
        )
    }
}
