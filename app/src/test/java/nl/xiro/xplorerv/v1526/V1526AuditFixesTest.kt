package nl.xiro.xplorerv.v1526

import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.SettingsValidator
import nl.xiro.xplorerv.data.StatusCopy
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.gps.AesGcmGpsCrypto
import nl.xiro.xplorerv.gps.EncryptedGpsStore
import nl.xiro.xplorerv.gps.GpsBlobFormat
import nl.xiro.xplorerv.gps.LastKnownFix
import nl.xiro.xplorerv.media.DownloadWifiLock
import nl.xiro.xplorerv.media.FileMediaSink
import nl.xiro.xplorerv.media.FlightWifiLock
import nl.xiro.xplorerv.media.SdDownloadEngine
import nl.xiro.xplorerv.media.SdDownloadRequest
import nl.xiro.xplorerv.media.SdDownloadStore
import nl.xiro.xplorerv.media.WifiLockFactory
import nl.xiro.xplorerv.media.WifiLockHandle
import nl.xiro.xplorerv.net.CleartextHosts
import nl.xiro.xplorerv.net.DroneHttpClient
import nl.xiro.xplorerv.net.DroneNetworkPolicy
import nl.xiro.xplorerv.net.NetworkBindState
import nl.xiro.xplorerv.net.NetworkLinkView
import nl.xiro.xplorerv.net.PortProbes
import nl.xiro.xplorerv.net.RtspTransportStatus
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.telemetry.Udp6800LiveListener
import nl.xiro.xplorerv.telemetry.Udp6800SenderPolicy
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.fpv.TextureAttachGate
import nl.xiro.xplorerv.vision.HitBoxRuntime
import nl.xiro.xplorerv.vision.HitBoxRuntimeKind
import nl.xiro.xplorerv.vision.HitBoxRuntimeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class V1526AuditFixesTest {
    @Test
    fun downloadWifiLockReleasesExactlyOnceAndIgnoresExtraRelease() {
        val held = AtomicInteger(0)
        val factory = WifiLockFactory {
            object : WifiLockHandle {
                override fun acquire() { held.incrementAndGet() }
                override fun release() { held.updateAndGet { (it - 1).coerceAtLeast(0) } }
                override fun isHeld(): Boolean = held.get() > 0
            }
        }
        val shared = FlightWifiLock(factory)
        shared.acquire()
        val download = DownloadWifiLock(shared)
        download.acquire()
        assertEquals(2, shared.heldCount())
        download.release()
        download.release()
        assertEquals(1, shared.heldCount())
        assertTrue(shared.isHeld())
        download.acquire()
        download.releaseIfHeld()
        assertEquals(1, shared.heldCount())
        val source = readMain("java/nl/xiro/xplorerv/ui/camera/CameraViewModel.kt")
        val downloadFn = source.substringAfter("fun download(").substringBefore("override fun onCleared")
        assertEquals(1, Regex("wifiLock\\.release\\(\\)").findAll(downloadFn).count())
        assertTrue(downloadFn.contains("flyWifiLockSync"))
        val cleared = source.substringAfter("override fun onCleared").substringBefore("fun formatSdCard")
        assertTrue(cleared.contains("releaseIfHeld"))
        assertFalse(cleared.contains("wifiLock.release()"))
    }

    @Test
    fun udpPauseResumeLeavesAtMostOneWorker() {
        val port = freeUdpPort()
        val listener = Udp6800LiveListener(loopbackBinder(), port)
        try {
            listener.start()
            waitUntil(2_000) { listener.snapshot().listening || listener.isRunning() }
            var maxWorkers = 0
            repeat(80) {
                listener.pause()
                listener.resume()
                val live = liveUdpWorkers()
                if (live > maxWorkers) maxWorkers = live
            }
            assertTrue("workers=$maxWorkers", maxWorkers <= 1)
            assertTrue(liveUdpWorkers() <= 1)
        } finally {
            listener.stop()
            waitUntil(2_000) { liveUdpWorkers() == 0 }
        }
    }

    @Test
    fun cleartextAllowlistCoversDefaultsPresetsAndSettingsRejectOthers() {
        val xml = readRes("xml/network_security_config.xml")
        CleartextHosts.DEFAULTS_AND_PRESETS.forEach { host ->
            assertTrue(host, xml.contains(">$host<"))
        }
        assertTrue(xml.contains("cleartextTrafficPermitted=\"false\""))
        assertFalse(xml.contains("base-config cleartextTrafficPermitted=\"true\""))
        assertTrue(CleartextHosts.isAllowed("192.168.1.1"))
        assertTrue(CleartextHosts.isAllowed("192.168.1.3"))
        assertTrue(CleartextHosts.isAllowed("192.168.2.10"))
        assertFalse(CleartextHosts.isAllowed("10.0.0.8"))
        val rejected = SettingsValidator.validate(
            cameraIp = "10.0.0.8",
            flightControllerIp = "192.168.2.254",
            repeaterIp = "192.168.1.3",
            rtspUrl = "rtsp://192.168.1.254:554/xxx.mov",
            timeoutRaw = "2000",
            dutch = false,
        )
        assertFalse(rejected.isValid)
        assertTrue(rejected.cameraIpError!!.contains("allowlist"))
        val accepted = SettingsValidator.validate(
            cameraIp = "192.168.1.1",
            flightControllerIp = "192.168.2.254",
            repeaterIp = "192.168.1.3",
            rtspUrl = "rtsp://192.168.1.1:554/xxx.mov",
            timeoutRaw = "2000",
        )
        assertTrue(accepted.isValid)
        val sanitized = SettingsValidator.sanitize(AppSettings(cameraIp = "8.8.8.8"))
        assertEquals(AppSettings.Defaults.CAMERA_IP, sanitized.cameraIp)
    }

    @Test
    fun http416FinishesWhenContentRangeTotalMatchesPartWithoutListSize() {
        val payload = ByteArray(4_096) { it.toByte() }
        val server = TinyFileServer(payload, force416WhenComplete = true)
        val env = DownloadEnv(server)
        try {
            env.store.partFile(env.key()).writeBytes(payload)
            val outcome = env.engine.download(
                request = env.request(expected = null),
                timeoutMs = 5_000,
                userCancelled = { false },
            )
            assertTrue(outcome.error ?: "ok", outcome.success)
            assertEquals(payload.size.toLong(), env.savedFile("CLIP.MOV").length())
        } finally {
            env.close()
        }
    }

    @Test
    fun unknownSizeNeverPublishesAndKeepsPart() {
        val payload = ByteArray(2_048) { 7 }
        val server = TinyFileServer(payload, omitLength = true)
        val env = DownloadEnv(server)
        try {
            val outcome = env.engine.download(
                request = env.request(expected = null),
                timeoutMs = 5_000,
                userCancelled = { false },
            )
            assertFalse(outcome.success)
            assertTrue(env.partExists())
            assertFalse(env.savedFile("CLIP.MOV").exists())
        } finally {
            env.close()
        }
    }

    @Test
    fun gpsRevealClearShareLockAndLegacyIvStartingWithVersionStillDecrypts() {
        val dir = createTempDir(prefix = "gps-v1526")
        val file = File(dir, EncryptedGpsStore.FILE_NAME)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val crypto = AesGcmGpsCrypto({ key })
        val store = EncryptedGpsStore(file, crypto)
        val fix = LastKnownFix(52.37310, 4.89250, 52.37280, 4.89960, 1_700_000_000_000L)
        store.save(fix)
        val workers = (1..8).map {
            thread {
                repeat(40) {
                    store.reveal()
                    store.clear()
                    store.save(fix)
                }
            }
        }
        workers.forEach { it.join() }
        store.clear()
        assertFalse(store.hasStoredFix())
        assertNull(store.reveal())

        val plain = EncryptedGpsStore.encode(fix)
        val iv = ByteArray(12) { if (it == 0) 1 else (it + 3).toByte() }
        val cipher = javax.crypto.Cipher.getInstance(AesGcmGpsCrypto.TRANSFORMATION)
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            key,
            javax.crypto.spec.GCMParameterSpec(AesGcmGpsCrypto.TAG_BITS, iv),
        )
        val legacy = iv + cipher.doFinal(plain)
        assertEquals(1, legacy[0].toInt())
        file.writeBytes(legacy)
        val revealed = store.reveal()
        assertNotNull(revealed)
        assertEquals(52.37310, revealed!!.latitude, 0.000001)
        assertTrue(GpsBlobFormat.unpackCandidates(legacy).size >= 2)
        dir.deleteRecursively()
    }

    @Test
    fun diagnosticsReuseLiveUdpSnapshotWithoutBinding() {
        val port = freeUdpPort()
        val listener = Udp6800LiveListener(loopbackBinder(), port)
        try {
            listener.start()
            waitUntil(2_000) { listener.isRunning() }
            val result = PortProbes.passiveUdpListen(200, listener)
            assertTrue(result.detail.contains("snapshot") || result.detail.contains("Snapshot") || result.detail.contains("hergebruikt") || result.detail.contains("reused"))
            assertEquals(0, listener.applicationBytesSent.get())
            val source = readMain("java/nl/xiro/xplorerv/diag/FullDroneTest.kt")
            assertTrue(source.contains("udp6800Listener"))
        } finally {
            listener.stop()
        }
    }

    @Test
    fun homeLanWithoutCameraDoesNotConfirm() {
        val home = NetworkLinkView(
            networkId = "home",
            wifi = true,
            deviceIp = "192.168.1.20",
            prefixLength = 24,
            gateway = "192.168.1.1",
            routeDestinations = listOf("192.168.1.0/24", "0.0.0.0/0"),
        )
        assertFalse(DroneNetworkPolicy.confirms(home, "192.168.1.254", "192.168.2.254"))
        assertEquals(
            NetworkBindState.CANDIDATE,
            DroneNetworkPolicy.decide(listOf(home), "192.168.1.254", "192.168.2.254").state,
        )
        val fcRoute = home.copy(routeDestinations = listOf("192.168.2.254/32"))
        assertFalse(DroneNetworkPolicy.confirms(fcRoute, "192.168.1.254", "192.168.2.254"))
        assertEquals(
            NetworkBindState.CANDIDATE,
            DroneNetworkPolicy.decide(
                listOf(fcRoute),
                "192.168.1.254",
                "192.168.2.254",
                nl.xiro.xplorerv.data.AppSettings.Defaults.REPEATER_IP,
            ).state,
        )
        val other = home.copy(networkId = "other", deviceIp = "10.0.0.8", gateway = "10.0.0.1")
        val picked = DroneNetworkPolicy.decide(
            listOf(other, home),
            "192.168.1.254",
            "192.168.2.254",
            cameraReachable = true,
            cameraReachableNetworkId = "home",
        )
        assertEquals(NetworkBindState.CONFIRMED, picked.state)
        assertEquals("home", picked.selectedId)
        assertFalse(
            DroneNetworkPolicy.confirms(
                other,
                "192.168.1.254",
                "192.168.2.254",
                cameraReachable = true,
                cameraReachableNetworkId = "home",
            ),
        )
    }

    @Test
    fun composeCollectsWifiAndAdaptiveBitrateWithLifecycle() {
        val main = readMain("java/nl/xiro/xplorerv/MainActivity.kt")
        assertTrue(main.contains("appViewModel.wifi.collectAsStateWithLifecycle()"))
        assertFalse(main.contains("wifi = appViewModel.wifi.value"))
        val fpv = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvScreen.kt")
        assertTrue(fpv.contains("AdaptiveStreamStore.snapshot.collectAsStateWithLifecycle()"))
        assertFalse(fpv.contains("AdaptiveStreamStore.snapshot.value.rung.bitrateKbps"))
        assertTrue(fpv.contains("textureAttachGate.shouldAttach"))
    }

    @Test
    fun rawFileListKeepsCappedXmlAndCaptureStreamHonoursCap() {
        val xml = "<LIST><File><NAME>A.MOV</NAME></File></LIST>"
        val stream = nl.xiro.xplorerv.net.CappedCaptureInputStream(xml.byteInputStream(), 8)
        stream.readBytes()
        assertEquals(8, stream.capturedText().length)
        assertEquals(64 * 1024, DroneHttpClient.RAW_LIST_CAP_BYTES)
        val client = readMain("java/nl/xiro/xplorerv/net/DroneHttpClient.kt")
        assertTrue(client.contains("CappedCaptureInputStream"))
        assertTrue(client.contains("RAW_LIST_CAP_BYTES"))
        assertFalse(client.contains("streaming parse files="))
    }

    @Test
    fun udpSnapshotIsReadOnlyAndMappedIpv4SendersAreAccepted() {
        val source = readMain("java/nl/xiro/xplorerv/telemetry/Udp6800LiveListener.kt")
        val snapshot = source.substringAfter("fun snapshot()").substringBefore("private fun recoverLoop")
        assertFalse(snapshot.contains("dropCount.incrementAndGet"))
        assertFalse(snapshot.contains("wasStale ="))
        assertTrue(Udp6800SenderPolicy.isAllowed("::ffff:192.168.1.254", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
        assertTrue(Udp6800SenderPolicy.isAllowed("::ffff:127.0.0.1", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
        assertFalse(Udp6800SenderPolicy.isAllowed("::ffff:8.8.8.8", "192.168.1.254", "192.168.2.254", "192.168.1.3"))
    }

    @Test
    fun rssiAgeStampsOnlyWhenValueChanges() {
        val source = readMain("java/nl/xiro/xplorerv/net/DroneNetworkManager.kt")
        assertTrue(source.contains("if (rssi != lastRssiDbm)"))
        assertFalse(source.contains("if (rssi != null) rssiUpdatedAtMs = Clocks.elapsedRealtime()"))
    }

    @Test
    fun rtspHudNeverClaimsConfirmedUdp() {
        assertEquals(
            "Auto (UDP requested)",
            RtspTransportStatus.hudLabel(RtspTransport.AUTO, "UDP", false, true, 1_000L, 1_200L),
        )
        assertEquals(
            "UDP (requested)",
            RtspTransportStatus.hudLabel(RtspTransport.UDP, "UDP", false, true, 1_000L, 1_200L),
        )
        assertEquals(
            "TCP (fallback)",
            RtspTransportStatus.hudLabel(RtspTransport.AUTO, "TCP", true, true, 1_000L, 4_000L),
        )
        assertFalse(
            RtspTransportStatus.hudLabel(RtspTransport.AUTO, "UDP", false, true, 1_000L, 1_200L) == "UDP",
        )
    }

    @Test
    fun bilingualUiCopyHasNoDutchInEnglishMode() {
        val previous = UiLanguage.dutch
        try {
            UiLanguage.dutch = false
            HitBoxRuntimeStore.reset()
            val english = listOf(
                HitBoxRuntime.chipLabel(HitBoxRuntimeKind.WAITING_VIDEO, dutch = false)!!,
                HitBoxRuntime.chipLabel(HitBoxRuntimeKind.LOADING_MODEL, dutch = false)!!,
                HitBoxRuntime.chipLabel(HitBoxRuntimeKind.ACTIVE_NO_FRAMES, dutch = false)!!,
                HitBoxRuntime.chipLabel(HitBoxRuntimeKind.ERROR, dutch = false)!!,
                HitBoxRuntime.previewLine(
                    nl.xiro.xplorerv.vision.HitBoxRuntimeSnapshot(kind = HitBoxRuntimeKind.OFF),
                    dutch = false,
                ),
                HitBoxRuntime.userMessage(IllegalStateException("x"), dutch = false),
                StatusCopy.display("verbinden…", dutch = false),
                StatusCopy.display("gepauzeerd", dutch = false),
                XiroTelemetryDecoder.maskedLocationLabel(dutch = false),
                "No crash log.",
            )
            val dutchWords = listOf(
                "Wacht", "laden", "Geen beeldframe", "Fout", "Uit", "kon niet",
                "crashlog", "verbinden", "Verborgen", "gepauzeerd", "downloadfout",
            )
            english.forEach { line ->
                dutchWords.forEach { word ->
                    assertFalse("$line contains $word", line.contains(word))
                }
            }
            assertEquals("HitBox · Wait", HitBoxRuntime.chipLabel(HitBoxRuntimeKind.WAITING_VIDEO, dutch = false))
            assertEquals("Hidden", XiroTelemetryDecoder.maskedLocationLabel(dutch = false))
            UiLanguage.dutch = true
            assertEquals("HitBox · Wacht", HitBoxRuntime.chipLabel(HitBoxRuntimeKind.WAITING_VIDEO, dutch = true))
            assertEquals("Verborgen", XiroTelemetryDecoder.maskedLocationLabel(dutch = true))
        } finally {
            UiLanguage.dutch = previous
            HitBoxRuntimeStore.reset()
        }
    }

    @Test
    fun lintFixesMoveNavigationBarAttrAndKeepUnstableApiOptIn() {
        val base = readRes("values/themes.xml")
        val v27 = readRes("values-v27/themes.xml")
        assertFalse(base.contains("windowLightNavigationBar"))
        assertTrue(v27.contains("windowLightNavigationBar"))
        val fpv = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvScreen.kt")
        assertTrue(fpv.contains("@OptIn(UnstableApi::class)"))
        val holder = readMain("java/nl/xiro/xplorerv/net/RtspSessionHolder.kt")
        assertTrue(holder.contains("@UnstableApi"))
    }

    @Test
    fun textureAttachGateOnlyFiresOnViewOrSizeChange() {
        val gate = TextureAttachGate()
        val view = android.view.TextureView(RuntimeEnvironment.getApplication())
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(100, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(80, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 100, 80)
        assertTrue(gate.shouldAttach(view))
        assertFalse(gate.shouldAttach(view))
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(120, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(80, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 120, 80)
        assertTrue(gate.shouldAttach(view))
        assertFalse(gate.shouldAttach(view))
    }

    private fun liveUdpWorkers(): Int =
        Thread.getAllStackTraces().keys.count { it.name == Udp6800LiveListener.WORKER_NAME && it.isAlive }

    private fun loopbackBinder() = object : nl.xiro.xplorerv.telemetry.SocketBinder {
        override fun bindTcp(socket: Socket) {}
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

    private fun waitUntil(timeoutMs: Long, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(20)
        }
    }

    private fun readMain(relative: String): String {
        val file = File("src/main/$relative").takeIf { it.exists() } ?: File("app/src/main/$relative")
        return file.readText()
    }

    private fun readRes(relative: String): String {
        val file = File("src/main/res/$relative").takeIf { it.exists() } ?: File("app/src/main/res/$relative")
        return file.readText()
    }
}

private class DownloadEnv(server: TinyFileServer) {
    private val dir = createTempDir(prefix = "dl-v1526")
    val store = SdDownloadStore(File(dir, "parts"))
    private val sinkDir = File(dir, "sink").also { it.mkdirs() }
    private val httpServer = server.also { it.start() }
    private val app: XiroApp = ApplicationProvider.getApplicationContext()
    val engine = SdDownloadEngine(
        store = store,
        http = app.httpClient,
        sink = FileMediaSink(sinkDir),
        sleeper = {},
    )
    private val url = "http://127.0.0.1:${httpServer.port}/DCIM/MOVIE/CLIP.MOV"

    fun request(expected: Long?) = SdDownloadRequest(url, "CLIP.MOV", expected, "video/quicktime")
    fun key() = store.keyFor(url, "CLIP.MOV")
    fun partExists() = store.partFile(key()).isFile
    fun savedFile(name: String) = File(sinkDir, name)

    fun close() {
        httpServer.stop()
        dir.deleteRecursively()
    }
}

private class TinyFileServer(
    private val payload: ByteArray,
    private val force416WhenComplete: Boolean = false,
    private val omitLength: Boolean = false,
) {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val executor = Executors.newCachedThreadPool()
    val port: Int = server.localPort

    fun start() {
        executor.execute {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                executor.execute { serve(socket) }
            }
        }
    }

    fun stop() {
        runCatching { server.close() }
        executor.shutdownNow()
    }

    private fun serve(socket: Socket) {
        socket.use { client ->
            val reader = client.getInputStream().bufferedReader()
            var range: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", true)) range = line.substringAfter(":").trim()
            }
            val start = range?.substringAfter("bytes=")?.substringBefore("-")?.toLongOrNull() ?: 0L
            val out = client.getOutputStream()
            if (force416WhenComplete && start >= payload.size) {
                val headers = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */${payload.size}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                out.write(headers.toByteArray())
                out.flush()
                return
            }
            val body = payload.copyOfRange(start.toInt().coerceAtMost(payload.size), payload.size)
            val code = if (start > 0) 206 else 200
            val extra = if (start > 0) "Content-Range: bytes $start-${payload.size - 1}/${payload.size}\r\n" else ""
            val length = if (omitLength) "" else "Content-Length: ${body.size}\r\n"
            val headers = "HTTP/1.1 $code OK\r\n${length}${extra}Connection: close\r\n\r\n"
            out.write(headers.toByteArray())
            out.write(body)
            out.flush()
        }
    }
}
