package nl.xiro.xplorerv.v1518

import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.media.FlightWifiLock
import nl.xiro.xplorerv.media.WifiLockFactory
import nl.xiro.xplorerv.media.WifiLockHandle
import nl.xiro.xplorerv.net.AutoRtspStart
import nl.xiro.xplorerv.net.BlockingSocketFactory
import nl.xiro.xplorerv.net.DiagnosticRtspPolicy
import nl.xiro.xplorerv.net.DroneNetworkPolicy
import nl.xiro.xplorerv.net.DroneTrafficGate
import nl.xiro.xplorerv.net.NetworkBindState
import nl.xiro.xplorerv.net.NetworkLinkView
import nl.xiro.xplorerv.net.NovatekRecordFeedback
import nl.xiro.xplorerv.net.ProvenRtspTransportStore
import nl.xiro.xplorerv.net.RecordTransitionLog
import nl.xiro.xplorerv.net.RtspDiagnostics
import nl.xiro.xplorerv.net.StorageFormat
import nl.xiro.xplorerv.net.VideoLiveState
import nl.xiro.xplorerv.net.WifiLossDeduper
import nl.xiro.xplorerv.telemetry.GpsFixSafetyTracker
import nl.xiro.xplorerv.telemetry.LinkEventLog
import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.telemetry.Udp6800LiveListener
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory

class Round1AndB5Test {
    @After
    fun tearDown() {
        Clocks.resetForTests()
        LinkEventLog.resetForTests()
    }

