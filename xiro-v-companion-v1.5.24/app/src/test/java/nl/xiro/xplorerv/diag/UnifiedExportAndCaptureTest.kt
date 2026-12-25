package nl.xiro.xplorerv.diag

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.DamSquareFrames
import nl.xiro.xplorerv.telemetry.DecodeResult
import nl.xiro.xplorerv.telemetry.EndpointStats
import nl.xiro.xplorerv.telemetry.PassiveTelemetryListener
import nl.xiro.xplorerv.telemetry.TcpTarget
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class UnifiedExportAndCaptureTest {
    @Test
    fun redactedExportKeepsSixSectionsAndNeverLeaksGpsOrWifiIds() {
        val frame = DamSquareFrames.valid()
        val decoded = (XiroTelemetryDecoder.decode(frame) as DecodeResult.Ok).frame
        val hugeEvents = buildString {
            repeat(400) { i ->
                appendLine("http info STREAM CMD_2014 str=563 seq=$i ssid=XIRO-SECRET bssid=aa:bb:cc:dd:ee:ff")
            }
        }
        val jsonl = buildString {
            repeat(30) {
                appendLine(
                    """{"hex":"${DamSquareFrames.hex(frame)}","latitude":52.37310,"longitude":4.89250,"homeLatitude":52.37280,"homeLongitude":4.89960}""",
                )
            }
        }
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
                rtspTransport = "UDP",
                videoWidth = 1280,
                videoHeight = 720,
                fps = 30f,
                kbps = 4500,
                sdpAsKbps = 2000,
                cmd3002 = "<Cmd>3002</Cmd><Cmd>2014</Cmd>",
                cmd3014 = "<Cmd>3014</Cmd><Status>6</Status>",
                liveSize2010 = "0",
                liveBitrate2014 = "563",
                sdFree = "7131168768",
                cameraWrites = "cmd=2014 requested=563",
                linkEvents = hugeEvents,
                udp = Udp6800LiveSnapshot(
                    listening = true,
                    validPackets = 30,
                    hz = 5.0,
                    lastFrame = decoded,
                    lastHex = DamSquareFrames.hex(frame),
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
        listOf(
            UnifiedLogExport.SECTION_APP,
            UnifiedLogExport.SECTION_WIFI,
            UnifiedLogExport.SECTION_CAMERA,
            UnifiedLogExport.SECTION_LINK,
            UnifiedLogExport.SECTION_UDP,
            UnifiedLogExport.SECTION_TCP,
        ).forEach { section -> assertTrue(section, report.contains(section)) }
        assertTrue(report.contains("gpsRedacted=true"))
        assertTrue(report.contains("gps=redacted"))
        assertTrue(report.contains("b[3..18]=00"))
        assertTrue(report.contains("passiveTxZero=true"))
        assertTrue(report.contains("tcpApplicationBytesSent=0"))
        assertFalse(report.contains("52.373"))
        assertFalse(report.contains("4.892"))
        assertFalse(report.contains("52.372"))
        assertFalse(report.contains("4.899"))
        assertFalse(report.contains("XIRO-SECRET"))
        assertFalse(report.contains("aa:bb:cc:dd:ee:ff"))
        assertTrue(report.contains("wifi-id=redacted") || report.contains("bssid-redacted"))
        val hex = report.lineSequence().first { it.startsWith("lastHex=") }.removePrefix("lastHex=")
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }
        assertTrue((3..18).all { bytes[it] == 0.toByte() })
        assertTrue(report.lines().count { it.contains("recent frames:") || it.startsWith("{") } >= 1)
        val recent = report.substringAfter("recent frames:").lineSequence().filter { it.startsWith("{") }.toList()
        assertTrue(recent.size <= 12)
    }

    @Test
    fun unredactedExportStillOmitsWifiIdsAndPassiveTxStaysZero() {
        val report = UnifiedLogExport.render(
            UnifiedLogInput(
                versionName = "1.5.22",
                versionCode = 28,
                packageName = "nl.xiro.xplorerv",
                deviceManufacturer = "x",
                deviceModel = "y",
                sdkInt = 34,
                settings = AppSettings.defaults().copy(gpsRedacted = false),
                wifiDbm = null,
                wifiMbps = null,
                wifiChannel = null,
                wifiFrequencyMhz = null,
                wifiLockAcquired = false,
                wifiBound = false,
                bindState = "NONE",
                rtspTransport = "TCP",
                videoWidth = null,
                videoHeight = null,
                fps = null,
                kbps = null,
                sdpAsKbps = null,
                cmd3002 = "ssid=SHOULD-NOT-MATTER",
                cmd3014 = "—",
                liveSize2010 = "—",
                liveBitrate2014 = "—",
                sdFree = "—",
                cameraWrites = "",
                linkEvents = "bssid=11:22:33:44:55:66",
                udp = Udp6800LiveSnapshot(),
                tcpStats = emptyList(),
                tcpBytesSent = 0,
                udpBytesSent = 0,
            ),
            gpsRedacted = false,
        )
        assertTrue(report.contains("gpsRedacted=false"))
        assertFalse(report.contains("11:22:33:44:55:66"))
        assertTrue(report.contains("tcp:6660"))
        assertTrue(report.contains("passiveTxZero=true"))
        assertEquals("— dBm", nl.xiro.xplorerv.net.WifiRadarFormat.dbm(null))
    }

    @Test
    fun passiveCaptureStartStopSendsZeroBytesAndCanRestart() {
        val server = ServerSocket()
        server.reuseAddress = true
        server.bind(InetSocketAddress("127.0.0.1", 0))
        val port = server.localPort
        val acceptor = thread(isDaemon = true, name = "capture-mock") {
            server.soTimeout = 5000
            repeat(2) {
                try {
                    val client = server.accept()
                    client.soTimeout = 400
                    val buf = ByteArray(256)
                    try {
                        client.getInputStream().read(buf)
                    } catch (_: Exception) {
                    }
                    val frame = ByteArray(98) { i -> if (i == 0) 0x53 else 0x11 }
                    client.getOutputStream().write(frame)
                    client.getOutputStream().flush()
                    Thread.sleep(200)
                    client.close()
                } catch (_: Exception) {
                }
            }
        }
        val listener = PassiveTelemetryListener(connectTimeoutMs = 1500)
        listener.start(listOf(TcpTarget("127.0.0.1", port, "fc")), emptyList())
        waitForPacket(listener, "127.0.0.1:$port")
        assertEquals(0, listener.applicationBytesSent.get())
        listener.stop()
        listener.start(listOf(TcpTarget("127.0.0.1", port, "fc")), emptyList())
        waitForPacket(listener, "127.0.0.1:$port")
        assertEquals(0, listener.applicationBytesSent.get())
        listener.stop()
        acceptor.join(2000)
        server.close()
        assertEquals(0, listener.applicationBytesSent.get())
    }

    private fun waitForPacket(listener: PassiveTelemetryListener, endpoint: String) {
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline) {
            val stats = listener.snapshot().firstOrNull { it.endpoint == endpoint }
            if (stats != null && stats.packets >= 1) return
            Thread.sleep(40)
        }
    }
}
