package nl.xiro.xplorerv.voice

import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.BatteryAlertMachine
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.time.FakeMonotonicClock
import nl.xiro.xplorerv.ui.fpv.AlertSeverity
import nl.xiro.xplorerv.ui.fpv.HudAlertEvaluator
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class BatteryWarningRegressionTest {
    private lateinit var clock: FakeMonotonicClock
    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(nowMs = 1_000L)
        Clocks.monotonic = clock
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Clocks.resetForTests()
    }

    @Test
    fun rapidDrainSpeaksEachThresholdDespiteCooldown() {
        val machine = VoiceAlertMachine()
        val spoken = drainSequence(machine)
        assertEquals(
            listOf(
                "Accu 30 procent",
                "Accu 20 procent",
                "Let op, accu kritiek",
                "Let op, accu kritiek",
            ),
            spoken,
        )
    }

    @Test
    fun productionVoicePathSpeaksEachThresholdFromDefaults() {
        val settings = AppSettings.defaults()
        assertTrue(settings.voiceAlertsEnabled)
        assertTrue(settings.batterySoundEnabled)
        assertTrue(settings.batteryVibrateEnabled)
        val engine = ReadyFakeEngine()
        val alerts = FlightVoiceAlerts(
            context = app,
            engineFactory = VoiceTtsEngineFactory { engine },
            audioFocus = NoOpFocus(),
            clock = { clock.elapsedRealtime() },
            mainHandler = Handler(Looper.getMainLooper()),
        )
        drainTimes().forEach { (nowMs, pct) ->
            clock.nowMs = nowMs
            alerts.onSample(settings, battery(nowMs, pct))
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(
            listOf(
                "Accu 30 procent",
                "Accu 20 procent",
                "Let op, accu kritiek",
                "Let op, accu kritiek",
            ),
            engine.spoken,
        )
        alerts.shutdown()
    }

    @Test
    fun hudAndBeepMachinesAgreeOnThirtyAndTwenty() {
        val beep = BatteryAlertMachine()
        beep.onSample(31, stale = false, listening = true)
        val low = beep.onSample(30, stale = false, listening = true)
        val critical = beep.onSample(20, stale = false, listening = true)
        assertEquals(listOf(30), low.map { it.threshold })
        assertEquals(listOf(20), critical.map { it.threshold })
        assertEquals(AlertSeverity.WARNING, HudAlertEvaluator.batterySeverity(30))
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(20))
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(15))
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(10))
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(9))
    }

    @Test
    fun staleTelemetryDoesNotSpeakOrConsumeThresholds() {
        val machine = VoiceAlertMachine()
        machine.onSample(battery(1_000, 31))
        val stale = machine.onSample(
            VoiceAlertSample(nowMs = 2_000, dutch = true, batteryFresh = false, batteryPct = 20),
        )
        assertTrue(stale.isEmpty())
        val spoken = machine.onSample(battery(3_000, 30))
        assertEquals("Accu 30 procent", spoken.single().phrase)
    }

    @Test
    fun resetStartsANewSession() {
        val machine = VoiceAlertMachine()
        machine.onSample(battery(1_000, 31))
        assertEquals("Accu 30 procent", machine.onSample(battery(2_000, 30)).single().phrase)
        machine.reset()
        machine.onSample(battery(3_000, 31))
        assertEquals("Accu 30 procent", machine.onSample(battery(4_000, 30)).single().phrase)
    }

    @Test
    fun disabledVoicePreferenceStaysSilent() {
        val settings = AppSettings.defaults().copy(voiceAlertsEnabled = false)
        val engine = ReadyFakeEngine()
        val alerts = FlightVoiceAlerts(
            context = app,
            engineFactory = VoiceTtsEngineFactory { engine },
            audioFocus = NoOpFocus(),
            clock = { clock.elapsedRealtime() },
            mainHandler = Handler(Looper.getMainLooper()),
        )
        alerts.onSample(settings, battery(1_000, 31))
        alerts.onSample(settings, battery(2_000, 30))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(engine.spoken.isEmpty())
        assertFalse(settings.voiceAlertsEnabled)
        assertTrue(AppSettings.defaults().batterySoundEnabled)
        alerts.shutdown()
    }

    private fun drainSequence(machine: VoiceAlertMachine): List<String> {
        val spoken = mutableListOf<String>()
        drainTimes().forEach { (nowMs, pct) ->
            spoken += machine.onSample(battery(nowMs, pct)).map { it.phrase }
        }
        return spoken
    }

    private fun drainTimes(): List<Pair<Long, Int>> = listOf(
        1_000L to 31,
        2_000L to 30,
        7_000L to 20,
        12_000L to 15,
        17_000L to 10,
        38_000L to 9,
    )

    private fun battery(nowMs: Long, pct: Int) = VoiceAlertSample(
        nowMs = nowMs,
        dutch = true,
        batteryFresh = true,
        batteryPct = pct,
    )
}

private class ReadyFakeEngine : VoiceTtsEngine {
    override val enginePackage: String = "fake.tts"
    val spoken = mutableListOf<String>()
    private var ready = false

    override fun initialize(onReady: (success: Boolean) -> Unit) {
        ready = true
        onReady(true)
    }

    override fun voices(): List<VoiceCandidate> = emptyList()
    override fun setLanguage(locale: java.util.Locale): Int = android.speech.tts.TextToSpeech.LANG_AVAILABLE
    override fun setVoiceByName(name: String): Boolean = false
    override fun setSpeechRate(rate: Float) = Unit
    override fun setPitch(pitch: Float) = Unit
    override fun setSpeechAudioAttributes(attributes: android.media.AudioAttributes) = Unit
    override fun speak(text: String, utteranceId: String, volume: Float): Boolean {
        spoken += text
        return true
    }
    override fun setProgressListener(listener: VoiceUtteranceListener?) = Unit
    override fun stop() = Unit
    override fun shutdown() {
        ready = false
    }
}

private class NoOpFocus : VoiceAudioFocus {
    override fun requestDuck() = Unit
    override fun abandon() = Unit
}
