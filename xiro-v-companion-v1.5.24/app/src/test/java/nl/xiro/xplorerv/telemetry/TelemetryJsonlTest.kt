package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryJsonlTest {
    @Test
    fun packetLineMatchesProbeTelemetryKeys() {
        val packet = TelemetryPacket(
            ts = "2026-12-25T08:00:00.000+00:00",
            t = 1.25,
            proto = "tcp",
            endpoint = "127.0.0.1:6666",
            dir = "device->host",
            src = "127.0.0.1",
            sport = 6666,
            dst = "127.0.0.1",
            dport = 54321,
            data = byteArrayOf(0x53, 0x59, 0x4e),
        )
        val line = TelemetryJsonl.packetLine(packet)
        assertTrue(line.startsWith("{"))
        assertTrue(line.contains("\"ts\":\"2026-12-25T08:00:00.000+00:00\""))
        assertTrue(line.contains("\"t\":1.25"))
        assertTrue(line.contains("\"proto\":\"tcp\""))
        assertTrue(line.contains("\"endpoint\":\"127.0.0.1:6666\""))
        assertTrue(line.contains("\"dir\":\"device->host\""))
        assertTrue(line.contains("\"src\":\"127.0.0.1\""))
        assertTrue(line.contains("\"sport\":6666"))
        assertTrue(line.contains("\"dst\":\"127.0.0.1\""))
        assertTrue(line.contains("\"dport\":54321"))
        assertTrue(line.contains("\"len\":3"))
        assertTrue(line.contains("\"hex\":\"53594e\""))
    }

    @Test
    fun frameHintsFlag98And99ByteFrames() {
        val frame98 = ByteArray(98) { 1 }
        val hints98 = TelemetryJsonl.frameHints(frame98)
        assertTrue(hints98.any { it.contains("lengte 98") })

        val frame99 = ByteArray(99) { 2 }
        val hints99 = TelemetryJsonl.frameHints(frame99)
        assertTrue(hints99.any { it.contains("lengte 99") })
        assertTrue(hints99.any { it.contains("hypothese") || it.contains("HJ") })
    }

    @Test
    fun hexPreviewTruncatesLongPayloads() {
        val data = ByteArray(40) { it.toByte() }
        val preview = TelemetryJsonl.hexPreview(data, 8)
        assertEquals("0001020304050607...", preview)
    }
}
