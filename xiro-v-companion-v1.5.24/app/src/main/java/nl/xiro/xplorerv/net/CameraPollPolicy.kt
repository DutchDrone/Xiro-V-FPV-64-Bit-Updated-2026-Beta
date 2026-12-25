package nl.xiro.xplorerv.net

object CameraPollPolicy {
    const val HEARTBEAT_MS = 15_000L
    const val HUD_POLL_MS = 10_000L
    const val HUD_POLL_MAX_MS = 20_000L
    const val QUIET_AFTER_WRITE_MS = 3_000L
    const val RECORDING_TIME_GRACE_MS = 2_000L
    const val ADAPTIVE_COOLDOWN_AFTER_RECORD_MS = 15_000L
    const val APP_CAMERA_WATCH_MS = 15_000L
}
