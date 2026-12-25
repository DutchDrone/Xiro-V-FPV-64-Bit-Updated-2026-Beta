package nl.xiro.xplorerv.net

/**
 * RTSP stays up across Fly/Camera/SD/Options tab switches.
 * Tear-down is limited to background, record transitions, SD downloads,
 * URL/resolution changes, and an explicit reconnect.
 */
object RtspRetainPolicy {
    enum class ReleaseReason {
        TAB_SWITCH,
        ACTIVITY_STOP,
        RECORD_TRANSITION,
        SD_DOWNLOAD,
        STREAM_RECONFIG,
        MANUAL_RECONNECT,
        PLAYER_ERROR,
    }

    fun shouldRelease(reason: ReleaseReason): Boolean = reason != ReleaseReason.TAB_SWITCH

    fun shouldPauseHitBox(onFlyTab: Boolean, activityStarted: Boolean): Boolean {
        return !onFlyTab || !activityStarted
    }

    fun shouldRunRtsp(
        activityStarted: Boolean,
        downloadActive: Boolean,
        recordTransitioning: Boolean,
        flySessionWanted: Boolean,
        networkConfirmed: Boolean = true,
    ): Boolean {
        return activityStarted && flySessionWanted && !downloadActive && !recordTransitioning && networkConfirmed
    }
}
