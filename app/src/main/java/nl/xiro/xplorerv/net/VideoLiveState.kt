package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.ui.fpv.FpvHudFormat

/**
 * Honest video phases. READY/DECODER_READY is not Live until a real first frame arrives.
 */
object VideoLiveState {
    const val FREEZE_MS = 2_500L

    fun phase(
        running: Boolean,
        playbackReady: Boolean,
        firstFrameRendered: Boolean,
        frozen: Boolean,
        error: Boolean,
        connecting: Boolean,
    ): String {
        if (error) return FpvHudFormat.PLAYER_ERROR
        if (!running) return FpvHudFormat.PLAYER_IDLE
        if (frozen && firstFrameRendered) return FpvHudFormat.PLAYER_FROZEN
        if (firstFrameRendered) return FpvHudFormat.PLAYER_LIVE
        if (playbackReady) return FpvHudFormat.PLAYER_DECODER_READY
        if (connecting) return FpvHudFormat.PLAYER_CONNECTING
        return FpvHudFormat.PLAYER_BUFFERING
    }

    fun isLive(playerState: String, firstFrameRendered: Boolean, frozen: Boolean): Boolean {
        return firstFrameRendered && !frozen &&
            (playerState == FpvHudFormat.PLAYER_LIVE || playerState == "Live")
    }

    fun isFrozen(
        nowMs: Long,
        lastFrameAtMs: Long,
        claimsPlayingOrReady: Boolean,
        recordTransitioning: Boolean,
        firstFrameRendered: Boolean,
        freezeMs: Long = FREEZE_MS,
    ): Boolean {
        if (recordTransitioning) return false
        if (!claimsPlayingOrReady || !firstFrameRendered) return false
        if (lastFrameAtMs <= 0L) return false
        return nowMs - lastFrameAtMs > freezeMs
    }

    fun reconnectSucceeded(newFrameAfterReconnect: Boolean): Boolean = newFrameAfterReconnect
}
