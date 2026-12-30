package nl.xiro.xplorerv.ui.fpv

/**
 * Client-side preview zoom on the live TextureView.
 * Independent of camera cmd=2031.
 */
object PreviewZoom {
    const val MIN = 1.0f
    const val MAX = 4.0f
    const val RESET = 1.0f

    fun clamp(value: Float): Float = value.coerceIn(MIN, MAX)

    fun applyPinch(current: Float, zoomChange: Float): Float = clamp(current * zoomChange)

    fun label(scale: Float): String {
        val rounded = (kotlin.math.round(clamp(scale) * 10f) / 10f)
        return if (rounded == rounded.toInt().toFloat()) {
            "${rounded.toInt()}×"
        } else {
            String.format(java.util.Locale.US, "%.1f×", rounded)
        }
    }
}
