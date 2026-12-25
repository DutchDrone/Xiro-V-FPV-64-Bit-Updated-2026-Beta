package nl.xiro.xplorerv.telemetry

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class LinkEvent(
    val timestampMs: Long,
    val channel: String,
    val kind: String,
    val reason: String,
)

/**
 * In-memory drop/reconnect-log voor diagnose en export.
 * Bevat geen GPS of Home.
 * Critical link/lifecycle events and HitBox perf logs use separate bounded buffers.
 */
object LinkEventLog {
    private val critical = BoundedRingBuffer<LinkEvent>(400)
    private val perf = BoundedRingBuffer<LinkEvent>(200)
    val rtspDrops = AtomicInteger(0)
    val rtspReconnects = AtomicInteger(0)
    val udpDrops = AtomicInteger(0)
    val udpReconnects = AtomicInteger(0)
    val httpDrops = AtomicInteger(0)
    val httpReconnects = AtomicInteger(0)
    val tcp6660Reconnects = AtomicInteger(0)
    val wifiRebinds = AtomicInteger(0)
    private val hitBoxSamples = BoundedRingBuffer<Long>(200)
    private val lastHitBoxInfoAt = AtomicLong(0)

    fun record(channel: String, kind: String, reason: String) {
        val event = LinkEvent(System.currentTimeMillis(), channel, kind, reason)
        if (channel == "hitbox" && kind == "info") {
            val now = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
            val previous = lastHitBoxInfoAt.get()
            if (previous != 0L && now - previous < 1_000L) return
            lastHitBoxInfoAt.set(now)
            perf.add(event)
            parseInferenceMs(reason)?.let { hitBoxSamples.add(it) }
            return
        }
        if (channel == "hitbox") {
            perf.add(event)
            return
        }
        critical.add(event)
        when {
            channel == "rtsp" && kind == "drop" -> rtspDrops.incrementAndGet()
            channel == "rtsp" && kind == "reconnect" -> rtspReconnects.incrementAndGet()
            channel == "udp6800" && kind == "drop" -> udpDrops.incrementAndGet()
            channel == "udp6800" && kind == "reconnect" -> udpReconnects.incrementAndGet()
            channel == "http" && kind == "drop" -> httpDrops.incrementAndGet()
            channel == "http" && kind == "reconnect" -> httpReconnects.incrementAndGet()
            channel == "tcp6660" && kind == "reconnect" -> tcp6660Reconnects.incrementAndGet()
            channel == "wifi" && kind == "rebind" -> wifiRebinds.incrementAndGet()
        }
    }

    fun snapshot(): List<LinkEvent> = critical.snapshot()

    fun perfSnapshot(): List<LinkEvent> = perf.snapshot()

    fun hitBoxSummary(): String {
        val samples = hitBoxSamples.snapshot().sorted()
        if (samples.isEmpty()) return "HitBox inference —"
        val p50 = percentile(samples, 0.50)
        val p95 = percentile(samples, 0.95)
        val max = samples.last()
        return "HitBox inference p50=${p50} ms p95=${p95} ms max=${max} ms n=${samples.size}"
    }

    fun summaryLine(): String {
        return "RTSP drops ${rtspDrops.get()} · reconnects ${rtspReconnects.get()} · " +
            "UDP drops ${udpDrops.get()} · reconnects ${udpReconnects.get()} · " +
            "stale ${LinkHealth.UDP_STALE_MS / 1000.0} s · TCP 6660 reconnects ${tcp6660Reconnects.get()}"
    }

    fun render(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val events = critical.snapshot()
        val perfEvents = perf.snapshot()
        if (events.isEmpty() && perfEvents.isEmpty()) {
            return if (dutch) "Nog geen link-events." else "No link events yet."
        }
        val time = SimpleDateFormat("HH:mm:ss.SSS", if (dutch) Locale.forLanguageTag("nl-NL") else Locale.US)
        return buildString {
            appendLine(if (dutch) "Link-events (geen GPS/Home):" else "Link events (no GPS/Home):")
            appendLine(summaryLine())
            events.forEach { event ->
                appendLine("[${time.format(Date(event.timestampMs))}] ${event.channel} ${event.kind}: ${event.reason}")
            }
            if (perfEvents.isNotEmpty()) {
                appendLine()
                appendLine(if (dutch) "HitBox/perf (apart, rate-limited):" else "HitBox/perf (separate, rate-limited):")
                appendLine(hitBoxSummary())
                perfEvents.forEach { event ->
                    appendLine("[${time.format(Date(event.timestampMs))}] ${event.channel} ${event.kind}: ${event.reason}")
                }
            }
        }.trimEnd()
    }

    fun resetForTests() {
        critical.clear()
        perf.clear()
        hitBoxSamples.clear()
        lastHitBoxInfoAt.set(0)
        rtspDrops.set(0)
        rtspReconnects.set(0)
        udpDrops.set(0)
        udpReconnects.set(0)
        httpDrops.set(0)
        httpReconnects.set(0)
        tcp6660Reconnects.set(0)
        wifiRebinds.set(0)
    }

    private fun parseInferenceMs(reason: String): Long? {
        val match = Regex("inference\\s+(\\d+)\\s+ms").find(reason) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    private fun percentile(sorted: List<Long>, fraction: Double): Long {
        if (sorted.isEmpty()) return 0L
        val index = ((sorted.size - 1) * fraction).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }
}
