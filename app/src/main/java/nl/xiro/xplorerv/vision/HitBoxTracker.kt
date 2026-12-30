package nl.xiro.xplorerv.vision

/**
 * Lightweight class-aware tracker: greedy IoU match, EMA smooth, 600 ms hold,
 * score hysteresis, and stable track ids.
 */
class HitBoxTracker(
    private val matchIou: Float = MATCH_IOU,
    private val emaAlpha: Float = EMA_ALPHA,
    private val graceMs: Long = GRACE_MS,
) {
    private data class Track(
        val id: Int,
        val box: DetectionBox,
        val lastSeenMs: Long,
        val hits: Int,
    )

    private val tracks = mutableListOf<Track>()
    private var nextId = 1

    fun reset() {
        tracks.clear()
        nextId = 1
    }

    fun update(
        detections: List<DetectionBox>,
        nowMs: Long,
        scoreThreshold: Float = 0f,
    ): List<DetectionBox> {
        val unmatched = detections.toMutableList()
        val assigned = BooleanArray(tracks.size)
        val next = mutableListOf<Track>()
        val pairs = mutableListOf<Triple<Int, Int, Float>>()
        tracks.forEachIndexed { trackIndex, track ->
            unmatched.forEachIndexed { detIndex, detection ->
                if (!HitBoxNms.sameLabel(track.box, detection)) return@forEachIndexed
                if (!accepts(detection.score, track.hits, scoreThreshold)) return@forEachIndexed
                val iou = HitBoxNms.iou(track.box, detection)
                if (iou >= matchIou) pairs += Triple(trackIndex, detIndex, iou)
            }
        }
        val usedDet = BooleanArray(unmatched.size)
        pairs.sortedByDescending { it.third }.forEach { (trackIndex, detIndex, _) ->
            if (assigned[trackIndex] || usedDet[detIndex]) return@forEach
            assigned[trackIndex] = true
            usedDet[detIndex] = true
            val track = tracks[trackIndex]
            val match = unmatched[detIndex]
            next += Track(
                id = track.id,
                box = smooth(track.box, match).copy(trackId = track.id),
                lastSeenMs = nowMs,
                hits = track.hits + 1,
            )
        }
        tracks.forEachIndexed { trackIndex, track ->
            if (assigned[trackIndex]) return@forEachIndexed
            if (nowMs - track.lastSeenMs <= graceMs) {
                next += Track(
                    id = track.id,
                    box = track.box.copy(alpha = HOLD_ALPHA, held = true, trackId = track.id),
                    lastSeenMs = track.lastSeenMs,
                    hits = track.hits,
                )
            }
        }
        unmatched.forEachIndexed { detIndex, fresh ->
            if (usedDet[detIndex]) return@forEachIndexed
            if (fresh.score + 1e-4f < scoreThreshold) return@forEachIndexed
            val id = nextId++
            next += Track(
                id = id,
                box = fresh.copy(alpha = 1f, held = false, trackId = id),
                lastSeenMs = nowMs,
                hits = 1,
            )
        }
        tracks.clear()
        tracks += next
        return tracks.map { it.box }
    }

    private fun accepts(score: Float, hits: Int, threshold: Float): Boolean {
        if (threshold <= 0f) return true
        if (hits >= ESTABLISHED_HITS) {
            val floor = (threshold - HYSTERESIS).coerceAtLeast(MIN_HYSTERESIS)
            return score + 1e-4f >= floor
        }
        return score + 1e-4f >= threshold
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
        const val EMA_ALPHA = 0.50f
        const val GRACE_MS = 600L
        const val HOLD_ALPHA = 0.55f
        const val ESTABLISHED_HITS = 2
        const val HYSTERESIS = 0.15f
        const val MIN_HYSTERESIS = 0.25f
    }
}
