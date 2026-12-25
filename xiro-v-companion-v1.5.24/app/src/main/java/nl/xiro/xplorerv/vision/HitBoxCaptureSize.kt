package nl.xiro.xplorerv.vision

/**
 * HitBox capture size is a small readback for EfficientDet (320 / 448).
 * Unknown 0×0 falls back to 320×180. Longer side is capped so 1280×720
 * never copies a full-resolution TextureView bitmap.
 */
object HitBoxCaptureSize {
    const val FALLBACK_WIDTH = 320
    const val FALLBACK_HEIGHT = 180
    const val MAX_EDGE = 448

    fun target(
        videoWidth: Int?,
        videoHeight: Int?,
        maxEdge: Int = MAX_EDGE,
    ): Pair<Int, Int> {
        val width = videoWidth ?: 0
        val height = videoHeight ?: 0
        if (width <= 0 || height <= 0) return FALLBACK_WIDTH to FALLBACK_HEIGHT
        val edge = maxEdge.coerceAtLeast(1)
        val longSide = maxOf(width, height)
        if (longSide <= edge) return width to height
        val scale = edge.toFloat() / longSide.toFloat()
        val targetW = (width * scale).toInt().coerceAtLeast(1)
        val targetH = (height * scale).toInt().coerceAtLeast(1)
        return targetW to targetH
    }
}
