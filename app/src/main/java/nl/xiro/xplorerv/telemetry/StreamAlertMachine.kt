package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import nl.xiro.xplorerv.ui.fpv.HudAlertEvaluator
import nl.xiro.xplorerv.ui.fpv.HudAlertInput
import nl.xiro.xplorerv.ui.fpv.AlertSeverity

enum class StreamBannerLevel { NONE, YELLOW, RED, GREEN }

data class StreamAlertSample(
    val nowMs: Long,
    val dutch: Boolean,
    val firstFrameSeen: Boolean,
    val lastFrameAtMs: Long,
    val playerState: String,
    val playerError: String? = null,
    val wasLive: Boolean,
    val heartbeatOk: Boolean? = null,
    val reconnectAttempt: Int = 0,
    val beepEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val voiceEnabled: Boolean = true,
    val running: Boolean = true,
    val intentionalStop: Boolean = false,
    val firstFrameRendered: Boolean = true,
    val lastRenderedFrameAtMs: Long = 0L,
)

data class StreamAlertOutput(
    val banner: StreamBannerLevel = StreamBannerLevel.NONE,
    val bannerText: String? = null,
    val voicePhrase: String? = null,
    val beep: Boolean = false,
    val vibrate: Boolean = false,
    val redSeconds: Int = 0,
)

/**
 * Observes live video only. Does not restart, seek, or change transport.
 */
