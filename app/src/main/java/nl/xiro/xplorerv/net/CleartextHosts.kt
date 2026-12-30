package nl.xiro.xplorerv.net

/**
 * Hosts covered by the static network-security-config cleartext allowlist.
 * Android NSC cannot express CIDR, so 192.168.1.0/24 and 192.168.2.0/24 are
 * listed as individual addresses, plus loopback used by tests.
 */
object CleartextHosts {
    val DEFAULTS_AND_PRESETS: List<String> = listOf(
        "192.168.1.1",
        "192.168.1.3",
        "192.168.1.254",
        "192.168.2.254",
        "127.0.0.1",
        "localhost",
    )

    fun isAllowed(host: String?): Boolean {
        val raw = host?.trim()?.lowercase().orEmpty()
        if (raw.isEmpty()) return false
        if (raw == "localhost" || raw == "127.0.0.1") return true
        val parts = raw.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return octets[0] == 192 && octets[1] == 168 && (octets[2] == 1 || octets[2] == 2)
    }

    fun rtspHost(rtspUrl: String): String? {
        val trimmed = rtspUrl.trim()
        val withoutScheme = trimmed.substringAfter("://", missingDelimiterValue = "")
        if (withoutScheme.isBlank()) return null
        return withoutScheme.substringBefore("/").substringBefore(":").ifBlank { null }
    }
}
