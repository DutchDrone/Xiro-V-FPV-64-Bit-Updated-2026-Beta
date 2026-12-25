package nl.xiro.xplorerv.net

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Single-flight serializer for the fragile Novatek camera httpd.
 * SD file downloads use a separate socket and must not take this lock.
 */
class CameraHttpGate {
    private val lock = ReentrantLock()
    private val inflight = AtomicInteger(0)
    private val pollsPaused = AtomicBoolean(false)
    private val recordTransitioning = AtomicBoolean(false)

    val isRecordTransitioning: Boolean get() = recordTransitioning.get()
    val arePollsPaused: Boolean get() = pollsPaused.get() || recordTransitioning.get()
    val inflightCount: Int get() = inflight.get()

    fun <T> serialized(block: () -> T): T {
        lock.lock()
        inflight.incrementAndGet()
        try {
            return block()
        } finally {
            inflight.decrementAndGet()
            lock.unlock()
        }
    }

    fun pausePolls() {
        pollsPaused.set(true)
    }

    fun resumePolls() {
        pollsPaused.set(false)
    }

    fun beginRecordTransition() {
        recordTransitioning.set(true)
        pollsPaused.set(true)
    }

    fun endRecordTransition() {
        recordTransitioning.set(false)
        pollsPaused.set(false)
    }

    fun waitIdle(timeoutMs: Long): Boolean {
        val deadline = nl.xiro.xplorerv.time.Clocks.elapsedRealtime() + timeoutMs.coerceAtLeast(0L)
        while (inflight.get() > 0 && nl.xiro.xplorerv.time.Clocks.elapsedRealtime() < deadline) {
            try {
                Thread.sleep(20)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
        }
        return inflight.get() == 0
    }

    fun trySerialized(block: () -> Unit): Boolean {
        if (!lock.tryLock()) return false
        inflight.incrementAndGet()
        try {
            block()
            return true
        } finally {
            inflight.decrementAndGet()
            lock.unlock()
        }
    }

    companion object {
        const val WAIT_INFLIGHT_MS = 1_500L
    }
}
