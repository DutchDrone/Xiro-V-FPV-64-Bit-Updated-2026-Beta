package nl.xiro.xplorerv.net

data class StreamStatsSnapshot(
    val width: Int? = null,
    val height: Int? = null,
    val fps: Float? = null,
    val bitrateBps: Int? = null,
    val droppedFrames: Int = 0,
    val transport: String = "UDP",
) {
    fun pill(): String {
        val res = if (width != null && height != null && width > 0 && height > 0) "${width}×${height}" else "—"
        val fpsText = fps?.takeIf { it > 0f }?.let { String.format(java.util.Locale.US, "%.0f fps", it) } ?: "— fps"
        val rate = formatBitrate(bitrateBps)
        return "$res · $fpsText · $rate · drop $droppedFrames · $transport"
    }

    companion object {
        fun formatBitrate(bitrateBps: Int?): String {
            if (bitrateBps == null || bitrateBps <= 0) return "— kbps"
            return if (bitrateBps >= 1_000_000) {
                String.format(java.util.Locale.US, "%.1f Mbps", bitrateBps / 1_000_000.0)
            } else {
                "${bitrateBps / 1000} kbps"
            }
        }
    }
}

object StreamStatsStore {
    @Volatile
    var last: StreamStatsSnapshot = StreamStatsSnapshot()
}

object LiveBitrateStore {
    @Volatile
    var lastRequestedKbps: String? = null

    @Volatile
    var lastReadbackKbps: String? = null

    fun resetForTests() {
        lastRequestedKbps = null
        lastReadbackKbps = null
    }
}
