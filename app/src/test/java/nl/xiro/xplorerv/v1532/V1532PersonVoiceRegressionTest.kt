package nl.xiro.xplorerv.v1532

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import nl.xiro.xplorerv.voice.FlightVoiceAlerts
import nl.xiro.xplorerv.voice.VoiceAudioFocus
import nl.xiro.xplorerv.voice.VoiceCandidate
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
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class V1532PersonVoiceRegressionTest {
    private lateinit var clock: FakeMonotonicClock
    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 20_000L)
        Clocks.monotonic = clock
        app = ApplicationProvider.getApplicationContext()
        UiLanguage.dutch = true
    }

    @After
    fun tearDown() {
        Clocks.resetForTests()
        UiLanguage.dutch = true
    }

    @Test
    fun speakPersonHonorsVoiceAlertsToggleFromDefaults() {
        val defaults = AppSettings.defaults()
        assertTrue(defaults.voiceAlertsEnabled)
        assertFalse(defaults.hitBoxPersonAlert)

        val factory = PersonVoiceFactory()
        val alerts = FlightVoiceAlerts(
            context = app,
            engineFactory = factory,
            audioFocus = PersonVoiceFocus(),
            clock = { clock.elapsedRealtime() },
            mainHandler = Handler(Looper.getMainLooper()),
        )

        alerts.speakPerson(defaults.copy(voiceAlertsEnabled = false, hitBoxPersonAlert = true), dutch = true)
        pump(400)
        assertTrue(factory.latest()?.spoken.orEmpty().isEmpty())
        assertEquals(0, factory.creates.get())

        alerts.speakPerson(defaults, dutch = true)
        pump(400)
        assertTrue(factory.latest()?.spoken.orEmpty().isEmpty())

        alerts.speakPerson(defaults.copy(hitBoxPersonAlert = true), dutch = true)
        pumpUntil(3_000) { factory.latest()?.spoken?.isNotEmpty() == true }
        assertEquals(listOf("Persoon in beeld"), factory.latest()!!.spoken)
        alerts.shutdown()
    }

    private fun pump(ms: Long) {
        val deadline = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun pumpUntil(timeoutMs: Long, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("timed out waiting for person speech", predicate())
    }
}

private class PersonVoiceFactory : VoiceTtsEngineFactory {
    val creates = AtomicInteger(0)
    private var engine: PersonVoiceEngine? = null

    override fun create(): PersonVoiceEngine {
        creates.incrementAndGet()
        return PersonVoiceEngine().also { engine = it }
    }

    fun latest(): PersonVoiceEngine? = engine
}

private class PersonVoiceFocus : VoiceAudioFocus {
    override fun requestDuck() = Unit
    override fun abandon() = Unit
}

private class PersonVoiceEngine : VoiceTtsEngine {
    override val enginePackage: String = "fake.tts"
    val spoken = mutableListOf<String>()
    private var listener: VoiceUtteranceListener? = null

    override fun initialize(onReady: (success: Boolean) -> Unit) {
        onReady(true)
    }

    override fun voices(): List<VoiceCandidate> = listOf(
        VoiceCandidate("nl-nl-x-lfc-local", Locale.forLanguageTag("nl-NL"), features = setOf("female")),
    )

    override fun setLanguage(locale: Locale): Int = TextToSpeech.LANG_AVAILABLE
    override fun setVoiceByName(name: String): Boolean = true
    override fun setSpeechRate(rate: Float) = Unit
    override fun setPitch(pitch: Float) = Unit
    override fun setSpeechAudioAttributes(attributes: android.media.AudioAttributes) = Unit

    override fun speak(text: String, utteranceId: String, volume: Float): Boolean {
        spoken += text
        listener?.onDone(utteranceId)
        return true
    }

    override fun setProgressListener(listener: VoiceUtteranceListener?) {
        this.listener = listener
    }

    override fun stop() = Unit
    override fun shutdown() = Unit
}
