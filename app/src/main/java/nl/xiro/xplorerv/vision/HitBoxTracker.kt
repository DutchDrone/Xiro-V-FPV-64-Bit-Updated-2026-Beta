package nl.xiro.xplorerv.vision

/**
 * Lightweight class-aware tracker: IoU match, EMA smooth, one-frame grace hold.
 */
class HitBoxTracker(
    private val matchIou: Float = MATCH_IOU,
    private val emaAlpha: Float = EMA_ALPHA,
    private val graceMs: Long = GRACE_MS,
) {
    private data class Track(
        val box: DetectionBox,
        val lastSeenMs: Long,
        val missed: Int,
    )

    private val tracks = mutableListOf<Track>()

    fun reset() {
        tracks.clear()
    }

    fun update(detections: List<DetectionBox>, nowMs: Long): List<DetectionBox> {
        val unmatched = detections.toMutableList()
        val next = mutableListOf<Track>()
        tracks.forEach { track ->
            val matchIndex = unmatched.indices
                .filter { HitBoxNms.sameLabel(track.box, unmatched[it]) }
                .maxByOrNull { HitBoxNms.iou(track.box, unmatched[it]) }
            val match = matchIndex?.let { unmatched[it] }
            val iou = if (match != null) HitBoxNms.iou(track.box, match) else 0f
            if (match != null && iou >= matchIou) {
                unmatched.removeAt(matchIndex)
                next += Track(
                    box = smooth(track.box, match),
                    lastSeenMs = nowMs,
                    missed = 0,
                )
            } else if (track.missed < 1 && nowMs - track.lastSeenMs <= graceMs) {
                next += Track(
                    box = track.box.copy(alpha = HOLD_ALPHA, held = true),
                    lastSeenMs = track.lastSeenMs,
                    missed = track.missed + 1,
                )
            }
        }
        unmatched.forEach { fresh ->
            next += Track(box = fresh.copy(alpha = 1f, held = false), lastSeenMs = nowMs, missed = 0)
        }
        tracks.clear()
        tracks += next
        return tracks.map { it.box }
    }

    private fun smooth(previous: DetectionBox, incoming: DetectionBox): DetectionBox {
        val alpha = emaAlpha.coerceIn(0.05f, 1f)
        val keep = 1f - alpha
        return incoming.copy(
            left = alpha * incoming.left + keep * previous.left,
            top = alpha * incoming.top + keep * previous.top,
            right = alpha * incoming.right + keep * previous.right,
            bottom = alpha * incoming.bottom + keep * previous.bottom,
            score = incoming.score,
            alpha = 1f,
            held = false,
        )
    }

    companion object {
        const val MATCH_IOU = 0.30f
        const val EMA_ALPHA = 0.65f
        const val GRACE_MS = 400L
        const val HOLD_ALPHA = 0.55f
    }
}
