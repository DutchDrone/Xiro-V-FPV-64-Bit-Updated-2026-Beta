package nl.xiro.xplorerv.net

object LiveEdgeThreshold {
    const val MIN_MS = 200
    const val MAX_MS = 1500
    const val STEP_MS = 100
    const val DEFAULT_MS = 800

    fun sanitize(ms: Int): Int {
        val clamped = ms.coerceIn(MIN_MS, MAX_MS)
        val steps = ((clamped - MIN_MS).toDouble() / STEP_MS).toInt()
        val snapped = MIN_MS + steps * STEP_MS
        return if (clamped - snapped >= STEP_MS / 2) {
            (snapped + STEP_MS).coerceAtMost(MAX_MS)
        } else {
            snapped
        }
    }
}
