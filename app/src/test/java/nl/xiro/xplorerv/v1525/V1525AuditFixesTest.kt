package nl.xiro.xplorerv.v1525

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.data.SettingsValidator
import nl.xiro.xplorerv.diag.DiagnosticLog
import nl.xiro.xplorerv.diag.DiagnosticPlan
import nl.xiro.xplorerv.gps.AesGcmGpsCrypto
import nl.xiro.xplorerv.gps.EncryptedGpsStore
import nl.xiro.xplorerv.gps.GpsBlobFormat
import nl.xiro.xplorerv.gps.LastKnownFix
import nl.xiro.xplorerv.media.DownloadResume
import nl.xiro.xplorerv.media.HttpRange
import nl.xiro.xplorerv.media.SdFiles
import nl.xiro.xplorerv.net.DroneHttpClient
import nl.xiro.xplorerv.net.DroneNetworkPolicy
import nl.xiro.xplorerv.net.NetworkBindState
import nl.xiro.xplorerv.net.NetworkLinkView
import nl.xiro.xplorerv.net.NovatekClient
import nl.xiro.xplorerv.net.NovatekFileListParser
import nl.xiro.xplorerv.net.NovatekUrlBuilder
import nl.xiro.xplorerv.net.PortProbes
import nl.xiro.xplorerv.net.RtspTransportStatus
import nl.xiro.xplorerv.net.SdFormat
import nl.xiro.xplorerv.net.SharedHttpPool
import nl.xiro.xplorerv.telemetry.Udp6800LiveListener
import nl.xiro.xplorerv.telemetry.Udp6800SenderPolicy
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.net.SocketFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1525AuditFixesTest {
    @Test
    fun sanitizeFallsBackWhenCameraFcOrRepeaterIpIsInvalid() {
        val sanitized = SettingsValidator.sanitize(
            AppSettings(
                cameraIp = "not-an-ip",
                flightControllerIp = "999.1.1.1",
                repeaterIp = "192.168.1",
            ),
        )
        assertEquals(AppSettings.Defaults.CAMERA_IP, sanitized.cameraIp)
        assertEquals(AppSettings.Defaults.FLIGHT_CONTROLLER_IP, sanitized.flightControllerIp)
        assertEquals(AppSettings.Defaults.REPEATER_IP, sanitized.repeaterIp)
        val kept = SettingsValidator.sanitize(
            AppSettings(cameraIp = " 192.168.1.254 ", flightControllerIp = "192.168.2.254", repeaterIp = "192.168.1.3"),
        )
        assertEquals("192.168.1.254", kept.cameraIp)
        assertEquals("192.168.2.254", kept.flightControllerIp)
        assertEquals("192.168.1.3", kept.repeaterIp)
    }

    @Test
    fun httpReadsAreCappedBeforeDecode() {
        val small = "ok".toResponseBody("text/plain".toMediaType())
        assertEquals("ok", DroneHttpClient.readLimitedText(small, 16))
        val huge = ByteArray(64) { 'A'.code.toByte() }.toResponseBody("application/octet-stream".toMediaType())
        try {
            DroneHttpClient.readLimitedBytes(huge, 16)
            fail("oversized body must fail before decode")
        } catch (e: Exception) {
            assertTrue(e.message!!.contains("exceeds"))
        }
        assertEquals(4 * 1024 * 1024, DroneHttpClient.MAX_HTTP_BYTES)
    }

    @Test
    fun fileListParserRequiresListRootAndRejectsNestingEmptyAndOverflow() {
        val missing = NovatekFileListParser.parse(ByteArrayInputStream("<ALLFile></ALLFile>".toByteArray()))
        assertFalse(missing.wellFormed)
        assertEquals("missing LIST root", missing.error)

        val nestedList = NovatekFileListParser.parse(
            ByteArrayInputStream("<LIST><LIST></LIST></LIST>".toByteArray()),
        )
        assertFalse(nestedList.wellFormed)
        assertEquals("nested LIST", nestedList.error)

        val nestedFile = NovatekFileListParser.parse(
            ByteArrayInputStream("<LIST><File><File><NAME>A.MOV</NAME></File></File></LIST>".toByteArray()),
        )
        assertFalse(nestedFile.wellFormed)
        assertEquals("nested File", nestedFile.error)

        val unclosed = NovatekFileListParser.parse(
            ByteArrayInputStream("<LIST><File><NAME>A.MOV</NAME>".toByteArray()),
        )
        assertFalse(unclosed.wellFormed)
        assertEquals("truncated LIST", unclosed.error)

        val emptyFile = NovatekFileListParser.parse(
            ByteArrayInputStream("<LIST><File></File><File><NAME>KEEP.MOV</NAME></File></LIST>".toByteArray()),
        )
        assertTrue(emptyFile.wellFormed)
        assertEquals(1, emptyFile.files.size)
        assertEquals("KEEP.MOV", emptyFile.files.single().name)

        val overflow = buildString {
            append("<LIST>")
            repeat(10_001) { i ->
                append("<File><NAME>F$i.MOV</NAME></File>")
            }
            append("</LIST>")
        }
        val capped = NovatekFileListParser.parse(ByteArrayInputStream(overflow.toByteArray()))
        assertFalse(capped.wellFormed)
        assertEquals("LIST exceeded 10000 files", capped.error)

        val hugeXml = buildString {
            append("<LIST><File><NAME>")
            append("A".repeat(NovatekFileListParser.MAX_XML_BYTES + 8))
            append("</NAME></File></LIST>")
        }
        val tooBig = NovatekFileListParser.parse(ByteArrayInputStream(hugeXml.toByteArray()))
        assertFalse(tooBig.wellFormed)
        assertTrue(tooBig.error!!.contains("exceeds") || tooBig.error!!.contains("XML"))

        val longName = "N".repeat(NovatekFileListParser.MAX_TAG_CHARS + 40)
        val longField = NovatekFileListParser.parse(
            ByteArrayInputStream("<LIST><File><NAME>$longName</NAME></File></LIST>".toByteArray()),
        )
        assertTrue(longField.wellFormed)
        assertEquals(NovatekFileListParser.MAX_TAG_CHARS, longField.files.single().name!!.length)
    }

    @Test
    fun udpFreshnessIgnoresCorruptPacketsAndUnrelatedSenders() {
        val port = freeUdpPort()
        val clock = FakeMonotonicClock(80_000L)
        val previous = Clocks.monotonic
        Clocks.monotonic = clock
        val listener = Udp6800LiveListener(loopbackBinder(), port)
        try {
            listener.start()
            waitUntil(2_000) { listener.snapshot().listening }
            val frame = validFrame()
            send("127.0.0.1", port, frame)
            waitUntil(2_000) { listener.snapshot().validFrames >= 1 }
            val live = listener.snapshot()
            assertTrue(live.validFrames >= 1)
            assertEquals(live.validFrames, live.validPackets)
            assertTrue(live.receivedPackets >= 1)
            assertFalse(live.stale)
            val validAt = live.lastValidFrameAt
            assertTrue(validAt > 0L)

            val corrupt = frame.copyOf()
            corrupt[97] = (corrupt[97].toInt() xor 0x5A).toByte()
            send("127.0.0.1", port, corrupt)
            waitUntil(2_000) { listener.snapshot().invalidFrames >= 1 }
            val afterCorrupt = listener.snapshot()
            assertEquals(validAt, afterCorrupt.lastValidFrameAt)
            assertTrue(afterCorrupt.lastPacketReceivedAt >= afterCorrupt.lastValidFrameAt)
            assertTrue(afterCorrupt.invalidFrames >= 1)
            assertTrue(afterCorrupt.receivedPackets > afterCorrupt.validFrames)

            clock.advance(1_501L)
            send("127.0.0.1", port, corrupt)
            waitUntil(2_000) { listener.snapshot().invalidFrames >= 2 }
            val stale = listener.snapshot()
            assertTrue(stale.stale)
            assertTrue((stale.ageMs ?: 0L) > 1_500L)
            assertEquals(0, listener.applicationBytesSent.get())
        } finally {
            listener.stop()
            Clocks.monotonic = previous
        }
    }

    @Test
    fun udpSenderPolicyAllowsDroneSlash24AndLoopbackOnly() {
        assertTrue(Udp6800SenderPolicy.isAllowed("127.0.0.1", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
        assertTrue(Udp6800SenderPolicy.isAllowed("192.168.2.254", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
        assertTrue(Udp6800SenderPolicy.isAllowed("192.168.1.20", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
        assertFalse(Udp6800SenderPolicy.isAllowed("8.8.8.8", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
        assertFalse(Udp6800SenderPolicy.isAllowed("10.0.0.8", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
    }

    @Test
    fun udpListenerMarksInactiveOnBindFailureAndRecovers() {
        val port = freeUdpPort()
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val binder = object : nl.xiro.xplorerv.telemetry.SocketBinder {
            override fun bindTcp(socket: java.net.Socket) {}
            override fun bindUdp(socket: DatagramSocket) {
                if (attempts.incrementAndGet() == 1) {
                    throw java.io.IOException("bind blocked")
                }
            }
            override fun lookup(host: String) = InetAddress.getByName(host)
        }
        val listener = Udp6800LiveListener(binder, port)
        try {
            listener.start()
            waitUntil(2_500) {
                val snap = listener.snapshot()
                !snap.listening && snap.status.startsWith("fout")
            }
            val failed = listener.snapshot()
            assertFalse(failed.listening)
            assertTrue(failed.status.startsWith("fout"))
            assertTrue(listener.isRunning())
            waitUntil(6_000) { listener.snapshot().listening }
            assertTrue(listener.snapshot().listening)
            assertTrue(attempts.get() >= 2)
        } finally {
            listener.stop()
        }
    }

    @Test
    fun defaultRouteNeverConfirmsDroneWifi() {
        val home = NetworkLinkView(
            networkId = "home",
            wifi = true,
            deviceIp = "10.0.0.8",
            prefixLength = 24,
            gateway = "10.0.0.1",
            routeDestinations = listOf("0.0.0.0/0", "::/0"),
        )
        assertFalse(DroneNetworkPolicy.confirms(home, "192.168.1.254", "192.168.2.254"))
        assertEquals(
            NetworkBindState.SEARCHING,
            DroneNetworkPolicy.decide(listOf(home), "192.168.1.254", "192.168.2.254").state,
        )
        val prefixZero = home.copy(deviceIp = "192.168.1.20", prefixLength = 0, routeDestinations = listOf("0.0.0.0/0"))
        assertFalse(DroneNetworkPolicy.confirms(prefixZero, "192.168.1.254", "192.168.2.254"))
        assertFalse(DroneNetworkPolicy.sameSubnet("192.168.1.20", "192.168.1.254", 0))
        assertTrue(DroneNetworkPolicy.isDefaultRoute("0.0.0.0/0"))
        assertTrue(DroneNetworkPolicy.isDefaultRoute("::/0"))
        val drone = NetworkLinkView(
            networkId = "drone",
            wifi = true,
            deviceIp = "192.168.1.20",
            prefixLength = 24,
            gateway = "192.168.1.1",
            routeDestinations = listOf("192.168.1.0/24", "0.0.0.0/0"),
        )
        assertFalse(DroneNetworkPolicy.confirms(drone, "192.168.1.254", "192.168.2.254"))
        assertTrue(DroneNetworkPolicy.confirms(drone, "192.168.1.254", "192.168.2.254", cameraReachable = true))
    }

    @Test
    fun diagnosticsNeverTransmitToFlightControllerPorts() {
        val settings = AppSettings.defaults().copy(probeTcp7088 = true, probeFourKRepeater = true)
        val udp = DiagnosticPlan.udpTargets(settings)
        assertFalse(udp.any { it.port in PortProbes.FC_NO_WRITE_PORTS })
        assertFalse(udp.any { it.port == 6800 || it.port == 7088 })
        assertTrue(PortProbes.forbidsApplicationWrite(6800))
        assertTrue(PortProbes.forbidsApplicationWrite(6660))
        assertTrue(PortProbes.forbidsApplicationWrite(6662))
        assertTrue(PortProbes.forbidsApplicationWrite(6666))
        assertTrue(PortProbes.forbidsApplicationWrite(7088))
        val probes = File("src/main/java/nl/xiro/xplorerv/net/PortProbes.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/nl/xiro/xplorerv/net/PortProbes.kt")
        val text = probes.readText()
        val guardAt = text.indexOf("forbidsApplicationWrite(port)")
        val sendAt = text.indexOf("socket.send")
        assertTrue(guardAt >= 0 && sendAt > guardAt)
        val full = (File("src/main/java/nl/xiro/xplorerv/diag/FullDroneTest.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/nl/xiro/xplorerv/diag/FullDroneTest.kt")).readText()
        assertTrue(full.contains("passiveUdpListen"))
        assertTrue(full.contains("0 applicatiebytes") || full.contains("0 application bytes"))
        val listener = File("src/main/java/nl/xiro/xplorerv/telemetry/Udp6800LiveListener.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/nl/xiro/xplorerv/telemetry/Udp6800LiveListener.kt")
        assertFalse(listener.readText().contains(".send("))
    }

    @Test
    fun gpsBlobUsesVersionedIvAndClearWinsOverInFlightSave() {
        val dir = createTempDir(prefix = "gps-v1525")
        val file = File(dir, EncryptedGpsStore.FILE_NAME)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = EncryptedGpsStore(file, AesGcmGpsCrypto({ key }))
        val fix = LastKnownFix(52.37310, 4.89250, 52.37310, 4.89250, 1_700_000_000_000L)
        store.save(fix)
        val blob = store.diskBytes()
        assertEquals(GpsBlobFormat.VERSION, blob[0])
        assertTrue(blob.size > 1 + AesGcmGpsCrypto.IV_BYTES)
        assertEquals(52.37310, store.reveal()!!.latitude, 0.000001)
        store.hide()

        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val crypto = object : nl.xiro.xplorerv.gps.GpsCrypto {
            private val inner = AesGcmGpsCrypto({ key })
            override fun encrypt(plain: ByteArray): ByteArray {
                started.countDown()
                release.await(2, TimeUnit.SECONDS)
                return inner.encrypt(plain)
            }
            override fun decrypt(blob: ByteArray): ByteArray = inner.decrypt(blob)
        }
        val raced = EncryptedGpsStore(File(dir, "race.bin"), crypto)
        val worker = Thread { raced.save(fix) }
        worker.start()
        assertTrue(started.await(2, TimeUnit.SECONDS))
        raced.clear()
        release.countDown()
        worker.join(2_000)
        assertFalse(raced.hasStoredFix())
        assertNull(raced.reveal())

        val failing = EncryptedGpsStore(
            File(dir, "fail.bin"),
            object : nl.xiro.xplorerv.gps.GpsCrypto {
                override fun encrypt(plain: ByteArray): ByteArray = error("keystore boom")
                override fun decrypt(blob: ByteArray): ByteArray = error("no")
            },
        )
        failing.save(fix)
        assertNotNull(failing.lastError)
        assertTrue(failing.lastError!!.contains("keystore boom"))
        assertNotNull(DiagnosticLog.lastError())
        dir.deleteRecursively()
    }

    @Test
    fun androidKeystoreEncryptDoesNotSupplyCallerIv() {
        val source = (File("src/main/java/nl/xiro/xplorerv/gps/EncryptedGpsStore.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/nl/xiro/xplorerv/gps/EncryptedGpsStore.kt")).readText()
        val encrypt = source.substringAfter("class AndroidKeystoreGpsCrypto")
            .substringAfter("override fun encrypt")
            .substringBefore("override fun decrypt")
        assertTrue(encrypt.contains("cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())"))
        assertFalse(encrypt.contains("GCMParameterSpec"))
        assertTrue(source.contains("cipher.iv"))
        assertTrue(source.contains("setRandomizedEncryptionRequired(true)"))
    }

    @Test
    fun rtspHudShowsFallbackAndUdpTimeoutInsteadOfClaimingUdp() {
        assertEquals(
            "Auto (UDP requested)",
            RtspTransportStatus.hudLabel(RtspTransport.AUTO, "UDP", false, true, 1_000L, 1_200L),
        )
        assertEquals(
            "TCP (fallback)",
            RtspTransportStatus.hudLabel(RtspTransport.AUTO, "TCP", true, true, 1_000L, 4_000L),
        )
        assertEquals(
            "TCP (fallback)",
            RtspTransportStatus.hudLabel(RtspTransport.AUTO, "UDP", true, false, 1_000L, 4_000L),
        )
        assertEquals(
            "UDP timeout",
            RtspTransportStatus.hudLabel(RtspTransport.UDP, "UDP", false, false, 1_000L, 4_000L),
        )
        assertEquals(
            "TCP",
            RtspTransportStatus.hudLabel(RtspTransport.UDP, "TCP", false, true, 1_000L, 1_200L),
        )
        assertEquals(
            "TCP",
            RtspTransportStatus.hudLabel(RtspTransport.TCP, "TCP", false, true, 1_000L, 1_200L),
        )
    }

    @Test
    fun resumeRequiresConfirmingValidatorsAnd416IsDistinct() {
        val stored = DownloadResume.Validators(etag = "\"abc\"", lastModified = "Wed, 01 Jan 2020 00:00:00 GMT")
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(100L, 206, "bytes 100-199/200", stored, null, null),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(
                100L,
                206,
                "bytes 100-199/200",
                DownloadResume.Validators(),
                null,
                null,
            ),
        )
        assertEquals(
            DownloadResume.Decision.APPEND,
            DownloadResume.decide(100L, 206, "bytes 100-199/200", stored, "\"abc\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.RANGE_NOT_SATISFIABLE,
            DownloadResume.decide(100L, 416, null, stored, "\"abc\"", stored.lastModified),
        )
        assertTrue(HttpRange.isRangeNotSatisfiable(416))
        assertEquals(
            DownloadResume.Decision.TRANSIENT,
            DownloadResume.decide(100L, 503, null, stored, "\"abc\"", stored.lastModified),
        )
        assertFalse(DownloadResume.sameValidator(null, null))
        assertFalse(DownloadResume.confirmsSameVersion(DownloadResume.Validators(), null, null))
    }

    @Test
    fun formatStatusRequiresCmd3010AndNeverFallsBack() {
        assertEquals(0, SdFormat.parseStatus("<Function><Cmd>3010</Cmd><Status>0</Status></Function>"))
        assertNull(SdFormat.parseStatus("<Function><Cmd>3014</Cmd><Status>0</Status></Function>"))
        assertNull(NovatekClient.formatStatus("<Function><Cmd>3002</Cmd><Status>0</Status></Function>"))
        assertFalse(NovatekClient.formatSucceeded("<Function><Cmd>3014</Cmd><Status>0</Status></Function>"))
        assertTrue(NovatekClient.formatSucceeded("<Function><Cmd>3010</Cmd><Status>0</Status></Function>"))
        val url = NovatekUrlBuilder.buildFormatSdUrl("192.168.1.254")
        assertTrue(url.contains("par=1"))
        assertFalse(url.contains("par=0"))
    }

    @Test
    fun cameraPathsRejectTraversalControlCharsAndSchemes() {
        assertFalse(SdFiles.isSafeCameraPath("A:\\DCIM\\..\\SECRET.MOV", "SECRET.MOV"))
        assertFalse(SdFiles.isSafeCameraToken("CLIP\u0000.MOV"))
        assertFalse(SdFiles.isSafeCameraToken("http://evil.example/CLIP.MOV"))
        assertEquals("", NovatekUrlBuilder.fileHttpUrl("192.168.1.254", "A:\\DCIM\\..\\x.MOV", "x.MOV"))
        assertEquals("", NovatekUrlBuilder.fileHttpUrl("192.168.1.254", "file:///etc/passwd", "passwd"))
        val encoded = NovatekUrlBuilder.fileHttpUrl(
            "192.168.1.254",
            "A:\\DCIM\\MOVIE\\CLIP 1.MOV",
            "CLIP 1.MOV",
        )
        assertEquals("http://192.168.1.254/DCIM/MOVIE/CLIP%201.MOV", encoded)
        assertTrue(SdFiles.isSafeCameraPath("A:\\DCIM\\MOVIE\\FILE0001.MOV", "FILE0001.MOV"))
    }

    @Test
    fun cleartextAllowlistAndRedirectsAreHardened() {
        val xml = (File("src/main/res/xml/network_security_config.xml").takeIf { it.exists() }
            ?: File("app/src/main/res/xml/network_security_config.xml")).readText()
        assertTrue(xml.contains("cleartextTrafficPermitted=\"false\""))
        assertTrue(xml.contains("192.168.1.1"))
        assertTrue(xml.contains("192.168.1.3"))
        assertTrue(xml.contains("192.168.1.254"))
        assertTrue(xml.contains("192.168.2.254"))
        assertTrue(xml.contains("127.0.0.1"))
        assertTrue(xml.contains("localhost"))
        assertFalse(xml.contains("base-config cleartextTrafficPermitted=\"true\""))
        val manifest = (File("src/main/AndroidManifest.xml").takeIf { it.exists() }
            ?: File("app/src/main/AndroidManifest.xml")).readText()
        assertTrue(manifest.contains("networkSecurityConfig"))
        assertFalse(manifest.contains("usesCleartextTraffic"))
        val pool = SharedHttpPool(
            socketFactory = { SocketFactory.getDefault() },
            lookup = { host -> listOf(InetAddress.getByName(host)) },
            epoch = { 1L },
        )
        val client = pool.client(1_000)
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
    }

    private fun loopbackBinder() = object : nl.xiro.xplorerv.telemetry.SocketBinder {
        override fun bindTcp(socket: java.net.Socket) {}
        override fun bindUdp(socket: DatagramSocket) {}
        override fun lookup(host: String) = InetAddress.getByName(host)
    }

    private fun freeUdpPort(): Int {
        val probe = DatagramSocket(null)
        probe.reuseAddress = true
        probe.bind(InetSocketAddress("127.0.0.1", 0))
        val port = probe.localPort
        probe.close()
        return port
    }

    private fun send(host: String, port: Int, payload: ByteArray) {
        DatagramSocket().use { sender ->
            sender.send(DatagramPacket(payload, payload.size, InetAddress.getByName(host), port))
        }
    }

    private fun waitUntil(timeoutMs: Long, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(20)
        }
    }

    private fun validFrame(): ByteArray =
        "0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f"
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
