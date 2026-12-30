package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.time.Clocks

/**
 * Per-network identity cache. A success confirms immediately. After a
 * network has been confirmed, two consecutive real misses at least [ttlMs]
 * apart drop it. Programming failures do not increment the miss streak.
 */
class CameraIdentityCache(
    private val ttlMs: Long = TTL_MS,
    private val missLimit: Int = MISS_LIMIT,
    private val clock: () -> Long = { Clocks.elapsedRealtime() },
) {
    private data class Entry(
        val cameraIp: String,
        val confirmed: Boolean,
        val misses: Int,
        val checkedAtMs: Long,
        val lastMissAtMs: Long,
    )

    private val entries = mutableMapOf<String, Entry>()

    @Synchronized
    fun evaluate(networkId: String, cameraIp: String, probe: () -> Boolean): Boolean {
        if (!needsProbe(networkId, cameraIp)) {
            return confirmed(networkId)
        }
        val ok = probe()
        record(networkId, cameraIp, if (ok) IdentityProbeOutcome.Success else IdentityProbeOutcome.Miss("probe"))
        return confirmed(networkId)
    }

    @Synchronized
    fun needsProbe(networkId: String, cameraIp: String): Boolean {
        val cached = entries[networkId] ?: return true
        if (cached.cameraIp != cameraIp) return true
        return clock() - cached.checkedAtMs >= ttlMs
    }

    @Synchronized
    fun record(networkId: String, cameraIp: String, outcome: IdentityProbeOutcome) {
        val now = clock()
        val cached = entries[networkId]?.takeIf { it.cameraIp == cameraIp }
        val next = when (outcome) {
            IdentityProbeOutcome.Success -> Entry(
                cameraIp = cameraIp,
                confirmed = true,
                misses = 0,
                checkedAtMs = now,
                lastMissAtMs = 0L,
            )
            is IdentityProbeOutcome.Miss -> missEntry(cached, cameraIp, now)
            is IdentityProbeOutcome.Ignored -> ignoredEntry(cached, cameraIp, now)
        }
        entries[networkId] = next
    }

    @Synchronized
    fun confirmed(networkId: String): Boolean = entries[networkId]?.confirmed == true

    @Synchronized
    fun misses(networkId: String): Int = entries[networkId]?.misses ?: 0

    @Synchronized
    fun clear() {
        entries.clear()
    }

    private fun missEntry(previous: Entry?, cameraIp: String, now: Long): Entry {
        if (previous?.confirmed != true) {
            val misses = (previous?.misses ?: 0) + 1
            return Entry(cameraIp, confirmed = false, misses = misses, checkedAtMs = now, lastMissAtMs = now)
        }
        val spaced = previous.misses == 0 || now - previous.lastMissAtMs >= ttlMs
        if (!spaced) {
            return previous.copy(checkedAtMs = now)
        }
        val misses = previous.misses + 1
        val stayConfirmed = misses < missLimit
        return Entry(
            cameraIp = cameraIp,
            confirmed = stayConfirmed,
            misses = misses,
            checkedAtMs = now,
            lastMissAtMs = now,
        )
    }

    private fun ignoredEntry(previous: Entry?, cameraIp: String, now: Long): Entry {
        if (previous == null) {
            return Entry(cameraIp, confirmed = false, misses = 0, checkedAtMs = now, lastMissAtMs = 0L)
        }
        return previous.copy(checkedAtMs = now)
    }

    companion object {
        const val TTL_MS = 2_000L
        const val MISS_LIMIT = 2
    }
}
