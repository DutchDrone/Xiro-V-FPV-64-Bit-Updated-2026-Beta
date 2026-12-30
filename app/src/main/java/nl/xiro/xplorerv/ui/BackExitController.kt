package nl.xiro.xplorerv.ui

/**
 * Root Fly back policy: first press hints, second press within 2 s exits.
 * Leaving Fly or waiting longer than 2 s resets the window.
 */
class BackExitController(
    private val windowMs: Long = WINDOW_MS,
) {
    var lastPressAtMs: Long? = null
        private set

    fun reset() {
        lastPressAtMs = null
    }

    fun onRootBack(nowMs: Long): RootBackResult {
        val last = lastPressAtMs
        return if (last != null && nowMs - last in 0..windowMs) {
            lastPressAtMs = null
            RootBackResult.EXIT
        } else {
            lastPressAtMs = nowMs
            RootBackResult.HINT
        }
    }

    enum class RootBackResult { HINT, EXIT }

    companion object {
        const val WINDOW_MS = 2_000L
    }
}
