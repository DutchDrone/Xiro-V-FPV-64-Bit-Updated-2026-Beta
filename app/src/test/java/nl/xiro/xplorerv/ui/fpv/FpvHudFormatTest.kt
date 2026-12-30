package nl.xiro.xplorerv.ui.fpv

import nl.xiro.xplorerv.telemetry.DecodeResult
import nl.xiro.xplorerv.telemetry.EndpointStats
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FpvHudFormatTest {
    @Test
    fun flightSlotsStayUnknownDashes() {
        val slots = FpvHudFormat.flightSlots()
        assertEquals(listOf("D", "GPS", "HDG"), slots.map { it.first })
        assertTrue(slots.all { it.second == "—" })
        assertEquals("—", FpvHudFormat.compactHz(null))
        assertEquals("—", FpvHudFormat.compactBattery(null))
        assertEquals("720p·30", FpvHudFormat.compactRes(1280, 720, 30f))
        assertEquals("7,13 GB (6,64 GiB)", FpvHudFormat.compactSd(7131168768))
        assertTrue(FpvHudFormat.FLIGHT_WAIT_NOTICE.contains("blijven —"))
        assertEquals("UDP 6800 —", FpvHudFormat.udp6800Pill(null))
        assertEquals("Home —", FpvHudFormat.homeLine(null, privacyMaskGps = false))
        assertEquals("Home —", FpvHudFormat.homeLine(null))
        assertEquals("FC UTC —", FpvHudFormat.utcLine(null))
        assertEquals("—", FpvHudFormat.compactGps(null))
    }

    @Test
    fun defaultMaskedGpsHidesRawCoordinatesOnTheStream() {
        val live = liveDamSquare()
        val masked = FpvHudFormat.compactGps(live)
        assertEquals(FpvHudFormat.MASKED_GPS, masked)
        assertFalse(masked.any { it.isDigit() })
        assertFalse(masked.contains("52"))
        assertFalse(masked.contains("4.89"))
        val slots = FpvHudFormat.flightSlots(live)
        assertEquals(FpvHudFormat.MASKED_GPS, slots.first { it.first == "GPS" }.second)
        assertTrue(slots.first { it.first == "D" }.second.endsWith(" m"))
        assertFalse(slots.first { it.first == "D" }.second.any { it == '.' })
        val revealed = FpvHudFormat.compactGps(live, privacyMaskGps = false)
        assertTrue(revealed.contains("52.373"))
        assertTrue(revealed.contains("4.89"))
        val maskedHome = FpvHudFormat.homeLine(live)
        assertTrue(maskedHome.contains(FpvHudFormat.MASKED_GPS))
        assertFalse(maskedHome.contains("52.372"))
        assertFalse(maskedHome.contains("4.899"))
        assertTrue(maskedHome.contains(" m"))
        val revealedHome = FpvHudFormat.homeLine(live, privacyMaskGps = false)
        assertTrue(revealedHome.contains("52.37280"))
        assertTrue(revealedHome.contains("4.89960"))
    }

    @Test
    fun cameraSurfaceHintHidesWhenLiveAndExplainsUnreachableCamera() {
        assertEquals(null, FpvHudFormat.cameraSurfaceHint("Live", null, videoReady = true))
        assertEquals(null, FpvHudFormat.cameraSurfaceHint("Live", null, videoReady = false))
        assertEquals(
            "Camera niet bereikbaar — check wifi-LED op zender",
            FpvHudFormat.cameraSurfaceHint("Fout", "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ENETUNREACH", false),
        )
        assertEquals(
            "Camera niet bereikbaar — check wifi-LED op zender",
            FpvHudFormat.cameraSurfaceHint("Idle / niet verbonden", "timeout", false),
        )
        assertEquals("Opnieuw verbinden…", FpvHudFormat.cameraSurfaceHint("Bufferen…", null, false))
    }

    @Test
    fun batteryWarningColorsAndHomeArrowStayHonest() {
        assertEquals(0xFFF4F7FA, FpvHudFormat.batteryWarningArgb(44))
        assertEquals(0xFFFFC107, FpvHudFormat.batteryWarningArgb(29))
        assertEquals(0xFFFFC107, FpvHudFormat.batteryWarningArgb(20))
        assertEquals(0xFFFF5A6A, FpvHudFormat.batteryWarningArgb(19))
        val live = liveDamSquare()
        val relative = FpvHudFormat.homeRelativeBearingDeg(live)
        assertTrue(relative != null)
        assertTrue(relative!! in 0f..360f)
        assertEquals(null, FpvHudFormat.homeRelativeBearingDeg(null))
        assertTrue(FpvHudFormat.cameraOnline(true, "Fout", null))
        assertFalse(FpvHudFormat.cameraOnline(false, "Fout", null))
    }

    @Test
    fun camRegIsNeverLabeledAsFlightBatteryPercent() {
        assertEquals("Cam-reg: 1 (med)", FpvHudFormat.camRegLabel(1))
        assertEquals("Cam-reg: —", FpvHudFormat.camRegLabel(null))
        assertFalse(FpvHudFormat.camRegLabel(1).contains("%"))
        assertFalse(FpvHudFormat.camRegLabel(1).contains("accu", ignoreCase = true))
    }

    @Test
    fun clockWarningDetects1969And1970() {
        assertTrue(FpvHudFormat.clockUnsynced("Date: Wed, Dec 31 1969 23:59:59 GMT"))
        assertTrue(FpvHudFormat.clockUnsynced("1970/01/01"))
        assertFalse(FpvHudFormat.clockUnsynced("2026/12/25"))
        assertFalse(FpvHudFormat.clockUnsynced(null))
    }

    @Test
    fun capturePillShowsPerPortByteCounts() {
        val endpoints = listOf(
            EndpointStats("192.168.2.254:6666", "a", "tcp", "verbonden", 1, 12, 12, null, emptyList()),
            EndpointStats("192.168.2.254:6662", "b", "tcp", "verbonden", 0, 0, null, null, emptyList()),
        )
        assertEquals(
            "6666: 12 B · 6662: 0 B · 6660: 0 B",
            FpvHudFormat.capturePill(endpoints, "192.168.2.254"),
        )
    }

    @Test
    fun videoLineNeverHardcodesResolution() {
        val unknown = FpvHudFormat.videoLine("Live", null, null, null, null, null)
        assertTrue(unknown.contains("—"))
        assertFalse(unknown.contains("1920"))
        assertFalse(unknown.contains("1280"))
        val live = FpvHudFormat.videoLine("Live", 1280, 720, 30f, "avc1.4D001F", 23)
        assertTrue(live.contains("1280x720"))
        assertTrue(live.contains("30.0 fps"))
        assertTrue(live.contains("avc1.4D001F"))
        assertTrue(live.contains("23 ms"))
    }

    private fun liveDamSquare(): Udp6800LiveSnapshot {
        val raw = "0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f"
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val decoded = XiroTelemetryDecoder.decode(raw)
        assertTrue(decoded is DecodeResult.Ok)
        return Udp6800LiveSnapshot(
            listening = true,
            stale = false,
            hz = 5.0,
            validPackets = 8,
            lastFrame = (decoded as DecodeResult.Ok).frame,
        )
    }
}
