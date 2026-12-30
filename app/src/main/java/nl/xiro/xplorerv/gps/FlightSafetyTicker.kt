package nl.xiro.xplorerv.gps

import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.telemetry.BatteryThresholds
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import nl.xiro.xplorerv.ui.fpv.FpvUiState
import nl.xiro.xplorerv.voice.VoiceAlertSample

class FlightSafetyTicker(private val app: XiroApp) {
    private val session = FlightSessionTracker()
    private val speed = nl.xiro.xplorerv.telemetry.GpsSpeedCalculator()
    private var wasRecording = false
    private var userStopRequested = false
    private val gpsSaveExecutor = java.util.concurrent.ThreadPoolExecutor(
        1,
        1,
        0L,
        java.util.concurrent.TimeUnit.MILLISECONDS,
        java.util.concurrent.ArrayBlockingQueue(8),
        { runnable -> Thread(runnable, "xiro-gps-save").apply { isDaemon = true } },
        java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy(),
    )

    fun markUserRecordStop() {
        userStopRequested = true
    }

    fun markUserRecordStart() {
        userStopRequested = false
    }

    fun onTick(
        settings: AppSettings,
        state: FpvUiState,
        playerState: String,
        playerError: String?,
        wasLive: Boolean,
        reconnectAttempt: Int,
        rssiDbm: Int?,
        adaptiveSteppedDown: Boolean,
        nowMs: Long = nl.xiro.xplorerv.time.Clocks.elapsedRealtime(),
    ) {
        runCatching {
            val live = state.udp6800
            val frame = live.lastFrame?.takeIf { live.listening && !live.stale }
            val coordsValid = frame != null &&
                frame.latitude.isFinite() &&
                frame.longitude.isFinite() &&
                XiroTelemetryDecoder.saneAircraft(frame.latitude, frame.longitude)
            val gpsSafe = app.gpsFixSafety.evaluate(live, nowMs)
            val batteryFresh = frame?.candidateBatteryPct != null
            val batteryPct = frame?.candidateBatteryPct
            val playerLive = playerState == FpvHudFormat.PLAYER_LIVE || playerState == "Live"
            val playerLost = playerError != null ||
                playerState == FpvHudFormat.PLAYER_ERROR ||
                playerState == FpvHudFormat.PLAYER_ENDED ||
                playerState == FpvHudFormat.PLAYER_FROZEN
            val unexpectedStop = wasRecording && !state.recordingGuess && !userStopRequested
            if (!state.recordingGuess) {
                wasRecording = false
            } else {
                wasRecording = true
                userStopRequested = false
            }
            val sample = VoiceAlertSample(
                nowMs = nowMs,
                dutch = UiLanguage.dutch,
                gpsListening = live.listening,
                gpsStale = live.stale,
                gpsHasFrame = frame != null,
                gpsCoordsValid = coordsValid,
                gpsB23 = frame?.unconfirmed?.b23,
                gpsSafe = gpsSafe,
                wasLive = wasLive,
                playerLive = playerLive,
                playerLost = playerLost,
                reconnecting = reconnectAttempt > 0 && !playerLive,
                rssiDbm = rssiDbm,
                heartbeatOk = state.heartbeatOk,
                udpStale = live.stale,
                adaptiveSteppedDown = adaptiveSteppedDown,
                playerBuffering = playerState == FpvHudFormat.PLAYER_BUFFERING,
                batteryPct = batteryPct,
                batteryFresh = batteryFresh,
                freeSdBytes = state.freeSdBytes,
                recording = state.recordingGuess,
                recordingStoppedUnexpectedly = unexpectedStop,
                cameraWriteFailed = state.lastXmlError != null && state.recordingGuess,
            )
            app.voiceAlerts.onSample(settings, sample)

            if (coordsValid) {
                val fix = LastKnownFix(
                    latitude = frame.latitude.toDouble(),
                    longitude = frame.longitude.toDouble(),
                    homeLatitude = frame.homeLatitude?.toDouble()?.takeIf { home -> home.isFinite() },
                    homeLongitude = frame.homeLongitude?.toDouble()?.takeIf { home -> home.isFinite() },
                    savedAtMs = nowMs,
                )
                val generation = app.gpsStore.currentGeneration()
                gpsSaveExecutor.execute { app.gpsStore.save(fix, generation) }
            }

            val udpLive = live.listening && !live.stale && frame != null
            speed.update(live, nowMs)
            val peak = when {
                sample.cameraWriteFailed || (batteryPct != null && batteryPct <= BatteryThresholds.CRITICAL) -> "CRITICAL"
                !gpsSafe && udpLive || playerLost || (batteryPct != null && batteryPct <= BatteryThresholds.WARN) -> "WARNING"
                else -> "NORMAL"
            }
            val finished = session.onTick(
                nowMs = nowMs,
                live = udpLive,
                speedKmh = speed.lastSpeedKmh()?.takeIf { gpsSafe },
                batteryPct = batteryPct,
                gpsOk = gpsSafe,
                linkOk = playerLive && state.heartbeatOk != false,
                cameraErrorNow = sample.cameraWriteFailed,
                peak = peak,
            )
            if (finished != null) app.flightLog.append(finished)
        }
    }

    fun speedLabel(gpsSafe: Boolean): String {
        if (!gpsSafe) return nl.xiro.xplorerv.telemetry.GpsSpeedCalculator.UNKNOWN
        val kmh = speed.lastSpeedKmh() ?: return nl.xiro.xplorerv.telemetry.GpsSpeedCalculator.UNKNOWN
        return nl.xiro.xplorerv.telemetry.GpsSpeedCalculator.formatKmh(kmh)
    }

    fun finishSession(nowMs: Long = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()) {
        runCatching {
            session.finishIfNeeded(nowMs)?.let { app.flightLog.append(it) }
        }
    }
}
