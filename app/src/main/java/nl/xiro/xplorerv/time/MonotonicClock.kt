package nl.xiro.xplorerv.time

/**
 * Shared monotonic clock for duration, age, timeout, and cooldown math.
 * Wall-clock time stays reserved for human-readable timestamps and camera clock sync.
 */
fun interface MonotonicClock {
    fun elapsedRealtime(): Long
}

object SystemMonotonicClock : MonotonicClock {
    override fun elapsedRealtime(): Long {
        val elapsed = runCatching { android.os.SystemClock.elapsedRealtime() }.getOrDefault(0L)
        return if (elapsed > 0L) elapsed else System.nanoTime() / 1_000_000L
    }
}

class FakeMonotonicClock(
    @Volatile var nowMs: Long = 0L,
) : MonotonicClock {
    override fun elapsedRealtime(): Long = nowMs

    fun advance(deltaMs: Long) {
        nowMs += deltaMs
    }
}

object Clocks {
    @Volatile
    var monotonic: MonotonicClock = SystemMonotonicClock

    fun elapsedRealtime(): Long = monotonic.elapsedRealtime()

    fun resetForTests() {
        monotonic = SystemMonotonicClock
    }
}
