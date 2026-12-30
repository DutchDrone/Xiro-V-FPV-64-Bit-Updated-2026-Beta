package nl.xiro.xplorerv.net

/**
 * Novatek cmd=2013 / cmd=2014 `str=` is KByte/sec (KB/s), not kbit/s.
 * Mbps = KB/s * 8 / 1000.
 */
object BitrateMath {
    fun kbPerSecToMbps(kbPerSec: Double): Double = kbPerSec * 8.0 / 1000.0

    fun mbpsToKbPerSec(mbps: Double): Double = mbps * 1000.0 / 8.0

    fun parseKbPerSec(raw: String?): Double? {
        val value = raw?.trim()?.toDoubleOrNull() ?: return null
        if (!value.isFinite() || value < 0.0) return null
        return value
    }

    fun formatMbps(kbPerSec: String?): String? {
        val kb = parseKbPerSec(kbPerSec) ?: return null
        return formatMbps(kbPerSecToMbps(kb))
    }

    fun formatMbps(mbps: Double): String {
        val rounded = kotlin.math.round(mbps * 10.0) / 10.0
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", rounded)
        }
    }
}

data class MovieBitratePreset(
    val kbPerSec: String,
    val mbpsLabel: String,
) {
    fun label(): String = "$mbpsLabel Mbps ($kbPerSec KB/s)"
}

object MovieBitratePresets {
    val ALL = listOf(
        MovieBitratePreset("1500", "12"),
        MovieBitratePreset("2000", "16"),
        MovieBitratePreset("2500", "20"),
        MovieBitratePreset("3000", "24"),
        MovieBitratePreset("3750", "30"),
        MovieBitratePreset("4500", "36"),
    )
}
