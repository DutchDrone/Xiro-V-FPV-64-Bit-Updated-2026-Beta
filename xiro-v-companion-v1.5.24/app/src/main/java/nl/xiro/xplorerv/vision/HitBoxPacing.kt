package nl.xiro.xplorerv.vision

object HitBoxPacing {
    const val BUDGET_FRACTION = 0.80f
    const val MIN_DELAY_MS = 16L

    fun nextDelayMs(
        intervalMs: Long,
        inferenceMs: Long,
        budgetFraction: Float = BUDGET_FRACTION,
    ): Long {
        val interval = intervalMs.coerceAtLeast(MIN_DELAY_MS)
        val spent = inferenceMs.coerceAtLeast(0L)
        val budget = (interval * budgetFraction.coerceIn(0.50f, 0.95f)).toLong().coerceAtLeast(1L)
        if (spent <= budget) {
            return (interval - spent).coerceAtLeast(MIN_DELAY_MS)
        }
        val stretched = (spent / budgetFraction.coerceIn(0.50f, 0.95f)).toLong().coerceAtLeast(interval)
        return (stretched - spent).coerceAtLeast(MIN_DELAY_MS)
    }

    fun observedFps(intervalMs: Long, inferenceMs: Long): Float {
        val cycle = (nextDelayMs(intervalMs, inferenceMs) + inferenceMs.coerceAtLeast(0L)).coerceAtLeast(1L)
        return 1000f / cycle.toFloat()
    }
}