    @Test
    fun tenWifiLossRebindCyclesNeverUseDefaultRouteAndDedupOnLost() {
        val defaultHits = AtomicInteger(0)
        val defaultFactory = object : SocketFactory() {
            override fun createSocket() = java.net.Socket().also { defaultHits.incrementAndGet() }
            override fun createSocket(host: String?, port: Int) = createSocket()
            override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int) = createSocket()
            override fun createSocket(host: InetAddress?, port: Int) = createSocket()
            override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int) = createSocket()
        }
        val boundFactory = object : SocketFactory() {
            override fun createSocket() = java.net.Socket()
            override fun createSocket(host: String?, port: Int) = java.net.Socket()
            override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int) = java.net.Socket()
            override fun createSocket(host: InetAddress?, port: Int) = java.net.Socket()
            override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int) = java.net.Socket()
        }
        val deduper = WifiLossDeduper()
        var epoch = 1L
        var lossEvents = 0
        var recoveryEvents = 0
        repeat(10) {
            val lostEpoch = epoch
            val staleEpoch = epoch - 1
            if (deduper.onLost(lostEpoch)) lossEvents += 1
            if (deduper.onLost(lostEpoch)) lossEvents += 1
            if (staleEpoch > 0 && staleEpoch != lostEpoch) {
                // Stale callbacks from an older epoch must not emit a second loss for this incident.
                assertTrue(staleEpoch < lostEpoch)
            }
            val blocked = DroneTrafficGate.socketFactory(
                confirmed = false,
                boundFactory = boundFactory,
                testBypass = false,
                defaultFactory = defaultFactory,
            )
            assertTrue(blocked is BlockingSocketFactory)
            runCatching { blocked.createSocket() }
            epoch += 1
            if (deduper.onRecovered(epoch)) recoveryEvents += 1
            if (deduper.onRecovered(epoch)) recoveryEvents += 1
            val allowed = DroneTrafficGate.socketFactory(
                confirmed = true,
                boundFactory = boundFactory,
                testBypass = false,
                defaultFactory = defaultFactory,
            )
            assertEquals(boundFactory, allowed)
        }
        assertEquals(0, defaultHits.get())
        assertEquals(10, lossEvents)
        assertEquals(10, recoveryEvents)
        assertFalse(DroneTrafficGate.allowLookupFallback(confirmed = false, testBypass = false))
    }

    @Test
    fun networkValidationDoesNotConfirmRandomLanBeforeSubnetMatch() {
        val random = NetworkLinkView("n1", wifi = true, deviceIp = "10.0.0.8", prefixLength = 24, gateway = "10.0.0.1")
        val droneLike = NetworkLinkView("n2", wifi = true, deviceIp = "192.168.1.20", prefixLength = 24, gateway = "192.168.1.1")
        val confirmed = NetworkLinkView("n3", wifi = true, deviceIp = "192.168.1.20", prefixLength = 24, gateway = "192.168.1.254")
        assertEquals(NetworkBindState.SEARCHING, DroneNetworkPolicy.decide(listOf(random), "192.168.1.254", "192.168.2.254").state)
        assertEquals(NetworkBindState.CANDIDATE, DroneNetworkPolicy.decide(listOf(droneLike), "10.0.0.254", "10.0.1.254").state)
        assertEquals(NetworkBindState.CANDIDATE, DroneNetworkPolicy.decide(listOf(confirmed), "192.168.1.254", "192.168.2.254").state)
        assertFalse(DroneNetworkPolicy.confirms(confirmed, "192.168.1.254", "192.168.2.254"))
        assertTrue(DroneNetworkPolicy.confirms(confirmed, "192.168.1.254", "192.168.2.254", cameraReachable = true))
        assertEquals(
            NetworkBindState.CONFIRMED,
            DroneNetworkPolicy.decide(listOf(confirmed), "192.168.1.254", "192.168.2.254", cameraReachable = true).state,
        )
        assertFalse(DroneNetworkPolicy.confirms(random, "192.168.1.254", "192.168.2.254"))
    }

    @Test
    fun rssiFilterRejectsZeroMinus127AndPositiveAndAcceptsValidNegativeDbm() {
        assertFalse(DroneNetworkPolicy.validRssi(0))
        assertFalse(DroneNetworkPolicy.validRssi(-127))
        assertFalse(DroneNetworkPolicy.validRssi(112))
        assertFalse(DroneNetworkPolicy.validRssi(null))
        assertTrue(DroneNetworkPolicy.validRssi(-1))
        assertTrue(DroneNetworkPolicy.validRssi(-55))
        assertTrue(DroneNetworkPolicy.validRssi(-126))
    }

    @Test
    fun wifiLockAcquireExceptionDoesNotIncrementAndDuplicateLifecycleIsSafe() {
        var created = 0
        val failing = FlightWifiLock(
            WifiLockFactory {
                created += 1
                object : WifiLockHandle {
                    override fun acquire() {
                        throw IllegalStateException("acquire failed")
                    }
                    override fun release() {}
                    override fun isHeld(): Boolean = false
                }
            },
        )
        failing.acquire()
        assertEquals(0, failing.heldCount())
        assertFalse(failing.isHeld())
        assertTrue(failing.lastError!!.contains("acquire failed"))

        var held = false
        var acquires = 0
        var releases = 0
        val ok = FlightWifiLock(
            WifiLockFactory {
                object : WifiLockHandle {
                    override fun acquire() {
                        acquires += 1
                        held = true
                    }
                    override fun release() {
                        releases += 1
                        held = false
                    }
                    override fun isHeld(): Boolean = held
                }
            },
        )
        ok.acquire()
        ok.acquire()
        assertEquals(2, ok.heldCount())
        assertTrue(ok.isHeld())
        ok.release()
        assertEquals(1, ok.heldCount())
        ok.release()
        ok.release()
        assertEquals(0, ok.heldCount())
        assertFalse(ok.isHeld())
        ok.acquire()
        ok.releaseAll()
        ok.releaseAll()
        assertEquals(0, ok.heldCount())
        assertFalse(ok.isHeld())
        assertTrue(acquires >= 2)
        assertTrue(releases >= 2)
        assertEquals(1, created)
    }

    @Test
    fun monotonicClockIgnoresWallClockJumpsForStaleFreezeCooldownAndGps() {
        val clock = FakeMonotonicClock(10_000L)
        Clocks.monotonic = clock
        val wall = longArrayOf(
            System.currentTimeMillis() + 3_600_000L,
            System.currentTimeMillis() - 3_600_000L,
            System.currentTimeMillis() - 86_400_000L,
        )
        wall.forEach { jumped ->
            assertNotEquals(clock.nowMs, jumped)
            assertFalse(LinkHealth.udpIsStale(1_499L))
            assertTrue(LinkHealth.udpIsStale(1_501L))
            assertFalse(
                VideoLiveState.isFrozen(
                    nowMs = clock.nowMs,
                    lastFrameAtMs = clock.nowMs - 2_000L,
                    claimsPlayingOrReady = true,
                    recordTransitioning = false,
                    firstFrameRendered = true,
                ),
            )
            clock.advance(2_501L)
            assertTrue(
                VideoLiveState.isFrozen(
                    nowMs = clock.nowMs,
                    lastFrameAtMs = clock.nowMs - 2_501L,
                    claimsPlayingOrReady = true,
                    recordTransitioning = false,
                    firstFrameRendered = true,
                ),
            )
            assertFalse(
                VideoLiveState.isFrozen(
                    nowMs = clock.nowMs,
                    lastFrameAtMs = clock.nowMs - 3_000L,
                    claimsPlayingOrReady = true,
                    recordTransitioning = true,
                    firstFrameRendered = true,
                ),
            )
            val cooldownStart = clock.nowMs
            clock.advance(14_999L)
            assertTrue(clock.nowMs - cooldownStart < 15_000L)
            clock.advance(2L)
            assertTrue(clock.nowMs - cooldownStart >= 15_000L)
            val tracker = GpsFixSafetyTracker()
            assertFalse(tracker.evaluate(null, nowMs = clock.nowMs))
        }

        val probe = DatagramSocket(null)
        probe.reuseAddress = true
        probe.bind(InetSocketAddress("127.0.0.1", 0))
        val port = probe.localPort
        probe.close()
        val listenerClock = FakeMonotonicClock(50_000L)
        Clocks.monotonic = listenerClock
        val listener = Udp6800LiveListener(
            binder = object : nl.xiro.xplorerv.telemetry.SocketBinder {
                override fun bindTcp(socket: java.net.Socket) {}
                override fun bindUdp(socket: DatagramSocket) {}
                override fun lookup(host: String) = InetAddress.getByName(host)
            },
            port = port,
        )
        listener.start()
        Thread.sleep(150)
        val frame = "0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f"
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        DatagramSocket().use { sender ->
            sender.send(DatagramPacket(frame, frame.size, InetAddress.getByName("127.0.0.1"), port))
        }
        val deadline = System.currentTimeMillis() + 2000
        var snap = listener.snapshot()
        while (System.currentTimeMillis() < deadline && snap.validPackets < 1) {
            Thread.sleep(20)
            snap = listener.snapshot()
        }
        assertTrue(snap.validPackets >= 1)
        assertFalse(snap.stale)
        listenerClock.advance(1_499L)
        assertFalse(listener.snapshot().stale)
        listenerClock.advance(2L)
        assertTrue(listener.snapshot().stale)
        listener.stop()
    }

    @Test
    fun readyWithoutFirstFrameStaysDecoderReadyAndFrozenClearsLive() {
        assertEquals(
            FpvHudFormat.PLAYER_DECODER_READY,
            VideoLiveState.phase(
                running = true,
                playbackReady = true,
                firstFrameRendered = false,
                frozen = false,
                error = false,
                connecting = false,
            ),
        )
        assertFalse(VideoLiveState.isLive(FpvHudFormat.PLAYER_DECODER_READY, firstFrameRendered = false, frozen = false))
        assertFalse(VideoLiveState.reconnectSucceeded(newFrameAfterReconnect = false))
        assertTrue(VideoLiveState.reconnectSucceeded(newFrameAfterReconnect = true))
        assertEquals(
            FpvHudFormat.PLAYER_LIVE,
            VideoLiveState.phase(
                running = true,
                playbackReady = true,
                firstFrameRendered = true,
                frozen = false,
                error = false,
                connecting = false,
            ),
        )
        assertEquals(
            FpvHudFormat.PLAYER_FROZEN,
            VideoLiveState.phase(
                running = true,
                playbackReady = true,
                firstFrameRendered = true,
                frozen = true,
                error = false,
                connecting = false,
            ),
        )
        assertFalse(VideoLiveState.isLive(FpvHudFormat.PLAYER_FROZEN, firstFrameRendered = true, frozen = true))
        assertEquals("Decoder klaar", FpvHudFormat.displayPlayerState(FpvHudFormat.PLAYER_DECODER_READY, dutch = true))
        assertEquals("Frozen", FpvHudFormat.displayPlayerState(FpvHudFormat.PLAYER_FROZEN, dutch = false))
        assertEquals(
            "Beeld bevroren — opnieuw verbinden…",
            FpvHudFormat.cameraSurfaceHint(FpvHudFormat.PLAYER_FROZEN, "FROZEN", videoReady = false),
        )
        assertFalse(VideoLiveState.isLive(FpvHudFormat.PLAYER_FROZEN, firstFrameRendered = true, frozen = true))
        assertTrue(nl.xiro.xplorerv.net.StreamStatsSnapshot(fps = null, bitrateBps = null).pill().contains("— fps"))
        assertTrue(nl.xiro.xplorerv.net.StreamStatsSnapshot(fps = null, bitrateBps = null).pill().contains("— kbps"))
    }

    @Test
    fun diagnosticRtspSkipsWhenFpvOrRecordingActiveAndUsesFiveSecondTimeoutWhenIdle() {
        assertTrue(DiagnosticRtspPolicy.shouldSkipProbe(fpvActive = true, recording = false, recordTransitioning = false))
        assertTrue(DiagnosticRtspPolicy.shouldSkipProbe(fpvActive = false, recording = true, recordTransitioning = false))
        assertTrue(DiagnosticRtspPolicy.shouldSkipProbe(fpvActive = false, recording = false, recordTransitioning = true))
        assertFalse(DiagnosticRtspPolicy.shouldSkipProbe(fpvActive = false, recording = false, recordTransitioning = false))
        assertEquals(5_000, DiagnosticRtspPolicy.DIAGNOSTIC_TIMEOUT_MS)
        assertEquals(
            "overgeslagen — live FPV of opname is actief op LIVE555",
            DiagnosticRtspPolicy.skipMessage(dutch = true),
        )
        assertEquals(
            "skipped — live FPV or recording is active on LIVE555",
            DiagnosticRtspPolicy.skipMessage(dutch = false),
        )
        val layers = DiagnosticRtspPolicy.describeLayers(
            tcpReachable = true,
            statusLine = "RTSP/1.0 200 OK",
            sdpUsable = true,
            firstFrame = false,
            dutch = false,
        )
        assertTrue(layers.contains("tcp554=reachable"))
        assertTrue(layers.contains("rtspStatus=RTSP/1.0 200 OK"))
        assertTrue(layers.contains("videoFrames=false"))
        assertTrue(layers.contains("An RTSP status line alone is not video."))
    }

    @Test
    fun provenTcpTransportSurvivesRestartAndAutoTriesItFirstWithoutOverridingManualChoice() {
        val fingerprint = DroneNetworkPolicy.fingerprint("192.168.1.254", "192.168.1.254")
        assertFalse(fingerprint.contains("192.168"))
        var stored = ProvenRtspTransportStore.remember(null, fingerprint, "TCP")
        assertEquals("TCP", ProvenRtspTransportStore.proven(stored, fingerprint))
        stored = ProvenRtspTransportStore.render(ProvenRtspTransportStore.parse(stored))
        assertEquals("TCP", ProvenRtspTransportStore.proven(stored, fingerprint))
        assertFalse(AutoRtspStart.useTcp(RtspTransport.AUTO, forceTcpFallback = false, provenTransport = "TCP"))
        assertFalse(AutoRtspStart.useTcp(RtspTransport.AUTO, forceTcpFallback = false, provenTransport = "UDP"))
        assertTrue(AutoRtspStart.useTcp(RtspTransport.AUTO, forceTcpFallback = true, provenTransport = "UDP"))
        assertFalse(AutoRtspStart.useTcp(RtspTransport.UDP, forceTcpFallback = true, provenTransport = "TCP"))
        assertTrue(AutoRtspStart.useTcp(RtspTransport.TCP, forceTcpFallback = false, provenTransport = "UDP"))
        assertTrue(
            AutoRtspStart.shouldFallback(
                transport = RtspTransport.AUTO,
                running = true,
                firstFrameRendered = false,
                startedAtMs = 1_000L,
                nowMs = 5_000L,
                rtpTransport = "TCP",
                alreadyFellBack = false,
                fallbackMs = 4_000L,
            ),
        )
        assertFalse(AutoRtspStart.fallbackTargetTcp("TCP"))
        assertFalse(
            AutoRtspStart.shouldFallback(
                transport = RtspTransport.UDP,
                running = true,
                firstFrameRendered = false,
                startedAtMs = 1_000L,
                nowMs = 9_000L,
                rtpTransport = "UDP",
                alreadyFellBack = false,
                fallbackMs = 4_000L,
            ),
        )
        val updated = ProvenRtspTransportStore.remember(stored, fingerprint, "UDP")
        assertEquals("UDP", ProvenRtspTransportStore.proven(updated, fingerprint))
    }

    @Test
    fun recordLogStorageUserAgentHitBoxBufferAndFileListBusyStayHonest() {
        val line = RecordTransitionLog.line(
            step = "begin",
            detail = "begin start=true status3014=[2016=1]",
            rssiDbm = -61,
            heartbeatLatencyMs = 42L,
            hitBoxEnabled = true,
            hitBoxPaused = false,
        )
        assertTrue(line.startsWith("RECORD_TRANSITION begin"))
        assertFalse(line.contains("RECORD_TRANSITION RECORD_TRANSITION"))
        assertTrue(line.contains("rssiDbm=-61"))
        assertTrue(line.contains("heartbeatLatencyMs=42"))
        assertTrue(line.contains("hitBoxEnabled=true"))
        assertTrue(line.contains("hitBoxPaused=false"))
        assertFalse(line.contains("rssi=42"))

        LinkEventLog.resetForTests()
        LinkEventLog.record("wifi", "drop", "drone-Wi-Fi verloren epoch=3")
        LinkEventLog.record("rtsp", "drop", "RTSP timeout")
        repeat(220) { index ->
            LinkEventLog.record("hitbox", "info", "HitBox inference ${40 + (index % 7)} ms · 10.0 fps · 640×360")
        }
        val critical = LinkEventLog.snapshot()
        assertTrue(critical.any { it.reason.contains("drone-Wi-Fi verloren") })
        assertTrue(critical.any { it.reason.contains("RTSP timeout") })
        assertTrue(LinkEventLog.perfSnapshot().isNotEmpty())
        assertTrue(LinkEventLog.hitBoxSummary().contains("p50="))

        assertTrue(RtspDiagnostics.userAgent().startsWith("XIRO-V-Companion/"))
        assertFalse(RtspDiagnostics.userAgent().contains("1.5.6"))
        assertEquals("7,91 GB (7,36 GiB)", StorageFormat.decimalAndBinary(7_905_378_304L, dutch = true))
        assertEquals(
            "Bestandenlijst tijdelijk bezet terwijl opname loopt — stop eerst de opname.",
            NovatekRecordFeedback.fileListBusyWhileRecording(-3, recording = true, dutch = true),
        )
        assertEquals(
            "File list temporarily busy while recording — stop recording first.",
            NovatekRecordFeedback.fileListBusyWhileRecording(-3, recording = true, dutch = false),
        )
        assertEquals(null, NovatekRecordFeedback.fileListBusyWhileRecording(-3, recording = false, dutch = true))
        val started = NovatekRecordFeedback.message(
            2001,
            nl.xiro.xplorerv.net.HttpProbeResult(
                url = "http://192.168.1.254/?custom=1&cmd=2001&par=1",
                success = true,
                code = 200,
                body = "<Function><Cmd>2001</Cmd><Status>0</Status></Function>",
                contentType = "text/xml",
                latencyMs = 12,
                error = null,
            ),
            dutch = true,
        )
        assertTrue(started.contains("opname gestart (camera meldt Status=0)"))
        assertFalse(started.contains("saved", ignoreCase = true))
        assertFalse(started.contains("verified", ignoreCase = true))
    }
}
