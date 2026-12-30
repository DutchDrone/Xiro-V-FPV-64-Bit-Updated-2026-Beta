package nl.xiro.xplorerv.v1529

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.diag.CrashLogStore
import nl.xiro.xplorerv.diag.DiagnosticFieldFallback
import nl.xiro.xplorerv.diag.UnifiedLogExport
import nl.xiro.xplorerv.diag.UnifiedLogShare
import nl.xiro.xplorerv.net.CameraIdentityCache
import nl.xiro.xplorerv.net.CameraWriteLog
import nl.xiro.xplorerv.net.DroneNetworkManager
import nl.xiro.xplorerv.net.HttpProbeResult
import nl.xiro.xplorerv.net.IdentityProbe
import nl.xiro.xplorerv.net.IdentityProbeLog
import nl.xiro.xplorerv.net.IdentityProbeOutcome
import nl.xiro.xplorerv.net.LiveBitrateStore
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.RecordTransitionSequencer
import nl.xiro.xplorerv.net.RtspConnectWatchdog
import nl.xiro.xplorerv.net.StreamChangeSequencer
import nl.xiro.xplorerv.net.StreamQuickPresets
import nl.xiro.xplorerv.telemetry.LinkEventLog
import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import java.io.File
import java.net.InetAddress
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class V1529OwnerLogRegressionTest {
    private lateinit var clock: FakeMonotonicClock
    private val managers = mutableListOf<DroneNetworkManager>()
    private lateinit var executor: java.util.concurrent.ExecutorService

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 20_000L)
        Clocks.monotonic = clock
        executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "v1529-identity-probe")
        }
        LinkEventLog.resetForTests()
        CameraWriteLog.resetForTests()
        LiveBitrateStore.resetForTests()
        assertEquals(6_000L, LinkHealth.RTSP_CONNECT_TIMEOUT_MS)
        assertEquals(2_500L, LinkHealth.RTSP_UDP_FALLBACK_MS)
        assertTrue(AppSettings.defaults().gpsMasked)
        assertTrue(AppSettings.defaults().gpsRedacted)
        assertFalse(AppSettings.defaults().photoAutoModeSwitch)
    }

    @After
    fun tearDown() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        runCatching { app.rtspSession.stopRelease() }
        managers.clear()
        executor.shutdownNow()
        Clocks.resetForTests()
        CameraWriteLog.resetForTests()
        LiveBitrateStore.resetForTests()
    }

    @Test
    fun ownerLogReplayConnectingHangRestartsAfterSixSecondsAndBackoffGrows() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val session = app.rtspSession
        val settings = AppSettings.defaults().copy(rtspTransport = RtspTransport.TCP)
        session.start(settings, RtspTransport.TCP)
        session.noteRenderedFrame()
        assertTrue(session.ui.value.firstFrameRendered)
        clock.advance(LinkHealth.RTSP_FREEZE_MS + 1)
        session.checkFreeze(recordTransitioning = false)
        assertTrue(session.ui.value.frozen)
        session.recoverFrozen("RTSP FROZEN > ${LinkHealth.RTSP_FREEZE_MS} ms")
        val hung = session.ui.value
        assertTrue(hung.running)
        assertFalse(hung.firstFrameRendered)
        assertEquals(FpvHudFormat.PLAYER_CONNECTING, hung.playerState)
        assertNull(hung.playerError)
        assertFalse(hung.frozen)
        val attemptAfterRecover = hung.reconnectAttempt
        assertTrue(attemptAfterRecover >= 1)

        clock.advance(LinkHealth.RTSP_CONNECT_TIMEOUT_MS - 1)
        assertFalse(session.checkConnectTimeout(recordTransitioning = false, shouldRun = true))
        assertEquals(FpvHudFormat.PLAYER_CONNECTING, session.ui.value.playerState)

        clock.advance(1)
        assertTrue(session.checkConnectTimeout(recordTransitioning = false, shouldRun = true))
        assertEquals(FpvHudFormat.PLAYER_ERROR, session.ui.value.playerState)
        assertTrue(session.ui.value.playerError!!.contains("no first frame"))
        assertTrue(LinkEventLog.snapshot().any { it.reason.contains("no first frame") })

        session.restartAfterError()
        val afterFirstRestart = session.ui.value.reconnectAttempt
        assertTrue(afterFirstRestart > attemptAfterRecover)
        assertEquals(FpvHudFormat.PLAYER_CONNECTING, session.ui.value.playerState)
        assertFalse(session.ui.value.firstFrameRendered)

        clock.advance(LinkHealth.RTSP_CONNECT_TIMEOUT_MS)
        assertTrue(session.checkConnectTimeout(recordTransitioning = false, shouldRun = true))
        session.restartAfterError()
        val afterSecondRestart = session.ui.value.reconnectAttempt
        assertTrue(afterSecondRestart > afterFirstRestart)
        assertTrue(LinkHealth.backoffMs(afterSecondRestart) >= LinkHealth.backoffMs(afterFirstRestart))
        assertTrue(LinkHealth.backoffMs(afterSecondRestart) > LinkHealth.backoffMs(attemptAfterRecover))
    }

    @Test
    fun everyNonLiveStateHeldOverSixSecondsWithoutAFrameTriggersRecovery() {
        val states = listOf(
            FpvHudFormat.PLAYER_CONNECTING,
            FpvHudFormat.PLAYER_BUFFERING,
            FpvHudFormat.PLAYER_DECODER_READY,
            FpvHudFormat.PLAYER_LIVE,
            FpvHudFormat.PLAYER_FROZEN,
            FpvHudFormat.PLAYER_IDLE,
            FpvHudFormat.PLAYER_ENDED,
            FpvHudFormat.PLAYER_UNKNOWN,
            FpvHudFormat.PLAYER_NOT_CONNECTED,
            FpvHudFormat.PLAYER_FIRST_FRAME,
        )
        states.forEach { state ->
            assertTrue(
                "state=$state must recover",
                RtspConnectWatchdog.shouldRecover(
                    running = true,
                    firstFrameRendered = false,
                    startedAtMs = 1_000L,
                    nowMs = 1_000L + LinkHealth.RTSP_CONNECT_TIMEOUT_MS,
                    playerState = state,
                    playerError = null,
                    recordTransitioning = false,
                    shouldRun = true,
                    udpFallbackPending = false,
                ),
            )
            assertFalse(
                "state=$state must wait for the timeout",
                RtspConnectWatchdog.shouldRecover(
                    running = true,
                    firstFrameRendered = false,
                    startedAtMs = 1_000L,
                    nowMs = 1_000L + LinkHealth.RTSP_CONNECT_TIMEOUT_MS - 1,
                    playerState = state,
                    playerError = null,
                    recordTransitioning = false,
                    shouldRun = true,
                    udpFallbackPending = false,
                ),
            )
        }
        assertFalse(
            RtspConnectWatchdog.shouldRecover(
                running = true,
                firstFrameRendered = false,
                startedAtMs = 1_000L,
                nowMs = 8_000L,
                playerState = FpvHudFormat.PLAYER_CONNECTING,
                playerError = null,
                recordTransitioning = true,
                shouldRun = true,
                udpFallbackPending = false,
            ),
        )
        assertFalse(
            RtspConnectWatchdog.shouldRecover(
                running = true,
                firstFrameRendered = false,
                startedAtMs = 1_000L,
                nowMs = 8_000L,
                playerState = FpvHudFormat.PLAYER_CONNECTING,
                playerError = null,
                recordTransitioning = false,
                shouldRun = true,
                udpFallbackPending = true,
            ),
        )
    }

    @Test
    fun streamChangeSequencerWaitsForConfirmedThenSendsAndRtspStartWaits() = runBlocking {
        val ports = ConfirmPorts()
        val range = StreamQuickPresets.byId("range")!!
        val blocked = StreamChangeSequencer(ports).apply(
            liveSizePar = range.liveSizePar,
            liveBitrateKbps = range.liveBitrateKbps,
            recording = false,
            transitioning = false,
        )
        assertFalse(blocked.ok)
        assertTrue(blocked.error!!.contains("not confirmed"))
        assertTrue(ports.httpCalls.isEmpty())
        assertEquals(0, blocked.sent2010)
        assertEquals(0, blocked.sent2014)
        assertEquals(0, blocked.sent2015)
        assertFalse(ports.rtspStarted)
        assertTrue(ports.waitedForConfirm)

        ports.confirmed = true
        val started = StreamChangeSequencer(ports).apply(
            liveSizePar = range.liveSizePar,
            liveBitrateKbps = range.liveBitrateKbps,
            recording = false,
            transitioning = false,
        )
        assertTrue(started.ok)
        assertEquals(listOf("2015:0", "2010:3", "2014:188", "2015:1"), ports.httpCalls)
        assertTrue(ports.rtspStarted)
        assertTrue(ports.startWaitedForConfirm)

        val holder = readMain("java/nl/xiro/xplorerv/net/RtspSessionHolder.kt")
        assertTrue(holder.contains("RTSP start skipped: drone Wi-Fi not confirmed"))
        val fpv = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvViewModel.kt")
        assertTrue(fpv.contains("waitUntilAllowed"))
        assertTrue(fpv.contains("checkConnectTimeout"))
        val camera = readMain("java/nl/xiro/xplorerv/ui/camera/CameraViewModel.kt")
        assertTrue(camera.contains("waitUntilAllowed"))
    }

    @Test
    fun identityProbeOutcomeLoggingIsRateLimitedAndHasNoGps() {
        installDroneWifi()
        val outcomes = mutableListOf<IdentityProbeOutcome>(IdentityProbeOutcome.Success)
        val manager = manager { _, _ -> outcomes.last() }
        manager.refresh()
        waitUntil("confirm") { manager.isConfirmed() }
        val firstLogs = probeLogs()
        assertTrue(firstLogs.isNotEmpty())
        assertTrue(firstLogs.first().contains("Success"))
        assertTrue(firstLogs.first().contains("durationMs="))
        assertTrue(firstLogs.first().contains("http="))
        assertFalse(firstLogs.any { it.contains("52.37") || it.contains("4.89") || it.contains("gps", ignoreCase = true) })

        repeat(4) {
            clock.advance(500L)
            manager.refresh()
            waitUntil("probe idle") { manager.identityProbeInFlightCount() == 0 }
        }
        assertEquals(1, probeLogs().count { it.contains("Success") })

        clock.advance(10_000L)
        manager.refresh()
        waitUntil("steady success logged") { probeLogs().count { it.contains("Success") } >= 2 }

        outcomes += IdentityProbeOutcome.Miss("timeout")
        clock.advance(CameraIdentityCache.TTL_MS)
        manager.refresh()
        waitUntil("miss logged") { probeLogs().any { it.contains("Miss timeout") } }
        assertTrue(probeLogs().any { it.contains("Miss timeout") && it.contains("durationMs=") })
        assertFalse(LinkEventLog.render(dutch = false).contains("52.37310"))
        assertFalse(LinkEventLog.render(dutch = false).contains("4.89250"))

        val limiter = IdentityProbeLog(clock = { clock.elapsedRealtime() })
        LinkEventLog.resetForTests()
        limiter.record(IdentityProbeOutcome.Success, 12L, 200)
        limiter.record(IdentityProbeOutcome.Success, 11L, 200)
        assertEquals(1, probeLogs().size)
        clock.advance(10_000L)
        limiter.record(IdentityProbeOutcome.Success, 10L, 200)
        assertEquals(2, probeLogs().size)
        limiter.record(IdentityProbeOutcome.Ignored(IllegalStateException("boom")), 3L, null)
        assertTrue(probeLogs().any { it.contains("Ignored IllegalStateException") })
        assertFalse(LinkEventLog.render(dutch = false).contains("52.37"))
    }

    @Test
    fun diagnosticExportShowsFpsSdp2014AndLastWritesAfterSequencerSuccess() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val ports = ConfirmPorts(confirmed = true)
        val range = StreamQuickPresets.byId("range")!!
        val outcome = StreamChangeSequencer(ports).apply(
            liveSizePar = range.liveSizePar,
            liveBitrateKbps = range.liveBitrateKbps,
            recording = false,
            transitioning = false,
        )
        assertTrue(outcome.ok)
        val writes = CameraWriteLog.render(dutch = false)
        assertTrue(writes.contains("cmd=2010 requested=3"))
        assertTrue(writes.contains("HTTP 200 Status=0"))
        assertTrue(writes.contains("cmd=2014 requested=188"))
        assertFalse(writes.contains("cmd=2010: —"))
        assertFalse(writes.contains("cmd=2014: —"))

        nl.xiro.xplorerv.net.StreamStatsStore.last = nl.xiro.xplorerv.net.StreamStatsSnapshot()
        app.rtspSession.noteSdpAsKbps(2000)
        LinkEventLog.record("rtsp", "info", "SDP b=AS=2000 measuredKbps=1306")
        LinkEventLog.record("rtsp", "drop", "RTSP stall gap=900 ms transport=TCP fps=24.0 kbps=1306 b=AS=2000 reconnects=1")
        assertEquals(2000, DiagnosticFieldFallback.sdpAsKbps(LinkEventLog.render(dutch = false)))
        assertEquals(24.0f, DiagnosticFieldFallback.measuredFps(LinkEventLog.render(dutch = false)))

        val report = UnifiedLogExport.collect(app, AppSettings.defaults(), gpsRedacted = true)
        assertTrue(report.contains("sdpAsKbps=2000"))
        assertTrue(report.contains("fps=24.0"))
        assertFalse(report.contains("fps=—"))
        assertFalse(report.contains("sdpAsKbps=—"))
        assertTrue(report.contains("cmd=2014 liveBitrateKbps=188") || report.contains("liveBitrateKbps=188"))
        assertFalse(report.contains("cmd=2014 liveBitrateKbps=—"))
        assertTrue(report.contains("cmd=2010 requested=3"))
        assertTrue(report.contains("cmd=2014 requested=188"))
        assertFalse(report.contains("cmd=2010: —"))
        assertFalse(report.contains("cmd=2014: —"))
        assertTrue(AppSettings.defaults().gpsMasked)
        assertTrue(report.contains("gpsRedacted=true"))
    }

    @Test
    fun shareExtrasStayUnder100KbWithAFiveMegabyteLogAndOlderCrashIsClearedOnUpgrade() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val huge = "x".repeat(5 * 1024 * 1024)
        val file = UnifiedLogShare.writeExportFile(context, huge, "xiro-v-companion-log.txt")
        val intent = UnifiedLogShare.shareIntent(context, file, "XIRO log")
        assertNull(intent.getStringExtra(android.content.Intent.EXTRA_TEXT))
        assertNotNull(intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM))
        val extraBytes = UnifiedLogShare.extraBytes(intent)
        assertTrue("share extras $extraBytes", extraBytes < UnifiedLogShare.SHARE_EXTRA_MAX_BYTES)
        assertTrue(UnifiedLogShare.capClipboard(huge).length <= UnifiedLogShare.CLIPBOARD_MAX_CHARS + 16)

        val sourceShare = listOf(
            "java/nl/xiro/xplorerv/ui/fpv/FpvScreen.kt",
            "java/nl/xiro/xplorerv/ui/diagnose/DiagnoseScreen.kt",
            "java/nl/xiro/xplorerv/ui/telemetry/TelemetryScreen.kt",
            "java/nl/xiro/xplorerv/diag/UnifiedLogShare.kt",
        ).joinToString("\n") { readMain(it) }
        assertFalse(sourceShare.contains("EXTRA_TEXT"))
        assertTrue(sourceShare.contains("FileProvider") || sourceShare.contains("shareText") || sourceShare.contains("shareFile"))

        CrashLogStore.clear(context)
        val crashFile = File(context.filesDir, "last_crash.txt")
        crashFile.writeText(
            """
            XIRO V Companion crash
            time=2026-12-25T09:00:00.000+01:00
            thread=main
            android.os.TransactionTooLargeException: data parcel size 2688952 bytes
            """.trimIndent(),
        )
        val labeled = CrashLogStore.label(crashFile.readText(), nowMs = 1_767_088_800_000L, dutch = false)
        assertTrue(labeled.contains("older version"))
        assertTrue(labeled.contains("crashAge="))
        CrashLogStore.migrateOnLaunch(context)
        assertNull(CrashLogStore.read(context))
        val note = CrashLogStore.readNote(context)
        assertNotNull(note)
        assertTrue(note!!.contains("older version"))
        val exported = CrashLogStore.exportText(context, dutch = false)
        assertTrue(exported!!.contains("older version"))

        CrashLogStore.write(context, Thread.currentThread(), IllegalStateException("fresh"))
        val current = CrashLogStore.read(context).orEmpty()
        assertTrue(current.contains("versionName="))
        assertTrue(current.contains("versionCode="))
        assertTrue(current.contains("time="))
        CrashLogStore.clear(context)
        assertNull(CrashLogStore.read(context))
    }

    @Test
    fun productionWatchAndConfirmSourcesCoverTheHangAndStartupOrder() {
        val watch = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvViewModel.kt")
        assertTrue(watch.contains("checkConnectTimeout"))
        assertTrue(watch.contains("RTSP_CONNECT_TIMEOUT_MS") || watch.contains("checkConnectTimeout"))
        val sequencer = readMain("java/nl/xiro/xplorerv/net/StreamChangeSequencer.kt")
        assertTrue(sequencer.contains("waitUntilConfirmed"))
        assertTrue(sequencer.contains("WAIT_CONFIRMED"))
        val health = readMain("java/nl/xiro/xplorerv/telemetry/LinkHealth.kt")
        assertTrue(health.contains("RTSP_CONNECT_TIMEOUT_MS = 6_000L"))
        val hitbox = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvScreen.kt")
        assertTrue(hitbox.contains("hitBoxTapHighlight") || hitbox.contains("HitBox") || hitbox.contains("detectionOn"))
    }

    private fun probeLogs(): List<String> {
        return LinkEventLog.snapshot().map { it.reason }.filter { it.startsWith("identity probe") }
    }

    private fun manager(probe: IdentityProbe): DroneNetworkManager {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val created = DroneNetworkManager(
            context = context,
            identityProbe = probe,
            probeExecutor = executor,
            identityCache = CameraIdentityCache(clock = { clock.elapsedRealtime() }),
            skipIdentityProbe = { false },
        )
        managers += created
        return created
    }

    private fun installDroneWifi(): Network {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadow = shadowOf(connectivity)
        shadow.clearAllNetworks()
        val created = ShadowNetwork.newInstance(101)
        @Suppress("DEPRECATION")
        val info = ShadowNetworkInfo.newInstance(
            android.net.NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI,
            0,
            true,
            android.net.NetworkInfo.State.CONNECTED,
        )
        shadow.addNetwork(created, info)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        shadow.setNetworkCapabilities(created, caps)
        val properties = LinkProperties()
        properties.setLinkAddresses(listOf(linkAddress("192.168.1.20", 24)))
        shadow.setLinkProperties(created, properties)
        return created
    }

    private fun linkAddress(host: String, prefix: Int): LinkAddress {
        val ctor = LinkAddress::class.java.getDeclaredConstructor(
            InetAddress::class.java,
            Int::class.javaPrimitiveType,
        )
        ctor.isAccessible = true
        return ctor.newInstance(InetAddress.getByName(host), prefix)
    }

    private fun waitUntil(label: String, timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(10)
        }
        fail("timed out waiting for $label")
    }

    private fun readMain(relative: String): String {
        val file = File("src/main/$relative").takeIf { it.exists() } ?: File("app/src/main/$relative")
        return file.readText()
    }

    private class ConfirmPorts(
        var confirmed: Boolean = false,
    ) : RecordTransitionSequencer.Ports {
        val httpCalls = mutableListOf<String>()
        var rtspStarted = false
        var waitedForConfirm = false
        var startWaitedForConfirm = false
        override suspend fun waitUntilConfirmed(timeoutMs: Long): Boolean {
            waitedForConfirm = true
            return confirmed
        }
        override suspend fun waitInflight(timeoutMs: Long) = true
        override fun pausePolls() {}
        override fun resumePolls() {}
        override suspend fun stopRtsp() {}
        override suspend fun startRtspOnce() {
            startWaitedForConfirm = waitedForConfirm && confirmed
            if (confirmed) rtspStarted = true
        }
        override suspend fun waitRtspLive(timeoutMs: Long) {}
        override suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String?): HttpProbeResult {
            httpCalls += if (str != null) "$cmd:$str" else "$cmd:$par"
            return HttpProbeResult(
                "u",
                true,
                200,
                "<Function><Cmd>$cmd</Cmd><Status>0</Status></Function>",
                null,
                5,
                null,
            )
        }
        override fun log(step: String, detail: String) {}
        override suspend fun delayMs(ms: Long) {}
        override fun nowMs(): Long = 0L
    }
}
