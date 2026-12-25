package nl.xiro.xplorerv.net

/**
 * Privacy-safe proven RTSP transport memory. Keys are cameraIp|gateway hashes.
 * Never stores GPS, SSID, or BSSID.
 */
object ProvenRtspTransportStore {
    fun parse(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(';').mapNotNull { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = entry.substring(0, idx).trim()
            val value = entry.substring(idx + 1).trim().uppercase()
            if (key.isBlank() || (value != "TCP" && value != "UDP")) null else key to value
        }.toMap()
    }

    fun render(map: Map<String, String>): String {
        return map.entries.joinToString(";") { "${it.key}=${it.value}" }
    }

    fun remember(raw: String?, fingerprint: String, transport: String): String {
        val next = parse(raw).toMutableMap()
        val normalized = transport.uppercase()
        if (normalized == "TCP" || normalized == "UDP") {
            next[fingerprint] = normalized
        }
        return render(next)
    }

    fun proven(raw: String?, fingerprint: String): String? = parse(raw)[fingerprint]
}
