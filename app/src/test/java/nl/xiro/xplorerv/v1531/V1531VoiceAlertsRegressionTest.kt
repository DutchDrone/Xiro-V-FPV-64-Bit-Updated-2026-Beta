package nl.xiro.xplorerv.v1531

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.diag.UnifiedLogExport
import nl.xiro.xplorerv.diag.UnifiedLogInput
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import nl.xiro.xplorerv.voice.FlightVoiceAlerts
import nl.xiro.xplorerv.voice.VoiceAudioFocus
import nl.xiro.xplorerv.voice.VoiceCandidate
import nl.xiro.xplorerv.voice.VoiceEngineState
import nl.xiro.xplorerv.voice.VoiceTtsEngine
import nl.xiro.xplorerv.voice.VoiceTtsEngineFactory
import nl.xiro.xplorerv.voice.VoiceUtteranceListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class V1531VoiceAlertsRegressionTest {
    private lateinit var clock: FakeMonotonicClock
    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 20_000L)
        Clocks.monotonic = clock
        app = ApplicationProvider.getApplicationContext()
        UiLanguage.dutch = true
        val defaults = AppSettings.defaults()
        assertTrue(defaults.voiceAlertsEnabled)
        assertEquals(80, defaults.voiceVolumePct)
        assertEquals(0.90f, defaults.voiceSpeechRate)
        assertEquals("", defaults.voiceName)
    }

    @After
    fun tearDown() {
        Clocks.resetForTests()
        UiLanguage.dutch = true
    }

    @Test
    fun concurrentTestAndLoadCreatesExactlyOneEngineAndSpeaksOnce() {
        val factory = RecordingFactory { FakeVoiceTtsEngine(autoCompleteInit = false) }
        val focus = FakeVoiceAudioFocus()
        val alerts = newAlerts(factory, focus)
        val settings = AppSettings.defaults()
        val start = CountDownLatch(1)
        val done = CountDownLatch(2)
        val voices = AtomicReference<List<VoiceCandidate>>(emptyList())
        val error = AtomicReference<Throwable>()

        thread {
            try {
                start.await(2, TimeUnit.SECONDS)
                runBlocking { alerts.testAwait(settings, dutch = true) }
            } catch (thrown: Throwable) {
                error.compareAndSet(null, thrown)
            } finally {
                done.countDown()
            }
        }
        thread {
            try {
                start.await(2, TimeUnit.SECONDS)
                voices.set(runBlocking { alerts.availableVoices(dutch = true) })
            } catch (thrown: Throwable) {
                error.compareAndSet(null, thrown)
            } finally {
                done.countDown()
            }
        }

        start.countDown()
        pumpUntil(2_000) { factory.creates.get() == 1 && factory.latest()?.initStarted == true }
        factory.latest()!!.completeInit(true)
        pumpUntil(4_000) { done.count == 0L }
        error.get()?.let { throw it }

        assertEquals(1, factory.creates.get())
        assertEquals(listOf("Spraakmelding test. Verbinding hersteld."), factory.latest()!!.spoken)
        assertTrue(voices.get().isNotEmpty())
        alerts.shutdown()
    }

    @Test
    fun loadBeforeInitReturnsVoicesAfterInit() {
        val factory = RecordingFactory { FakeVoiceTtsEngine(autoCompleteInit = false) }
        val alerts = newAlerts(factory, FakeVoiceAudioFocus())
        val loaded = AtomicReference<List<VoiceCandidate>?>(null)
        val done = CountDownLatch(1)
        thread {
            loaded.set(runBlocking { alerts.availableVoices(dutch = true) })
            done.countDown()
        }
        pumpUntil(2_000) { factory.latest()?.initStarted == true }
        assertEquals(null, loaded.get())
        assertTrue(factory.latest()!!.voices().isEmpty())
        factory.latest()!!.completeInit(true)
        pumpUntil(4_000) { done.count == 0L }
        val voices = loaded.get().orEmpty()
        assertTrue(voices.any { it.name == "nl-nl-x-lfc-local" })
        alerts.shutdown()
    }

    @Test
    fun slowInitStillSpeaksAfterThreeSeconds() {
        val factory = RecordingFactory { FakeVoiceTtsEngine(autoCompleteInit = false) }
        val alerts = newAlerts(factory, FakeVoiceAudioFocus())
        val settings = AppSettings.defaults()
        val status = AtomicReference<String>()
        val done = CountDownLatch(1)
        thread {
            status.set(runBlocking { alerts.testAwait(settings, dutch = true) })
            done.countDown()
        }
        pumpUntil(2_000) { factory.latest()?.initStarted == true }
        val started = System.currentTimeMillis()
        while (System.currentTimeMillis() - started < 3_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(factory.latest()!!.spoken.isEmpty())
        factory.latest()!!.completeInit(true)
        pumpUntil(4_000) { done.count == 0L }
        assertEquals(listOf("Spraakmelding test. Verbinding hersteld."), factory.latest()!!.spoken)
        assertTrue(status.get().orEmpty().startsWith("Spraak klaar:"))
        alerts.shutdown()
    }

    @Test
    fun initFailureThenRetrySucceedsAfterBackoff() {
        val factory = RecordingFactory { index ->
            FakeVoiceTtsEngine(autoCompleteInit = true, initSucceeds = index > 1)
        }
        val alerts = newAlerts(factory, FakeVoiceAudioFocus())
        val settings = AppSettings.defaults()
        val first = runOffMain { alerts.testAwait(settings, dutch = true) }
        assertEquals(VoiceEngineState.Failed, alerts.state)
        assertTrue(first.startsWith("Stem niet beschikbaar:"))
        assertEquals(1, factory.creates.get())

        val blocked = runOffMain { alerts.testAwait(settings, dutch = true) }
        assertEquals(1, factory.creates.get())
        assertTrue(blocked.startsWith("Stem niet beschikbaar:"))

        clock.advance(FlightVoiceAlerts.RETRY_BACKOFF_MS)
        val second = runOffMain { alerts.testAwait(settings, dutch = true) }
        assertEquals(2, factory.creates.get())
        assertEquals(VoiceEngineState.Ready, alerts.state)
        assertEquals(listOf("Spraakmelding test. Verbinding hersteld."), factory.latest()!!.spoken)
        assertTrue(second.startsWith("Spraak klaar:"))
        alerts.shutdown()
    }

    @Test
    fun missingLanguageFallsBackAndStillSpeaks() {
        val factory = RecordingFactory {
            FakeVoiceTtsEngine(
                autoCompleteInit = true,
                missingLanguages = setOf("nl"),
            )
        }
        val alerts = newAlerts(factory, FakeVoiceAudioFocus())
        val settings = AppSettings.defaults()
        val status = runOffMain { alerts.testAwait(settings, dutch = true) }
        val engine = factory.latest()!!
        assertEquals(listOf("Spraakmelding test. Verbinding hersteld."), engine.spoken)
        assertTrue(engine.languageAttempts.contains(Locale.forLanguageTag("nl-NL")))
        assertTrue(engine.languageAttempts.size >= 2)
        assertTrue(alerts.diagnosticsLine().contains("fallback=default"))
        assertTrue(status.startsWith("Spraak klaar:"))
        alerts.shutdown()
    }

    @Test
    fun audioFocusIsAbandonedAfterDoneAndError() {
        val factory = RecordingFactory { FakeVoiceTtsEngine(autoCompleteInit = true) }
        val focus = FakeVoiceAudioFocus()
        val alerts = newAlerts(factory, focus)
        val settings = AppSettings.defaults()
        runOffMain { alerts.testAwait(settings, dutch = true) }
        assertEquals(1, focus.requests.get())
        assertEquals(0, focus.abandons.get())
        factory.latest()!!.finishUtterance(error = false)
        pumpUntil(2_000) { focus.abandons.get() == 1 }
        assertEquals(1, focus.abandons.get())

        runOffMain { alerts.testAwait(settings, dutch = true) }
        assertEquals(2, focus.requests.get())
        factory.latest()!!.finishUtterance(error = true)
        pumpUntil(2_000) { focus.abandons.get() == 2 }
        assertEquals(2, focus.abandons.get())
        alerts.shutdown()
    }

    @Test
    fun diagnosticsLineIsPresentInUnifiedExport() {
        val factory = RecordingFactory { FakeVoiceTtsEngine(autoCompleteInit = true) }
        val alerts = newAlerts(factory, FakeVoiceAudioFocus())
        runOffMain { alerts.availableVoices(dutch = true) }
        val line = alerts.diagnosticsLine()
        assertTrue(line.startsWith("voice:"))
        assertTrue(line.contains("engine=fake.tts"))
        assertTrue(line.contains("init=Ready"))
        assertTrue(line.contains("voices="))
        assertTrue(line.contains("lastError="))
        val report = UnifiedLogExport.render(
            UnifiedLogInput(
                generatedAtMs = 1_735_171_200_000L,
                versionName = "1.5.31",
                versionCode = 37,
                packageName = "nl.xiro.xplorerv",
                deviceManufacturer = "Robolectric",
                deviceModel = "test",
                sdkInt = 34,
                settings = AppSettings.defaults(),
                wifiDbm = -27,
                wifiMbps = 144,
                wifiChannel = 6,
                wifiFrequencyMhz = 2437,
                wifiLockAcquired = true,
                wifiBound = true,
                bindState = "CONFIRMED",
                rtspTransport = "TCP",
                videoWidth = 640,
                videoHeight = 360,
                fps = 30f,
                kbps = 2000,
                sdpAsKbps = 2000,
                cmd3002 = "<Cmd>3002</Cmd>",
                cmd3014 = "<Cmd>3014</Cmd>",
                liveSize2010 = "3",
                liveBitrate2014 = "563",
                sdFree = "7131168768",
                cameraWrites = "cmd=2014 requested=563",
                linkEvents = "rtsp info: live",
                udp = Udp6800LiveSnapshot(),
                tcpStats = emptyList(),
                tcpBytesSent = 0,
                udpBytesSent = 0,
                voiceDiagnostics = line,
            ),
            gpsRedacted = true,
        )
        assertTrue(report.contains(line))
        val advanced = readMain("java/nl/xiro/xplorerv/ui/meer/AdvancedScreen.kt")
        assertFalse(advanced.contains("loadVoices()\n                    app.voiceAlerts.test"))
        assertTrue(advanced.contains("testAwait"))
        assertTrue(advanced.contains("advanced-voice-status"))
        val en = readMain("res/values/strings.xml")
        val nl = readMain("res/values-nl/strings.xml")
        assertTrue(en.contains("Voice ready:"))
        assertTrue(en.contains("Voice unavailable:"))
        assertTrue(nl.contains("Spraak klaar:"))
        assertTrue(nl.contains("Stem niet beschikbaar:") || nl.contains("Spraak niet beschikbaar:"))
        alerts.shutdown()
    }

    private fun newAlerts(
        factory: VoiceTtsEngineFactory,
        focus: VoiceAudioFocus,
    ): FlightVoiceAlerts {
        return FlightVoiceAlerts(
            context = app,
            engineFactory = factory,
            audioFocus = focus,
            clock = { clock.elapsedRealtime() },
            mainHandler = Handler(Looper.getMainLooper()),
        )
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
        pumpUntil(6_000) { done.count == 0L }
        error.get()?.let { throw it }
        return result.get()
    }

    private fun pumpUntil(timeoutMs: Long, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("timed out waiting for voice engine", predicate())
    }

    private fun readMain(relative: String): String {
        val candidates = listOf(
            java.io.File("src/main/$relative"),
            java.io.File("app/src/main/$relative"),
        )
        return candidates.first { it.isFile }.readText()
    }
}

