package nl.xiro.xplorerv.vision

object HitBoxNms {
    const val IOU_THRESHOLD = 0.50f

    fun iou(a: DetectionBox, b: DetectionBox): Float {
        val left = maxOf(a.left, b.left)
        val top = maxOf(a.top, b.top)
        val right = minOf(a.right, b.right)
        val bottom = minOf(a.bottom, b.bottom)
        val interW = (right - left).coerceAtLeast(0f)
        val interH = (bottom - top).coerceAtLeast(0f)
        val inter = interW * interH
        if (inter <= 0f) return 0f
        val areaA = ((a.right - a.left) * (a.bottom - a.top)).coerceAtLeast(0f)
        val areaB = ((b.right - b.left) * (b.bottom - b.top)).coerceAtLeast(0f)
        val union = areaA + areaB - inter
        if (union <= 0f) return 0f
        return inter / union
    }

    fun suppress(
        boxes: List<DetectionBox>,
        iouThreshold: Float = IOU_THRESHOLD,
    ): List<DetectionBox> {
        if (boxes.size <= 1) return boxes
        val ordered = boxes.sortedByDescending { it.score }
        val kept = mutableListOf<DetectionBox>()
        ordered.forEach { candidate ->
            val duplicate = kept.any { existing ->
                sameLabel(existing, candidate) && iou(existing, candidate) > iouThreshold
            }
            if (!duplicate) kept += candidate
        }
        return kept
    }

    fun sameLabel(a: DetectionBox, b: DetectionBox): Boolean {
        val left = a.englishLabel.ifBlank { a.labelNl }.trim().lowercase()
        val right = b.englishLabel.ifBlank { b.labelNl }.trim().lowercase()
        return left.isNotEmpty() && left == right
    }
}
