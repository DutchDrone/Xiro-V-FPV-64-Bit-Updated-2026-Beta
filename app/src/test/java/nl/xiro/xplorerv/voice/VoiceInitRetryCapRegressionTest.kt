package nl.xiro.xplorerv.voice

import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class VoiceInitRetryCapRegressionTest {
    private lateinit var clock: FakeMonotonicClock
    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 20_000L)
        Clocks.monotonic = clock
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Clocks.resetForTests()
    }

    @Test
    fun stuckInitFailedStopsAfterThreeRetriesUntilTestOrRestart() {
        val factory = AlwaysFailFactory()
        val alerts = newAlerts(factory)
        val settings = AppSettings.defaults()

        repeat(8) {
            alerts.speakPhrase(settings, "Accu 20 procent")
            pumpUntilIdle()
            clock.advance(FlightVoiceAlerts.RETRY_BACKOFF_MS * 8)
        }
        val createsAfterCap = factory.creates.get()
        assertTrue("creates=$createsAfterCap", createsAfterCap <= 4)

        clock.advance(60_000L)
        alerts.speakPhrase(settings, "Accu 15 procent")
        pumpUntilIdle()
        assertEquals(createsAfterCap, factory.creates.get())
        val dutch = alerts.statusMessage(dutch = true)
        val english = alerts.statusMessage(dutch = false)
        assertTrue(dutch, dutch.startsWith("Stem niet beschikbaar:"))
        assertTrue(dutch, dutch.contains("init failed"))
        assertTrue(english, english.contains("init failed"))
        val line = alerts.diagnosticsLine()
        assertTrue(line, line.contains("engine="))
        assertTrue(line, line.contains("onInit=") || line.contains("status="))
        alerts.shutdown()
    }

    private fun newAlerts(factory: VoiceTtsEngineFactory): FlightVoiceAlerts {
        return FlightVoiceAlerts(
            context = app,
            engineFactory = factory,
            audioFocus = SilentFocus(),
            clock = { clock.elapsedRealtime() },
            mainHandler = Handler(Looper.getMainLooper()),
        )
    }

    private fun pumpUntilIdle() {
        val deadline = System.currentTimeMillis() + 2_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun <T> runOffMain(block: suspend () -> T): T {
        val result = AtomicReference<T>()
        val error = AtomicReference<Throwable>()
        val done = CountDownLatch(1)
        thread {
            try {
                result.set(runBlocking { block() })
            } catch (thrown: Throwable) {
                error.set(thrown)
            } finally {
                done.countDown()
            }
        }
        val deadline = System.currentTimeMillis() + 6_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done.count == 0L) break
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        error.get()?.let { throw it }
        return result.get()
    }
}

private class AlwaysFailFactory : VoiceTtsEngineFactory {
    val creates = AtomicInteger(0)
    override fun create(): VoiceTtsEngine {
        creates.incrementAndGet()
        return FailingEngine()
    }
}

private class SilentFocus : VoiceAudioFocus {
    override fun requestDuck() = Unit
    override fun abandon() = Unit
}

private class FailingEngine : VoiceTtsEngine {
    override val enginePackage: String = "fake.tts.fail"
    override fun initialize(onReady: (success: Boolean) -> Unit) {
        onReady(false)
    }
    override fun voices(): List<VoiceCandidate> = emptyList()
    override fun setLanguage(locale: Locale): Int = 0
    override fun setVoiceByName(name: String): Boolean = false
    override fun setSpeechRate(rate: Float) = Unit
    override fun setPitch(pitch: Float) = Unit
    override fun setSpeechAudioAttributes(attributes: android.media.AudioAttributes) = Unit
    override fun speak(text: String, utteranceId: String, volume: Float): Boolean = false
    override fun setProgressListener(listener: VoiceUtteranceListener?) = Unit
    override fun stop() = Unit
    override fun shutdown() = Unit
}