class StreamAlertMachine(
    private val cooldownMs: Long = COOLDOWN_MS,
) {
    private var seenLive = false
    private var level = StreamBannerLevel.NONE
    private var yellowArmed = true
    private var redArmed = true
    private var lastYellowAt = 0L
    private var lastRedAt = 0L
    private var greenUntilMs = 0L
    private var lostSinceMs = 0L

    fun reset() {
        seenLive = false
        level = StreamBannerLevel.NONE
        yellowArmed = true
        redArmed = true
        lastYellowAt = 0L
        lastRedAt = 0L
        greenUntilMs = 0L
        lostSinceMs = 0L
    }

    fun onSample(sample: StreamAlertSample): StreamAlertOutput {
        if (sample.intentionalStop || !sample.firstFrameSeen) {
            reset()
            return StreamAlertOutput()
        }
        seenLive = true
        val gap = frameGapMs(sample)
        val awaiting = awaitingRenderedFrame(sample)
        val red = isRed(sample, gap, awaiting) || (awaiting && level == StreamBannerLevel.RED)
        val yellow = !red && (isYellow(sample, gap, awaiting) || (awaiting && level == StreamBannerLevel.YELLOW))
        val previous = level
        var voice: String? = null
        var beep = false
        var vibrate = false

        if (red) {
            if (level != StreamBannerLevel.RED || lostSinceMs == 0L) lostSinceMs = sample.nowMs
            level = StreamBannerLevel.RED
            greenUntilMs = 0L
            if (redArmed && cooled(lastRedAt, sample.nowMs)) {
                redArmed = false
                yellowArmed = false
                lastRedAt = sample.nowMs
                if (sample.voiceEnabled) {
                    voice = if (sample.dutch) "Beeld weg" else "Video lost"
                }
                beep = sample.beepEnabled
                vibrate = sample.vibrateEnabled
            }
        } else if (yellow) {
            lostSinceMs = 0L
            level = StreamBannerLevel.YELLOW
            greenUntilMs = 0L
            if (yellowArmed && cooled(lastYellowAt, sample.nowMs)) {
                yellowArmed = false
                lastYellowAt = sample.nowMs
                if (sample.voiceEnabled) {
                    voice = if (sample.dutch) "Beeld hapert" else "Video stuttering"
                }
            }
        } else if (awaiting) {
            // Stay on the current warning until a new frame is actually rendered.
            if (previous == StreamBannerLevel.RED || previous == StreamBannerLevel.YELLOW) {
                level = previous
            } else {
                level = StreamBannerLevel.NONE
                greenUntilMs = 0L
            }
        } else {
            val recovered = previous == StreamBannerLevel.YELLOW || previous == StreamBannerLevel.RED
            lostSinceMs = 0L
            yellowArmed = true
            redArmed = true
            if (recovered) {
                level = StreamBannerLevel.GREEN
                greenUntilMs = sample.nowMs + GREEN_MS
                if (sample.voiceEnabled) {
                    voice = if (sample.dutch) "Beeld hersteld" else "Video restored"
                }
            } else if (level == StreamBannerLevel.GREEN && sample.nowMs < greenUntilMs) {
                level = StreamBannerLevel.GREEN
            } else {
                level = StreamBannerLevel.NONE
                greenUntilMs = 0L
            }
        }

        val seconds = if (level == StreamBannerLevel.RED && lostSinceMs > 0L) {
            ((sample.nowMs - lostSinceMs) / 1000L).toInt().coerceAtLeast(0)
        } else {
            0
        }
        return StreamAlertOutput(
            banner = level,
            bannerText = bannerText(level, sample.dutch, seconds),
            voicePhrase = voice,
            beep = beep,
            vibrate = vibrate,
            redSeconds = seconds,
        )
    }

    private fun frameTimestampMs(sample: StreamAlertSample): Long {
        if (sample.lastRenderedFrameAtMs > 0L) return sample.lastRenderedFrameAtMs
        return sample.lastFrameAtMs
    }

    private fun frameGapMs(sample: StreamAlertSample): Long {
        val at = frameTimestampMs(sample)
        if (at <= 0L) {
            return if (sample.firstFrameSeen) RED_MS + 1L else 0L
        }
        return (sample.nowMs - at).coerceAtLeast(0L)
    }

    private fun awaitingRenderedFrame(sample: StreamAlertSample): Boolean {
        if (!sample.running) return true
        if (!sample.firstFrameRendered) return true
        if (sample.lastFrameAtMs <= 0L) return true
        return sample.playerState == FpvHudFormat.PLAYER_CONNECTING ||
            sample.playerState == FpvHudFormat.PLAYER_DECODER_READY
    }

    private fun isYellow(sample: StreamAlertSample, gap: Long, awaiting: Boolean): Boolean {
        if (!sample.wasLive && !sample.firstFrameSeen) return false
        if (gap > YELLOW_MS) return true
        if (awaiting && gap > YELLOW_MS) return true
        return sample.playerState == FpvHudFormat.PLAYER_BUFFERING && sample.wasLive
    }

    private fun isRed(sample: StreamAlertSample, gap: Long, awaiting: Boolean): Boolean {
        if (gap > RED_MS) return true
        if (awaiting && gap > RED_MS) return true
        val severity = HudAlertEvaluator.linkSeverity(
            HudAlertInput(
                playerState = sample.playerState,
                playerError = sample.playerError,
                wasLive = sample.wasLive || sample.firstFrameSeen,
                reconnectAttempt = sample.reconnectAttempt,
                heartbeatOk = sample.heartbeatOk,
            ),
        )
        return severity == AlertSeverity.CRITICAL
    }

    private fun cooled(lastAt: Long, nowMs: Long): Boolean {
        return lastAt == 0L || nowMs - lastAt >= cooldownMs
    }

    private fun bannerText(level: StreamBannerLevel, dutch: Boolean, seconds: Int): String? = when (level) {
        StreamBannerLevel.YELLOW -> if (dutch) "Beeld hapert" else "Video stuttering"
        StreamBannerLevel.RED -> if (dutch) {
            "Beeld weg, opnieuw verbinden... ${seconds}s"
        } else {
            "Video lost, reconnecting... ${seconds}s"
        }
        StreamBannerLevel.GREEN -> if (dutch) "Beeld hersteld" else "Video restored"
        StreamBannerLevel.NONE -> null
    }

    companion object {
        const val YELLOW_MS = 1_000L
        const val RED_MS = 2_000L
        const val GREEN_MS = 2_000L
        const val COOLDOWN_MS = 20_000L
    }
}
