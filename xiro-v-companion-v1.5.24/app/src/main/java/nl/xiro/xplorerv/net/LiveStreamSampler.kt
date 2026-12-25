package nl.xiro.xplorerv.net

/**
 * Real live-stream samples. Returns null until at least one measured window exists.
 * Never invents fps or kbps.
 */
object LiveStreamSampler {
    fun fpsFromFrameTimes(times: LongArray, count: Int): Float? {
        if (count < 2) return null
        val span = (times[count - 1] - times[0]).coerceAtLeast(1L)
        val fps = ((count - 1) * 1000f) / span.toFloat()
        return fps.takeIf { it > 0f && it.isFinite() }
    }

    fun fpsFromDecoder(previousCount: Int, currentCount: Int, elapsedMs: Long): Float? {
        if (elapsedMs < 400L) return null
        val delta = currentCount - previousCount
        if (delta <= 0) return null
        val fps = delta * 1000f / elapsedMs.toFloat()
        return fps.takeIf { it > 0f && it.isFinite() }
    }

    fun bytesPerSec(previousBytes: Long, currentBytes: Long, elapsedMs: Long): Long? {
        if (elapsedMs < 400L) return null
        val delta = currentBytes - previousBytes
        if (delta <= 0L) return null
        return (delta * 1000L) / elapsedMs
    }

    fun bitrateBps(bytesPerSec: Long?): Int? {
        val bytes = bytesPerSec ?: return null
        if (bytes <= 0L) return null
        return (bytes * 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}

object SdpBandwidth {
    private val asLine = Regex("""(?im)^b=AS:(\d+)\s*$""")

    fun asKbps(sdp: String?): Int? {
        val raw = sdp ?: return null
        return asLine.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }
}

object LiveEdgeCatchUp {
    const val BUFFERED_CATCH_UP_MS = 800L
    const val STALL_GAP_MS = 1_000L

    fun shouldCatchUp(
        bufferedDurationMs: Long,
        frameGapMs: Long,
        live: Boolean,
        thresholdMs: Long = BUFFERED_CATCH_UP_MS,
    ): Boolean {
        if (!live) return false
        val threshold = LiveEdgeThreshold.sanitize(thresholdMs.toInt()).toLong()
        return bufferedDurationMs >= threshold && frameGapMs >= 400L
    }

    fun isStallGap(frameGapMs: Long): Boolean = frameGapMs > STALL_GAP_MS
}
