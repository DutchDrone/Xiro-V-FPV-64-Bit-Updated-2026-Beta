package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.RtspUiState

/**
 * Pure mapping from the live RTSP UI state to [StreamAlertMachine].
 * [nl.xiro.xplorerv.ui.fpv.FpvViewModel] and the regression tests share this path.
 */
object StreamAlertObserver {
    fun sampleFrom(
        ui: RtspUiState,
        nowMs: Long,
        settings: AppSettings,
        heartbeatOk: Boolean?,
        dutch: Boolean,
        lastRenderedFrameAtMs: Long = ui.lastRenderedFrameAt,
    ): StreamAlertSample {
        val renderedAt = when {
            lastRenderedFrameAtMs > 0L -> lastRenderedFrameAtMs
            ui.lastRenderedFrameAt > 0L -> ui.lastRenderedFrameAt
            else -> ui.lastFrameAt
        }
        val paused = ui.intentionalStop || (!ui.running && !ui.wasLive)
        val firstFrameSeen = !paused && (renderedAt > 0L || ui.firstFrameRendered || ui.wasLive)
        return StreamAlertSample(
            nowMs = nowMs,
            dutch = dutch,
            firstFrameSeen = firstFrameSeen,
            lastFrameAtMs = ui.lastFrameAt,
            playerState = ui.playerState,
            playerError = ui.playerError,
            wasLive = ui.wasLive,
            heartbeatOk = heartbeatOk,
            reconnectAttempt = ui.reconnectAttempt,
            beepEnabled = settings.streamAlertBeepEnabled,
            vibrateEnabled = settings.streamAlertVibrateEnabled,
            voiceEnabled = settings.voiceAlertsEnabled,
            running = ui.running,
            intentionalStop = paused,
            firstFrameRendered = ui.firstFrameRendered,
            lastRenderedFrameAtMs = renderedAt,
        )
    }

    fun observe(
        machine: StreamAlertMachine,
        ui: RtspUiState,
        nowMs: Long,
        settings: AppSettings,
        heartbeatOk: Boolean?,
        dutch: Boolean,
        lastRenderedFrameAtMs: Long = ui.lastRenderedFrameAt,
    ): StreamAlertOutput {
        return machine.onSample(
            sampleFrom(ui, nowMs, settings, heartbeatOk, dutch, lastRenderedFrameAtMs),
        )
    }
}
