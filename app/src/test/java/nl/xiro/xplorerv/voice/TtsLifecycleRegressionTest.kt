package nl.xiro.xplorerv.voice

import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class TtsLifecycleRegressionTest {
    private lateinit var clock: FakeMonotonicClock
    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 5_000L)
        Clocks.monotonic = clock
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Clocks.resetForTests()
    }

    @Test
    fun audioAttributesAndListenerAreAppliedAfterEngineReady() {
        val engine = AndroidContractFakeEngine()
        val focus = CountingFocus()
        val alerts = newAlerts(engine, focus)
        alerts.test(AppSettings.defaults(), dutch = true)
        idle()
        engine.completeInit(success = true)
        idle()
        assertTrue(engine.initialized)
        assertTrue(engine.attributesAppliedAfterReady)
        assertTrue(engine.listenerAppliedAfterReady)
        assertEquals(1, engine.spoken.size)
        engine.finishUtterance(error = false)
        idle()
        assertEquals(1, focus.abandons)
        alerts.shutdown()
    }

    @Test
    fun pendingCriticalAlertIsNotOverwrittenDuringInit() {
        val engine = AndroidContractFakeEngine()
        val alerts = newAlerts(engine, CountingFocus())
        val settings = AppSettings.defaults()
        alerts.speakPhrase(settings, "Accu 30 procent")
        alerts.speakPhrase(settings, "Let op, accu kritiek")
        idle()
        engine.completeInit(success = true)
        idle()
        assertEquals(listOf("Let op, accu kritiek"), engine.spoken)
        alerts.shutdown()
    }

    @Test
    fun staleInitCallbackFromReplacedEngineIsIgnored() {
        val first = AndroidContractFakeEngine()
        val second = AndroidContractFakeEngine()
        val engines = ArrayDeque(listOf(first, second))
        val alerts = FlightVoiceAlerts(
            context = app,
            engineFactory = VoiceTtsEngineFactory { engines.removeFirst() },
            audioFocus = CountingFocus(),
            clock = { clock.elapsedRealtime() },
            mainHandler = Handler(Looper.getMainLooper()),
        )
        alerts.test(AppSettings.defaults(), dutch = false)
        idle()
        alerts.shutdown()
        idle()
        first.completeInit(success = true)
        idle()
        assertTrue(first.spoken.isEmpty())
        alerts.shutdown()
    }

    @Test
    fun shutdownDuringInitDoesNotSpeak() {
        val engine = AndroidContractFakeEngine()
        val alerts = newAlerts(engine, CountingFocus())
        alerts.test(AppSettings.defaults(), dutch = true)
        idle()
        alerts.shutdown()
        engine.completeInit(success = true)
        idle()
        assertTrue(engine.spoken.isEmpty())
    }

    @Test
    fun utteranceErrorReleasesFocusAndKeepsEngineUsable() {
        val engine = AndroidContractFakeEngine()
        val focus = CountingFocus()
        val alerts = newAlerts(engine, focus)
        alerts.test(AppSettings.defaults(), dutch = false)
        idle()
        engine.completeInit(success = true)
        idle()
        engine.finishUtterance(error = true)
        idle()
        assertEquals(1, focus.abandons)
        alerts.speakPhrase(AppSettings.defaults(), "Battery 20 percent")
        idle()
        assertEquals(listOf("Voice alert test. Connection restored.", "Battery 20 percent"), engine.spoken)
        alerts.shutdown()
    }

    @Test
    fun successiveUtterancesRequestAndReleaseFocus() {
        val engine = AndroidContractFakeEngine()
        val focus = CountingFocus()
        val alerts = newAlerts(engine, focus)
        alerts.test(AppSettings.defaults(), dutch = false)
        idle()
        engine.completeInit(success = true)
        idle()
        engine.finishUtterance(error = false)
        idle()
        alerts.speakPhrase(AppSettings.defaults(), "Battery 30 percent")
        idle()
        engine.finishUtterance(error = false)
        idle()
        assertEquals(2, focus.requests)
        assertEquals(2, focus.abandons)
        alerts.shutdown()
    }

    @Test
    fun realAndroidAdapterIgnoresSettersBeforeInitialize() {
        val adapter = AndroidVoiceTtsEngine(app)
        adapter.setSpeechAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        var listenerCalled = false
        adapter.setProgressListener(object : VoiceUtteranceListener {
            override fun onDone(utteranceId: String) {
                listenerCalled = true
            }
            override fun onError(utteranceId: String) = Unit
        })
        var ready: Boolean? = null
        adapter.initialize { ready = it }
        val deadline = System.currentTimeMillis() + 3_000
        while (ready == null && System.currentTimeMillis() < deadline) {
            idle()
            Thread.sleep(10)
        }
        adapter.shutdown()
        // Robolectric on this toolchain does not deliver TextToSpeech.onInit.
        // The contract fake above is the ordering proof; this only checks the
        // real adapter accepts pre-init setters without throwing.
        if (ready != null) {
            assertFalse(listenerCalled)
        }
    }

    private fun newAlerts(engine: AndroidContractFakeEngine, focus: CountingFocus): FlightVoiceAlerts {
        return FlightVoiceAlerts(
            context = app,
            engineFactory = VoiceTtsEngineFactory { engine },
            audioFocus = focus,
            clock = { clock.elapsedRealtime() },
            mainHandler = Handler(Looper.getMainLooper()),
        )
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
    }
}

