package nl.xiro.xplorerv.diag

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.EndpointStats
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedLogExportTest {
    @Test
    fun unifiedExportContainsAllSectionsAndRedactsGpsBytesWhenEnabled() {
        val frame = hex("0a6201137e5142c58f9c400000803f0000803fe0804840051a0c190a0003ff969d9695959998c10000bcff059500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d00001e460000000000feff09027b")
        putLeFloat(frame, 3, 52.37310f)
        putLeFloat(frame, 7, 4.89250f)
        putLeFloat(frame, 11, 4.89960f)
        putLeFloat(frame, 15, 52.37280f)
        frame[97] = XiroTelemetryDecoder.checksum(frame).toByte()
        val hex = frame.joinToString("") { "%02x".format(it) }
        val jsonl = """{"hex":"$hex","latitude":52.37310,"longitude":4.89250,"homeLatitude":52.37280,"homeLongitude":4.89960}"""
        val decoded = (XiroTelemetryDecoder.decode(frame) as nl.xiro.xplorerv.telemetry.DecodeResult.Ok).frame
        val report = UnifiedLogExport.render(
            UnifiedLogInput(
                generatedAtMs = 1_735_171_200_000L,
                versionName = "1.5.22",
                versionCode = 28,
                packageName = "nl.xiro.xplorerv",
                deviceManufacturer = "Robolectric",
                deviceModel = "test",
                sdkInt = 34,
                settings = AppSettings.defaults(),
                wifiDbm = -58,
                wifiMbps = 72,
                wifiChannel = 6,
                wifiFrequencyMhz = 2437,
                wifiLockAcquired = true,
                wifiBound = true,
                bindState = "CONFIRMED",
                rtspTransport = "TCP",
                videoWidth = 1280,
                videoHeight = 720,
                fps = 30f,
                kbps = 4500,
                sdpAsKbps = 2000,
                cmd3002 = "<Cmd>3002</Cmd>",
                cmd3014 = "<Cmd>3014</Cmd>",
                liveSize2010 = "0",
                liveBitrate2014 = "563",
                sdFree = "7131168768",
                cameraWrites = "cmd=2014 requested=563",
                linkEvents = "http info: STREAM CMD_2014 str=563",
                udp = Udp6800LiveSnapshot(
                    listening = true,
                    validPackets = 4,
                    hz = 5.0,
                    lastFrame = decoded,
                    lastHex = hex,
                    jsonl = jsonl,
                    bytesSent = 0,
                ),
                tcpStats = listOf(
                    EndpointStats("192.168.2.254:6666", "fc", "tcp", "open", 3, 120, 40, null, emptyList()),
                    EndpointStats("192.168.2.254:6662", "fc", "tcp", "open", 2, 80, 40, null, emptyList()),
                    EndpointStats("192.168.2.254:6660", "fc", "tcp", "open", 1, 40, 40, null, emptyList()),
                ),
                tcpBytesSent = 0,
                udpBytesSent = 0,
            ),
            gpsRedacted = true,
        )
        assertTrue(report.contains(UnifiedLogExport.SECTION_APP))
        assertTrue(report.contains(UnifiedLogExport.SECTION_WIFI))
        assertTrue(report.contains(UnifiedLogExport.SECTION_CAMERA))
        assertTrue(report.contains(UnifiedLogExport.SECTION_LINK))
        assertTrue(report.contains(UnifiedLogExport.SECTION_UDP))
        assertTrue(report.contains(UnifiedLogExport.SECTION_TCP))
        assertTrue(report.contains("rtspTransportMode=auto"))
        assertTrue(report.contains("wifiLowLatencyLock=true"))
        assertTrue(report.contains("liveCatchUp=off"))
        assertFalse(report.contains("liveEdgeCatchUpMs="))
        assertTrue(report.contains("photoAutoModeSwitch=false"))
        assertTrue(report.contains("gpsRedacted=true"))
        assertTrue(report.contains("−58 dBm"))
        assertTrue(report.contains("ch 6"))
        assertTrue(report.contains("cmd=3002"))
        assertTrue(report.contains("cmd=3014"))
        assertTrue(report.contains("cmd=2010"))
        assertTrue(report.contains("cmd=2014"))
        assertTrue(report.contains("tcp:6660"))
        assertTrue(report.contains("tcp:6662"))
        assertTrue(report.contains("tcp:6666"))
        assertTrue(report.contains("tcpApplicationBytesSent=0"))
        assertTrue(report.contains("passiveTxZero=true"))
        assertTrue(report.contains("gps=redacted"))
        assertTrue(report.contains("b[3..18]=00"))
        assertFalse(report.contains("52.373"))
        assertFalse(report.contains("4.892"))
        assertFalse(report.contains("4.899"))
        assertFalse(report.contains("52.372"))
        val redactedHex = report.lineSequence().first { it.startsWith("lastHex=") }.removePrefix("lastHex=")
        val redactedBytes = redactedHex.chunked(2).map { it.toInt(16).toByte() }
        assertTrue((3..18).all { redactedBytes[it] == 0.toByte() })
        assertFalse(report.contains("SSID", ignoreCase = true) && report.contains("XIRO"))
        assertFalse(report.contains("bssid=", ignoreCase = true))
    }

    private fun hex(value: String): ByteArray =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun putLeFloat(frame: ByteArray, offset: Int, value: Float) {
        val bits = java.lang.Float.floatToIntBits(value)
        frame[offset] = (bits and 0xFF).toByte()
        frame[offset + 1] = ((bits shr 8) and 0xFF).toByte()
        frame[offset + 2] = ((bits shr 16) and 0xFF).toByte()
        frame[offset + 3] = ((bits shr 24) and 0xFF).toByte()
    }
}
