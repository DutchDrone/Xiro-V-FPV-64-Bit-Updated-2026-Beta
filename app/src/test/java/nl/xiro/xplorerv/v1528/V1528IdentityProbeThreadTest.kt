package nl.xiro.xplorerv.v1528

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Looper
import android.os.NetworkOnMainThreadException
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.CameraIdentityCache
import nl.xiro.xplorerv.net.CameraIdentityProbe
import nl.xiro.xplorerv.net.DroneNetworkManager
import nl.xiro.xplorerv.net.IdentityProbe
import nl.xiro.xplorerv.net.IdentityProbeClassifier
import nl.xiro.xplorerv.net.IdentityProbeOutcome
import nl.xiro.xplorerv.net.NetworkBindState
import nl.xiro.xplorerv.telemetry.LinkEventLog
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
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
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1528IdentityProbeThreadTest {
    private val cameraIp = AppSettings.Defaults.CAMERA_IP
    private val fcIp = AppSettings.Defaults.FLIGHT_CONTROLLER_IP
    private val repeaterIp = AppSettings.Defaults.REPEATER_IP
    private lateinit var clock: FakeMonotonicClock
    private lateinit var executor: java.util.concurrent.ExecutorService
    private lateinit var network: Network
    private val managers = mutableListOf<DroneNetworkManager>()

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 10_000L)
        Clocks.monotonic = clock
        executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "v1528-identity-probe")
        }
        network = installDroneWifi()
        LinkEventLog.resetForTests()
        assertEquals("192.168.1.254", cameraIp)
        assertEquals("192.168.2.254", fcIp)
        assertEquals("192.168.1.3", repeaterIp)
        assertTrue(AppSettings.defaults().gpsMasked)
        assertTrue(AppSettings.defaults().gpsRedacted)
    }

    @After
    fun tearDown() {
        managers.clear()
        executor.shutdownNow()
        Clocks.resetForTests()
    }

    @Test
    fun mainLooperRefreshNeverRunsProbeOnMainAndKeepsConfirmed() {
        assertSame(Looper.getMainLooper(), Looper.myLooper())
        val probeThreads = CopyOnWriteArrayList<Thread>()
        val probeLoopers = CopyOnWriteArrayList<Looper?>()
        val manager = manager { _, _ ->
            probeThreads += Thread.currentThread()
            probeLoopers += Looper.myLooper()
            IdentityProbeOutcome.Success
        }
        manager.refresh()
        waitUntil("first confirm") { manager.isConfirmed() }
        val networkId = manager.boundNetwork!!.toString()
        repeat(12) {
            clock.advance(500L)
            manager.refresh()
            waitUntil("probe idle") { manager.identityProbeInFlightCount() == 0 }
            assertEquals(NetworkBindState.CONFIRMED, manager.bindState)
            assertTrue(manager.isConfirmed())
            assertEquals(0, manager.identityMisses(networkId))
        }
        assertTrue(probeThreads.isNotEmpty())
        val mainThread = Looper.getMainLooper().thread
        probeThreads.forEach { thread ->
            assertTrue("probe ran on ${thread.name}", thread !== mainThread)
        }
        probeLoopers.forEach { looper ->
            assertTrue("probe looper was main", looper !== Looper.getMainLooper())
        }
    }

    @Test
    fun networkOnMainThreadExceptionIsNotAMissAndKeepsConfirmed() {
        assertIgnoredFaultKeepsConfirmed(NetworkOnMainThreadException())
    }

    @Test
    fun securityExceptionIsNotAMissAndKeepsConfirmed() {
        assertIgnoredFaultKeepsConfirmed(SecurityException("blocked"))
    }

    @Test
    fun twoRealTimeoutsAtLeastTtlApartDropConfirmed() {
        val outcome = AtomicReference<IdentityProbeOutcome>(IdentityProbeOutcome.Success)
        val manager = manager { _, _ -> outcome.get() }
        manager.refresh()
        waitUntil("confirm") { manager.isConfirmed() }
        val networkId = manager.boundNetwork!!.toString()

        outcome.set(IdentityProbeOutcome.Miss("timeout"))
        clock.advance(CameraIdentityCache.TTL_MS)
        manager.refresh()
        waitUntil("first miss recorded") { manager.identityMisses(networkId) == 1 && manager.identityProbeInFlightCount() == 0 }
        assertTrue(manager.isConfirmed())

        clock.advance(CameraIdentityCache.TTL_MS)
        manager.refresh()
        waitUntil("second miss drops") { !manager.isConfirmed() && manager.identityProbeInFlightCount() == 0 }
        assertEquals(2, manager.identityMisses(networkId))
        assertEquals(NetworkBindState.CANDIDATE, manager.bindState)
    }

    @Test
    fun twoTimeoutsWithinTtlDoNotDropConfirmed() {
        val cache = CameraIdentityCache(ttlMs = CameraIdentityCache.TTL_MS, clock = { clock.elapsedRealtime() })
        cache.record("drone", cameraIp, IdentityProbeOutcome.Success)
        clock.advance(CameraIdentityCache.TTL_MS)
        cache.record("drone", cameraIp, IdentityProbeOutcome.Miss("timeout"))
        assertTrue(cache.confirmed("drone"))
        assertEquals(1, cache.misses("drone"))
        clock.advance(CameraIdentityCache.TTL_MS / 2)
        cache.record("drone", cameraIp, IdentityProbeOutcome.Miss("timeout"))
        assertTrue(cache.confirmed("drone"))
        assertEquals(1, cache.misses("drone"))

        val outcome = AtomicReference<IdentityProbeOutcome>(IdentityProbeOutcome.Success)
        val manager = manager { _, _ -> outcome.get() }
        manager.refresh()
        waitUntil("confirm") { manager.isConfirmed() }
        val networkId = manager.boundNetwork!!.toString()
        outcome.set(IdentityProbeOutcome.Miss("timeout"))
        clock.advance(CameraIdentityCache.TTL_MS)
        manager.refresh()
        waitUntil("first timeout") { manager.identityMisses(networkId) == 1 && manager.identityProbeInFlightCount() == 0 }
        clock.advance(CameraIdentityCache.TTL_MS / 2)
        manager.refresh()
        waitUntil("idle") { manager.identityProbeInFlightCount() == 0 }
        assertTrue(manager.isConfirmed())
        assertEquals(1, manager.identityMisses(networkId))
    }

    @Test
    fun refreshReturnsQuicklyAndConcurrentCallsShareOneInFlightProbe() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val starts = AtomicInteger(0)
        val manager = manager { _, _ ->
            starts.incrementAndGet()
            started.countDown()
            release.await(2, TimeUnit.SECONDS)
            IdentityProbeOutcome.Success
        }
        val began = System.nanoTime()
        manager.refresh()
        val elapsedMs = (System.nanoTime() - began) / 1_000_000L
        assertTrue("refresh blocked for ${elapsedMs}ms", elapsedMs < 50L)
        assertTrue(started.await(1, TimeUnit.SECONDS))
        val workers = (1..8).map {
            thread {
                manager.refresh()
            }
        }
        workers.forEach { it.join(200) }
        assertEquals(1, starts.get())
        assertEquals(1, manager.identityProbeInFlightCount())
        release.countDown()
        waitUntil("confirm after slow probe") { manager.isConfirmed() }
        assertEquals(1, starts.get())
    }

    @Test
    fun pickBestWifiNetworkDoesNotCallProbeSynchronously() {
        val manager = readMain("java/nl/xiro/xplorerv/net/DroneNetworkManager.kt")
        val pick = manager.substringAfter("private fun pickBestWifiNetwork()").substringBefore("private fun applyBind()")
        assertFalse(pick.contains("probeCameraIdentity"))
        assertFalse(pick.contains("identityCache.evaluate"))
        assertFalse(pick.contains("CameraIdentityProbe"))
        assertFalse(pick.contains("openConnection"))
        assertTrue(pick.contains("scheduleIdentityProbe"))
        assertTrue(manager.contains("probeExecutor.execute"))
        val fpv = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvViewModel.kt")
        assertTrue(fpv.contains("app.networkManager.refresh()"))
        val appVm = readMain("java/nl/xiro/xplorerv/ui/AppViewModel.kt")
        assertTrue(appVm.contains("app.networkManager.refresh()"))
    }

    @Test
    fun programmingExceptionsAreNotGenuineMisses() {
        assertFalse(IdentityProbeClassifier.isGenuineNetworkFailure(NetworkOnMainThreadException()))
        assertFalse(IdentityProbeClassifier.isGenuineNetworkFailure(SecurityException("no")))
        assertFalse(IdentityProbeClassifier.isGenuineNetworkFailure(java.util.concurrent.CancellationException("stop")))
        assertTrue(IdentityProbeClassifier.isGenuineNetworkFailure(SocketTimeoutException("timeout")))
        try {
            CameraIdentityProbe.fetch(cameraIp) { _: URL ->
                throw NetworkOnMainThreadException()
            }
            fail("NetworkOnMainThreadException must propagate")
        } catch (_: NetworkOnMainThreadException) {
        }
    }

    @Test
    fun viewModelHttpCallsStayOffTheMainDispatcher() {
        val files = listOf(
            "java/nl/xiro/xplorerv/ui/fpv/FpvViewModel.kt",
            "java/nl/xiro/xplorerv/ui/camera/CameraViewModel.kt",
            "java/nl/xiro/xplorerv/ui/AppViewModel.kt",
            "java/nl/xiro/xplorerv/ui/diagnose/DiagnoseViewModel.kt",
        )
        files.forEach { relative ->
            val source = readMain(relative)
            val lines = source.lines()
            lines.forEachIndexed { index, line ->
                if (line.contains("httpClient.get") || line.contains("httpClient.download") || line.contains("httpClient.getFileList")) {
                    val window = lines.subList((index - 6).coerceAtLeast(0), index + 1).joinToString("\n")
                    assertTrue(
                        "$relative:${index + 1} HTTP must run on Dispatchers.IO\n$window",
                        window.contains("Dispatchers.IO"),
                    )
                }
            }
        }
    }

    private fun assertIgnoredFaultKeepsConfirmed(error: Throwable) {
        val outcome = AtomicReference<Any>(IdentityProbeOutcome.Success)
        val manager = manager { _, _ ->
            when (val current = outcome.get()) {
                is IdentityProbeOutcome -> current
                is Throwable -> throw current
                else -> IdentityProbeOutcome.Success
            }
        }
        manager.refresh()
        waitUntil("confirm") { manager.isConfirmed() }
        val networkId = manager.boundNetwork!!.toString()
        outcome.set(error)
        clock.advance(CameraIdentityCache.TTL_MS)
        manager.refresh()
        waitUntil("fault handled") {
            manager.identityProbeInFlightCount() == 0 &&
                LinkEventLog.snapshot().any { it.reason.contains(error.javaClass.simpleName) }
        }
        assertTrue(manager.isConfirmed())
        assertEquals(0, manager.identityMisses(networkId))
        clock.advance(CameraIdentityCache.TTL_MS)
        manager.refresh()
        waitUntil("second fault handled") { manager.identityProbeInFlightCount() == 0 }
        assertTrue(manager.isConfirmed())
        assertEquals(0, manager.identityMisses(networkId))
        assertEquals(1, LinkEventLog.snapshot().count { it.reason.contains(error.javaClass.simpleName) })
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
}
