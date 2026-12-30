package nl.xiro.xplorerv.telemetry

/**
 * Drempels en tellers voor verbindingsstabiliteit.
 * UDP-gaten van 0,4–1,0 s zijn normaal (~5 Hz) en mogen geen "dropped" tonen.
 * TCP 6660 peer-close elke ~5 s is normaal FC-gedrag.
 */
object LinkHealth {
    const val UDP_STALE_MS = 1_500L
    const val RTSP_STALL_MS = 9_000L
    const val RTSP_BUFFER_STALL_MS = 10_000L
    const val RTSP_UDP_FALLBACK_MS = 2_500L
    const val RTSP_FREEZE_MS = 2_500L
    const val RTSP_CONNECT_TIMEOUT_MS = 6_000L
    const val DRONE_CONFIRM_WAIT_MS = 15_000L
    const val BACKOFF_MIN_MS = 1_000L
    const val BACKOFF_MAX_MS = 15_000L
    const val TCP_6660_RECONNECT_MS = 1_500L

    fun udpIsStale(ageMs: Long?): Boolean {
        if (ageMs == null) return true
        return ageMs > UDP_STALE_MS
    }

    fun udpLooksDropped(ageMs: Long?): Boolean = udpIsStale(ageMs)

    fun backoffMs(attempt: Int): Long {
        val shift = attempt.coerceIn(0, 4)
        return (BACKOFF_MIN_MS shl shift).coerceAtMost(BACKOFF_MAX_MS)
    }

    fun isExpectedTcp6660Close(port: Int): Boolean = port == 6660

    fun nextAutoTransport(currentForceTcp: Boolean, failures: Int): Boolean {
        // AUTO start UDP; na een fout eerst TCP, daarna weer UDP.
        if (failures <= 0) return false
        return failures % 2 == 1
    }
}