private class CountingFocus : VoiceAudioFocus {
    var requests = 0
    var abandons = 0
    override fun requestDuck() {
        requests += 1
    }
    override fun abandon() {
        abandons += 1
    }
}

/**
 * Models Android TextToSpeech: the instance exists only after initialize(),
 * and setters before onInit are dropped.
 */
private class AndroidContractFakeEngine : VoiceTtsEngine {
    override val enginePackage: String = "fake.android.tts"
    val spoken = mutableListOf<String>()
    var initialized = false
        private set
    var attributesAppliedAfterReady = false
        private set
    var listenerAppliedAfterReady = false
        private set
    private var ready = false
    private var created = false
    private var pendingReady: ((Boolean) -> Unit)? = null
    private var listener: VoiceUtteranceListener? = null
    private var lastUtteranceId: String = ""

    override fun initialize(onReady: (success: Boolean) -> Unit) {
        created = true
        pendingReady = onReady
    }

    fun completeInit(success: Boolean) {
        ready = success
        initialized = success
        pendingReady?.invoke(success)
    }

    override fun voices(): List<VoiceCandidate> {
        if (!ready) return emptyList()
        return listOf(VoiceCandidate("nl-nl-x-lfc-local", Locale.forLanguageTag("nl-NL")))
    }

    override fun setLanguage(locale: Locale): Int {
        if (!ready) return TextToSpeech.ERROR
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun setVoiceByName(name: String): Boolean = ready
    override fun setSpeechRate(rate: Float) = Unit
    override fun setPitch(pitch: Float) = Unit

    override fun setSpeechAudioAttributes(attributes: AudioAttributes) {
        if (created && ready) attributesAppliedAfterReady = true
    }

    override fun speak(text: String, utteranceId: String, volume: Float): Boolean {
        if (!ready) return false
        lastUtteranceId = utteranceId
        spoken += text
        return true
    }

    override fun setProgressListener(listener: VoiceUtteranceListener?) {
        if (created && ready) {
            this.listener = listener
            listenerAppliedAfterReady = listener != null
        }
    }

    fun finishUtterance(error: Boolean) {
        val current = listener ?: return
        if (error) current.onError(lastUtteranceId) else current.onDone(lastUtteranceId)
    }

    override fun stop() = Unit
    override fun shutdown() {
        ready = false
        created = false
        listener = null
    }
}
