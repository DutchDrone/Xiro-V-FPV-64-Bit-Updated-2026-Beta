package nl.xiro.xplorerv.net

import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.ui.AppViewModel
import nl.xiro.xplorerv.ui.fpv.FpvViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class ConnectFlowMainThreadRegressionTest {
    @Test
    fun droneConnectCallbacksAndRefreshStayOffTheMainLooper() {
        val manager = readMain("java/nl/xiro/xplorerv/net/DroneNetworkManager.kt")
        val wait = readMain("java/nl/xiro/xplorerv/net/DroneConfirmWait.kt")
        val fpv = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvViewModel.kt")
        val appVm = readMain("java/nl/xiro/xplorerv/ui/AppViewModel.kt")
        val holder = readMain("java/nl/xiro/xplorerv/net/RtspSessionHolder.kt")
        val app = readMain("java/nl/xiro/xplorerv/XiroApp.kt")
        val activity = readMain("java/nl/xiro/xplorerv/MainActivity.kt")

        assertTrue(
            "requestNetwork callbacks run on the caller thread; start() is on Main",
            manager.contains("HandlerThread") || manager.contains("callbackHandler") || manager.contains("networkCallbackHandler"),
        )
        assertTrue(
            manager.contains("registerNetworkCallback") &&
                (manager.contains("callbackHandler") || manager.contains("networkCallbackHandler") || manager.contains("Handler(")),
        )
        assertFalse(
            "DroneConfirmWait.refresh on Main blocks confirm",
            wait.contains("manager.refresh()"),
        )
        val watch = fpv.substringAfter("fun startRtspWatch()").substringBefore("private fun startStreamAlertWatch")
        assertFalse(watch.contains("app.networkManager.refresh()"))
        val shouldRun = fpv.substringAfter("private fun shouldRunRtsp()").substringBefore("fun ")
        assertFalse(shouldRun.contains("app.networkManager.refresh()"))
        assertTrue(appVm.contains("Dispatchers.IO"))
        val refreshWifi = appVm.substringAfter("fun refreshWifi()").substringBefore("fun ")
        assertFalse(refreshWifi.contains("app.networkManager.refresh()"))
        val start = holder.substringAfter("fun start(").substringBefore("fun lastRenderedFrameAt")
        assertFalse(start.contains("networkManager.refresh()"))
        assertTrue(app.contains("StrictMode") || activity.contains("StrictMode"))
        assertTrue((app + activity).contains("detectNetwork"))
    }

    @Test
    fun connectFlowMainLooperWatchdogKeepsTicking() {
        assertSame(Looper.getMainLooper(), Looper.myLooper())
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val ticks = AtomicInteger(0)
        val stalled = java.util.concurrent.atomic.AtomicBoolean(false)
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val handler = Handler(Looper.getMainLooper())
        val watchdog = kotlin.concurrent.thread(name = "main-watchdog", isDaemon = true) {
            while (running.get()) {
                val done = java.util.concurrent.CountDownLatch(1)
                handler.post {
                    ticks.incrementAndGet()
                    done.countDown()
                }
                if (!done.await(400, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    stalled.set(true)
                }
                Thread.sleep(30)
            }
        }

        val appVm = AppViewModel(app)
        val fpv = FpvViewModel(app)
        appVm.refreshWifi()
        fpv.setActivityStarted(true)
        fpv.setFlyTabVisible(true)
        fpv.startRtspWatch()
        fpv.syncRtsp()

        val deadline = System.currentTimeMillis() + 1_500L
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        running.set(false)
        watchdog.join(1_000)
        assertTrue("watchdog ticks=${ticks.get()}", ticks.get() >= 10)
        assertFalse("main looper stalled during drone connect flow", stalled.get())
    }

    private fun readMain(relative: String): String {
        val candidates = listOf(
            File("src/main/$relative"),
            File("app/src/main/$relative"),
        )
        return candidates.first { it.isFile }.readText()
    }
}
