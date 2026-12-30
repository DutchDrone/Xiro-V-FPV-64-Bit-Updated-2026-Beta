package nl.xiro.xplorerv.net

data class FittedVideoRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

object VideoFit {
    const val FALLBACK_ASPECT = 16f / 9f

    fun videoAspectRatio(
        width: Int?,
        height: Int?,
        pixelWidthHeightRatio: Float = 1f,
    ): Float {
        val w = width ?: 0
        val h = height ?: 0
        if (w <= 0 || h <= 0) return FALLBACK_ASPECT
        val ratio = if (pixelWidthHeightRatio > 0f) pixelWidthHeightRatio else 1f
        val aspect = (w * ratio) / h.toFloat()
        if (!aspect.isFinite() || aspect <= 0.05f || aspect >= 20f) return FALLBACK_ASPECT
        return aspect
    }

    fun fitRect(
        containerWidth: Float,
        containerHeight: Float,
        videoAspect: Float = FALLBACK_ASPECT,
    ): FittedVideoRect {
        val cw = containerWidth.coerceAtLeast(0f)
        val ch = containerHeight.coerceAtLeast(0f)
        if (cw <= 0f || ch <= 0f) return FittedVideoRect(0f, 0f, 0f, 0f)
        val aspect = if (videoAspect.isFinite() && videoAspect > 0f) videoAspect else FALLBACK_ASPECT
        val containerAspect = cw / ch
        return if (containerAspect > aspect) {
            val height = ch
            val width = height * aspect
            FittedVideoRect(left = (cw - width) / 2f, top = 0f, width = width, height = height)
        } else {
            val width = cw
            val height = width / aspect
            FittedVideoRect(left = 0f, top = (ch - height) / 2f, width = width, height = height)
        }
    }
}
