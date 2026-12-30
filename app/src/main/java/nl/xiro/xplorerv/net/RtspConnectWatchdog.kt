package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat

/**
 * Recovers a running RTSP session that never produced a first frame.
 * Existing stall/freeze/UDP-fallback paths stay first; this covers CONNECTING
 * and any other no-frame state that those paths miss.
 */
object RtspConnectWatchdog {
    fun shouldRecover(
        running: Boolean,
        firstFrameRendered: Boolean,
        startedAtMs: Long,
        nowMs: Long,
        playerState: String,
        playerError: String?,
        recordTransitioning: Boolean,
        shouldRun: Boolean,
        udpFallbackPending: Boolean,
        timeoutMs: Long = LinkHealth.RTSP_CONNECT_TIMEOUT_MS,
    ): Boolean {
        if (!running || firstFrameRendered) return false
        if (recordTransitioning || !shouldRun) return false
        if (udpFallbackPending) return false
        if (playerState == FpvHudFormat.PLAYER_ERROR && !playerError.isNullOrBlank()) return false
        if (startedAtMs <= 0L) return false
        return nowMs - startedAtMs >= timeoutMs
    }

    fun reason(playerState: String, timeoutMs: Long = LinkHealth.RTSP_CONNECT_TIMEOUT_MS): String {
        return "RTSP no first frame > ${timeoutMs} ms state=$playerState"
    }
}
