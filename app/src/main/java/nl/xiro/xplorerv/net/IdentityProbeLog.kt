package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.telemetry.GpsRedactor
import nl.xiro.xplorerv.telemetry.LinkEventLog
import nl.xiro.xplorerv.time.Clocks

/**
 * Rate-limited identity-probe outcome log. State changes always record;
 * a steady outcome records at most once per 10 s. Never writes GPS.
 */
class IdentityProbeLog(
    private val minIntervalMs: Long = 10_000L,
    private val clock: () -> Long = { Clocks.elapsedRealtime() },
) {
    private var lastKey: String? = null
    private var lastAtMs: Long = 0L

    @Synchronized
    fun record(outcome: IdentityProbeOutcome, durationMs: Long, httpCode: Int?) {
        val key = keyOf(outcome)
        val now = clock()
        val changed = key != lastKey
        if (!changed && now - lastAtMs < minIntervalMs) return
        lastKey = key
        lastAtMs = now
        val http = httpCode?.toString() ?: "—"
        val line = when (outcome) {
            IdentityProbeOutcome.Success ->
                "identity probe Success durationMs=$durationMs http=$http"
            is IdentityProbeOutcome.Miss ->
                "identity probe Miss ${outcome.reason} durationMs=$durationMs http=$http"
            is IdentityProbeOutcome.Ignored ->
                "identity probe Ignored ${outcome.error.javaClass.simpleName} durationMs=$durationMs http=$http"
        }
        LinkEventLog.record("wifi", "info", GpsRedactor.sanitizeText(line))
    }

    @Synchronized
    fun resetForTests() {
        lastKey = null
        lastAtMs = 0L
    }

    private fun keyOf(outcome: IdentityProbeOutcome): String {
        return when (outcome) {
            IdentityProbeOutcome.Success -> "Success"
            is IdentityProbeOutcome.Miss -> "Miss:${outcome.reason}"
            is IdentityProbeOutcome.Ignored -> "Ignored:${outcome.error.javaClass.name}"
        }
    }
}

object IdentityProbeHttp {
    private val last = ThreadLocal<Int?>()

    fun set(code: Int?) {
        last.set(code)
    }

    fun take(): Int? {
        val code = last.get()
        last.remove()
        return code
    }
}