private class RecordingFactory(
    private val builder: (Int) -> FakeVoiceTtsEngine,
) : VoiceTtsEngineFactory {
    val creates = AtomicInteger(0)
    private val engines = mutableListOf<FakeVoiceTtsEngine>()

    override fun create(): FakeVoiceTtsEngine {
        val engine = builder(creates.incrementAndGet())
        synchronized(engines) { engines += engine }
        return engine
    }

    fun latest(): FakeVoiceTtsEngine? = synchronized(engines) { engines.lastOrNull() }
}

private class FakeVoiceAudioFocus : VoiceAudioFocus {
    val requests = AtomicInteger(0)
    val abandons = AtomicInteger(0)

    override fun requestDuck() {
        requests.incrementAndGet()
    }

    override fun abandon() {
        abandons.incrementAndGet()
    }
}

private class FakeVoiceTtsEngine(
    private val autoCompleteInit: Boolean,
    private val initSucceeds: Boolean = true,
    private val missingLanguages: Set<String> = emptySet(),
) : VoiceTtsEngine {
    override val enginePackage: String = "fake.tts"
    val spoken = mutableListOf<String>()
    val languageAttempts = mutableListOf<Locale>()
    var initStarted = false
        private set
    var voicesBeforeReady = false
        private set
    private var ready = false
    private var initCallback: ((Boolean) -> Unit)? = null
    private var listener: VoiceUtteranceListener? = null
    private var lastUtteranceId: String = ""

    private val catalog = listOf(
        VoiceCandidate("nl-nl-x-lfc-local", Locale.forLanguageTag("nl-NL"), features = setOf("female")),
        VoiceCandidate("en-us-x-sfg-local", Locale.US, features = setOf("female")),
    )

    override fun initialize(onReady: (success: Boolean) -> Unit) {
        initStarted = true
        initCallback = onReady
        if (autoCompleteInit) {
            completeInit(initSucceeds)
        }
    }

    fun completeInit(success: Boolean) {
        ready = success
        initCallback?.invoke(success)
    }

    override fun voices(): List<VoiceCandidate> {
        if (!ready) {
            voicesBeforeReady = true
            return emptyList()
        }
        return catalog
    }

    override fun setLanguage(locale: Locale): Int {
        languageAttempts += locale
        return if (missingLanguages.any { locale.language.equals(it, ignoreCase = true) }) {
            TextToSpeech.LANG_NOT_SUPPORTED
        } else {
            TextToSpeech.LANG_AVAILABLE
        }
    }

    override fun setVoiceByName(name: String): Boolean = catalog.any { it.name == name }

    override fun setSpeechRate(rate: Float) = Unit

    override fun setPitch(pitch: Float) = Unit

    override fun setSpeechAudioAttributes(attributes: android.media.AudioAttributes) = Unit

    override fun speak(text: String, utteranceId: String, volume: Float): Boolean {
        lastUtteranceId = utteranceId
        spoken += text
        return true
    }

    override fun setProgressListener(listener: VoiceUtteranceListener?) {
        this.listener = listener
    }

    fun finishUtterance(error: Boolean) {
        if (error) listener?.onError(lastUtteranceId) else listener?.onDone(lastUtteranceId)
    }

    override fun stop() = Unit

    override fun shutdown() {
        ready = false
    }
}
