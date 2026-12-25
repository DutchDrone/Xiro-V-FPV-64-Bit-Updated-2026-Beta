package nl.xiro.xplorerv.net

import kotlin.math.roundToInt

/**
 * Live FPV bitrate for cmd=2014 only. Never maps onto SD recording cmd=2013.
 * KB/s = round(Mbps × 125), so 0.5 Mbps → 63 and 6.0 Mbps → 750.
 */
object LiveStreamBitrate {
    const val MIN_MBPS = 0.5
    const val MAX_MBPS = 6.0
    const val STEP_MBPS = 0.25
    const val DEFAULT_MBPS = 4.5

    fun sanitizeMbps(value: Double): Double {
        val clamped = value.coerceIn(MIN_MBPS, MAX_MBPS)
        val steps = ((clamped - MIN_MBPS) / STEP_MBPS).roundToInt()
        return (MIN_MBPS + steps * STEP_MBPS).coerceIn(MIN_MBPS, MAX_MBPS)
    }

    fun kbps(mbps: Double): Int = (sanitizeMbps(mbps) * 125.0).roundToInt()

    fun kbpsString(mbps: Double): String = kbps(mbps).toString()

    fun label(mbps: Double, dutch: Boolean): String {
        val clean = sanitizeMbps(mbps)
        val mbpsText = if (dutch) {
            String.format(java.util.Locale.GERMANY, "%.2f", clean)
        } else {
            String.format(java.util.Locale.US, "%.2f", clean)
        }
        return "$mbpsText Mbps · ${kbps(clean)} KB/s"
    }
}
