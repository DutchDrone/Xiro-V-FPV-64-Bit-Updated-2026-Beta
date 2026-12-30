package nl.xiro.xplorerv.voice

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.DamSquareFrames
import nl.xiro.xplorerv.telemetry.DecodeResult
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.fpv.FpvUiState
import nl.xiro.xplorerv.ui.fpv.FpvViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class BatterySessionRegressionTest {
    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.batteryAlerts.resetSession()
        app.voiceAlerts.resetSession()
        idle()
    }

    @After
    fun tearDown() {
        app.udp6800Listener.stop()
    }

    @Test
    fun tabAwayBatteryDropAnnouncesTwentyOnce() {
        val vm = FpvViewModel(app)
        val voice = appVoiceMachine()
        sample(voice, 1_000, 31)
        app.batteryAlerts.onSample(31, stale = false, listening = true)

        vm.startUdp6800()
        app.flightSafety.finishSession()
        idle()

        val beeps = app.batteryAlerts.onSample(18, stale = false, listening = true)
        assertEquals(1, beeps.count { it.threshold == 20 })
        assertEquals(listOf("Accu 20 procent"), sample(voice, 2_000, 18))
        tick(18)
    }

    @Test
    fun reconnectAtSameLevelDoesNotRepeat() {
        val vm = FpvViewModel(app)
        val voice = appVoiceMachine()
        sample(voice, 1_000, 31)
        assertEquals(listOf("Accu 30 procent"), sample(voice, 2_000, 30))
        app.batteryAlerts.onSample(31, stale = false, listening = true)
        assertEquals(listOf(30), app.batteryAlerts.onSample(30, stale = false, listening = true).map { it.threshold })

        vm.startUdp6800()
        idle()
        assertTrue(sample(voice, 3_000, 30).isEmpty())
        assertTrue(app.batteryAlerts.onSample(30, stale = false, listening = true).isEmpty())
    }

    @Test
    fun twentyTwentyOneOscillationDoesNotRepeat() {
        val voice = VoiceAlertMachine()
        sample(voice, 1_000, 31)
        sample(voice, 2_000, 30)
        assertEquals(listOf("Accu 20 procent"), sample(voice, 21_000, 20))
        sample(voice, 22_000, 21)
        assertTrue(sample(voice, 41_000, 20).isEmpty())
    }

    @Test
    fun batterySwapRearmsThirtyPercent() {
        val voice = VoiceAlertMachine()
        sample(voice, 1_000, 31)
        assertEquals(listOf("Accu 30 procent"), sample(voice, 2_000, 30))
        sample(voice, 3_000, 80)
        assertEquals(listOf("Accu 30 procent"), sample(voice, 4_000, 30))
    }

    private fun appVoiceMachine(): VoiceAlertMachine {
        val field = FlightVoiceAlerts::class.java.getDeclaredField("machine")
        field.isAccessible = true
        return field.get(app.voiceAlerts) as VoiceAlertMachine
    }

    private fun sample(voice: VoiceAlertMachine, nowMs: Long, pct: Int): List<String> {
        return voice.onSample(
            VoiceAlertSample(
                nowMs = nowMs,
                dutch = true,
                batteryFresh = true,
                batteryPct = pct,
            ),
        ).map { it.phrase }
    }

    private fun tick(pct: Int) {
        val decoded = XiroTelemetryDecoder.decode(DamSquareFrames.valid(batteryPct = pct))
        val frame = (decoded as DecodeResult.Ok).frame
        app.flightSafety.onTick(
            settings = AppSettings.defaults(),
            state = FpvUiState(
                udp6800 = Udp6800LiveSnapshot(
                    listening = true,
                    stale = false,
                    lastFrame = frame,
                ),
            ),
            playerState = "Live",
            playerError = null,
            wasLive = true,
            reconnectAttempt = 0,
            rssiDbm = -50,
            adaptiveSteppedDown = false,
            nowMs = 5_000L,
        )
        idle()
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
    }
}
