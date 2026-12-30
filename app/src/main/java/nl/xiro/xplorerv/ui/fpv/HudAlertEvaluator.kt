package nl.xiro.xplorerv.ui.fpv

import androidx.compose.runtime.Immutable
import nl.xiro.xplorerv.telemetry.BatteryThresholds

@Immutable
enum class AlertSeverity {
    NORMAL,
    WARNING,
    CRITICAL,
}

@Immutable
data class HudAlertInput(
    val batteryPct: Int? = null,
    val gpsHasLiveTelemetry: Boolean = false,
    val gpsSafe: Boolean = false,
    val gpsWasLocked: Boolean = false,
    val playerState: String = FpvHudFormat.PLAYER_NOT_CONNECTED,
    val playerError: String? = null,
    val wasLive: Boolean = false,
    val reconnectAttempt: Int = 0,
    val heartbeatOk: Boolean? = null,
    val heartbeatLatencyMs: Long? = null,
    val adaptiveSteppedDown: Boolean = false,
    val freeSdBytes: Long? = null,
    val maxRecordSeconds: Long? = null,
    val recording: Boolean = false,
    val lastXmlError: String? = null,
    val lastCommandRejected: Boolean = false,
    val candidateTempC: Int? = null,
    val candidateVoltage: Int? = null,
)

@Immutable
data class HudAlertState(
    val battery: AlertSeverity = AlertSeverity.NORMAL,
    val gps: AlertSeverity = AlertSeverity.NORMAL,
    val link: AlertSeverity = AlertSeverity.NORMAL,
    val sd: AlertSeverity = AlertSeverity.NORMAL,
    val cameraWrite: AlertSeverity = AlertSeverity.NORMAL,
    val showNoVideo: Boolean = false,
) {
    val anyCritical: Boolean
        get() = battery == AlertSeverity.CRITICAL ||
            gps == AlertSeverity.CRITICAL ||
            link == AlertSeverity.CRITICAL ||
            sd == AlertSeverity.CRITICAL ||
            cameraWrite == AlertSeverity.CRITICAL
}

/**
 * Pure HUD severity. Unknown dashes stay NORMAL. Unconfirmed temp/voltage never alarm.
 */
object HudAlertEvaluator {
    const val BATTERY_WARN_MAX = BatteryThresholds.WARN
    const val BATTERY_CRITICAL_MAX = BatteryThresholds.CRITICAL
    const val SD_WARN_BYTES = 1_610_612_736L // 1.5 GiB
    const val SD_CRITICAL_BYTES = 524_288_000L // 500 MB
    const val RECORD_WARN_SECONDS = 5 * 60L
    const val RECORD_CRITICAL_SECONDS = 2 * 60L
    const val HEARTBEAT_WARN_MS = 800L
    const val RECONNECT_CRITICAL = 2

    fun evaluate(input: HudAlertInput): HudAlertState {
        val battery = batterySeverity(input.batteryPct)
        val gps = gpsSeverity(input)
        val link = linkSeverity(input)
        val sd = sdSeverity(input)
        val cameraWrite = cameraWriteSeverity(input)
        return HudAlertState(
            battery = battery,
            gps = gps,
            link = link,
            sd = sd,
            cameraWrite = cameraWrite,
            showNoVideo = link == AlertSeverity.CRITICAL && input.wasLive,
        )
    }

    fun batterySeverity(pct: Int?): AlertSeverity {
        if (pct == null || pct !in 0..100) return AlertSeverity.NORMAL
        return when {
            pct <= BATTERY_CRITICAL_MAX -> AlertSeverity.CRITICAL
            pct <= BATTERY_WARN_MAX -> AlertSeverity.WARNING
            else -> AlertSeverity.NORMAL
        }
    }

    fun gpsSeverity(input: HudAlertInput): AlertSeverity {
        if (!input.gpsHasLiveTelemetry) {
            return if (input.gpsWasLocked) AlertSeverity.CRITICAL else AlertSeverity.NORMAL
        }
        if (!input.gpsSafe) return AlertSeverity.CRITICAL
        return AlertSeverity.NORMAL
    }

    fun linkSeverity(input: HudAlertInput): AlertSeverity {
        val lostAfterLive = input.wasLive && (
            input.playerState == FpvHudFormat.PLAYER_ERROR ||
                input.playerState == FpvHudFormat.PLAYER_ENDED ||
                input.playerState == FpvHudFormat.PLAYER_FROZEN ||
                input.playerError != null ||
                input.playerState == FpvHudFormat.PLAYER_IDLE
            )
        val heartbeatLost = input.wasLive && input.heartbeatOk == false
        val repeatedReconnects = input.wasLive && input.reconnectAttempt >= RECONNECT_CRITICAL
        if (lostAfterLive || heartbeatLost || repeatedReconnects) return AlertSeverity.CRITICAL
        val highLatency = (input.heartbeatLatencyMs ?: 0L) >= HEARTBEAT_WARN_MS
        val stalled = input.wasLive && input.playerState == FpvHudFormat.PLAYER_BUFFERING
        if (highLatency || input.adaptiveSteppedDown || stalled) return AlertSeverity.WARNING
        return AlertSeverity.NORMAL
    }

    fun sdSeverity(input: HudAlertInput): AlertSeverity {
        val sdMissing = input.freeSdBytes != null && input.freeSdBytes < 0L
        if (input.recording && (input.freeSdBytes == null || sdMissing || input.freeSdBytes == 0L)) {
            return AlertSeverity.CRITICAL
        }
        val bytes = input.freeSdBytes
        val seconds = input.maxRecordSeconds
        val criticalBytes = bytes != null && bytes >= 0L && bytes < SD_CRITICAL_BYTES
        val criticalTime = seconds != null && seconds >= 0L && seconds < RECORD_CRITICAL_SECONDS
        if (criticalBytes || criticalTime) return AlertSeverity.CRITICAL
        val warnBytes = bytes != null && bytes >= 0L && bytes < SD_WARN_BYTES
        val warnTime = seconds != null && seconds >= 0L && seconds < RECORD_WARN_SECONDS
        if (warnBytes || warnTime) return AlertSeverity.WARNING
        return AlertSeverity.NORMAL
    }

    fun batteryShouldBlink(severity: AlertSeverity, optionsOpen: Boolean = false): Boolean {
        return severity == AlertSeverity.CRITICAL && !optionsOpen
    }

    fun cameraWriteSeverity(input: HudAlertInput): AlertSeverity {
        if (input.lastCommandRejected) return AlertSeverity.CRITICAL
        val error = input.lastXmlError?.lowercase().orEmpty()
        if (error.contains("status=") && Regex("status=-?\\d+").containsMatchIn(error) &&
            Regex("status=-([1-9]\\d*)").containsMatchIn(error)
        ) {
            return AlertSeverity.CRITICAL
        }
        if (!input.lastXmlError.isNullOrBlank() && input.recording) return AlertSeverity.CRITICAL
        return AlertSeverity.NORMAL
    }
}
