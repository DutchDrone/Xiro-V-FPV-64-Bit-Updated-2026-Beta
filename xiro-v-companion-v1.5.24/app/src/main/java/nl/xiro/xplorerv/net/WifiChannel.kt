package nl.xiro.xplorerv.net

/**
 * Convert Wi-Fi centre frequency in MHz to a channel number.
 * 2.4 GHz: 2412 → ch 1 … 2472 → ch 13, 2484 → ch 14.
 * 5 GHz: (freq − 5000) / 5 when that lands on a valid 5 GHz channel.
 */
object WifiChannel {
    fun fromMhz(frequencyMhz: Int?): Int? {
        val freq = frequencyMhz ?: return null
        if (freq <= 0) return null
        if (freq == 2484) return 14
        if (freq in 2412..2472 && (freq - 2412) % 5 == 0) {
            return (freq - 2412) / 5 + 1
        }
        if (freq in 5000..5900 && (freq - 5000) % 5 == 0) {
            val channel = (freq - 5000) / 5
            return channel.takeIf { it in 1..200 }
        }
        return null
    }

    fun label(channel: Int?): String = channel?.let { "ch $it" } ?: "ch —"
}
