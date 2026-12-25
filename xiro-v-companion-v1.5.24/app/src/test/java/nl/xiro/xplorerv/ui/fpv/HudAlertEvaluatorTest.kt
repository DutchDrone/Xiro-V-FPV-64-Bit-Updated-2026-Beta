package nl.xiro.xplorerv.ui.fpv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HudAlertEvaluatorTest {
    @Test
    fun batteryUnknownStaysNormalMuted() {
        assertEquals(AlertSeverity.NORMAL, HudAlertEvaluator.batterySeverity(null))
        val state = HudAlertEvaluator.evaluate(HudAlertInput(batteryPct = null))
        assertEquals(AlertSeverity.NORMAL, state.battery)
    }

    @Test
    fun batteryWarningAndCriticalThresholds() {
        assertEquals(AlertSeverity.NORMAL, HudAlertEvaluator.batterySeverity(31))
        assertEquals(AlertSeverity.NORMAL, HudAlertEvaluator.batterySeverity(48))
        assertEquals(AlertSeverity.WARNING, HudAlertEvaluator.batterySeverity(30))
        assertEquals(AlertSeverity.WARNING, HudAlertEvaluator.batterySeverity(21))
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(20))
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(8))
        assertTrue(HudAlertEvaluator.batteryShouldBlink(AlertSeverity.CRITICAL))
        assertFalse(HudAlertEvaluator.batteryShouldBlink(AlertSeverity.WARNING))
        assertFalse(HudAlertEvaluator.batteryShouldBlink(AlertSeverity.NORMAL))
        assertFalse(HudAlertEvaluator.batteryShouldBlink(AlertSeverity.CRITICAL, optionsOpen = true))
    }

    @Test
    fun unknownGpsDashDoesNotAlarm() {
        val state = HudAlertEvaluator.evaluate(
            HudAlertInput(gpsHasLiveTelemetry = false, gpsSafe = false, gpsWasLocked = false),
        )
        assertEquals(AlertSeverity.NORMAL, state.gps)
    }

    @Test
    fun lostGpsAfterLockIsCriticalAndUnsafeLiveIsCritical() {
        val lost = HudAlertEvaluator.evaluate(
            HudAlertInput(gpsHasLiveTelemetry = false, gpsWasLocked = true),
        )
        assertEquals(AlertSeverity.CRITICAL, lost.gps)
        val unsafe = HudAlertEvaluator.evaluate(
            HudAlertInput(gpsHasLiveTelemetry = true, gpsSafe = false, gpsWasLocked = true),
        )
        assertEquals(AlertSeverity.CRITICAL, unsafe.gps)
        val ok = HudAlertEvaluator.evaluate(
            HudAlertInput(gpsHasLiveTelemetry = true, gpsSafe = true, gpsWasLocked = true),
        )
        assertEquals(AlertSeverity.NORMAL, ok.gps)
    }

    @Test
    fun firstConnectWithoutVideoStaysNormalUntilLiveWasSeen() {
        val waiting = HudAlertEvaluator.evaluate(
            HudAlertInput(
                playerState = FpvHudFormat.PLAYER_CONNECTING,
                wasLive = false,
                heartbeatOk = null,
            ),
        )
        assertEquals(AlertSeverity.NORMAL, waiting.link)
        assertFalse(waiting.showNoVideo)
    }

    @Test
    fun rtspLostAfterLiveAndHeartbeatLossAreCritical() {
        val lost = HudAlertEvaluator.evaluate(
            HudAlertInput(
                playerState = FpvHudFormat.PLAYER_ERROR,
                playerError = "stall",
                wasLive = true,
            ),
        )
        assertEquals(AlertSeverity.CRITICAL, lost.link)
        assertTrue(lost.showNoVideo)
        val heartbeat = HudAlertEvaluator.evaluate(
            HudAlertInput(
                playerState = FpvHudFormat.PLAYER_LIVE,
                wasLive = true,
                heartbeatOk = false,
            ),
        )
        assertEquals(AlertSeverity.CRITICAL, heartbeat.link)
        val latency = HudAlertEvaluator.evaluate(
            HudAlertInput(
                playerState = FpvHudFormat.PLAYER_LIVE,
                wasLive = true,
                heartbeatOk = true,
                heartbeatLatencyMs = 900L,
            ),
        )
        assertEquals(AlertSeverity.WARNING, latency.link)
        val adaptive = HudAlertEvaluator.evaluate(
            HudAlertInput(
                playerState = FpvHudFormat.PLAYER_LIVE,
                wasLive = true,
                heartbeatOk = true,
                adaptiveSteppedDown = true,
            ),
        )
        assertEquals(AlertSeverity.WARNING, adaptive.link)
    }

    @Test
    fun sdUnknownStaysNormalAndLowSpaceEscalates() {
        val unknown = HudAlertEvaluator.evaluate(HudAlertInput(freeSdBytes = null, maxRecordSeconds = null))
        assertEquals(AlertSeverity.NORMAL, unknown.sd)
        val warn = HudAlertEvaluator.evaluate(HudAlertInput(freeSdBytes = 1_200_000_000L))
        assertEquals(AlertSeverity.WARNING, warn.sd)
        val critical = HudAlertEvaluator.evaluate(HudAlertInput(freeSdBytes = 400_000_000L))
        assertEquals(AlertSeverity.CRITICAL, critical.sd)
        val timeWarn = HudAlertEvaluator.evaluate(HudAlertInput(maxRecordSeconds = 4 * 60L))
        assertEquals(AlertSeverity.WARNING, timeWarn.sd)
        val timeCrit = HudAlertEvaluator.evaluate(HudAlertInput(maxRecordSeconds = 90L))
        assertEquals(AlertSeverity.CRITICAL, timeCrit.sd)
        val missingWhileRec = HudAlertEvaluator.evaluate(
            HudAlertInput(recording = true, freeSdBytes = null),
        )
        assertEquals(AlertSeverity.CRITICAL, missingWhileRec.sd)
    }

    @Test
    fun cameraWriteRejectIsCriticalAndUnconfirmedBytesStayQuiet() {
        val reject = HudAlertEvaluator.evaluate(
            HudAlertInput(lastCommandRejected = true, lastXmlError = "Status=-1"),
        )
        assertEquals(AlertSeverity.CRITICAL, reject.cameraWrite)
        val quiet = HudAlertEvaluator.evaluate(
            HudAlertInput(candidateTempC = 92, candidateVoltage = 1),
        )
        assertEquals(AlertSeverity.NORMAL, quiet.battery)
        assertEquals(AlertSeverity.NORMAL, quiet.cameraWrite)
        assertFalse(quiet.anyCritical)
        val unknownSpeed = HudAlertEvaluator.evaluate(HudAlertInput())
        assertEquals(AlertSeverity.NORMAL, unknownSpeed.link)
        assertFalse(unknownSpeed.anyCritical)
    }
}
