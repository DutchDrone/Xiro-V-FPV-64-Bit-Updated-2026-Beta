package nl.xiro.xplorerv.net

object WifiRadarFormat {
    const val MISSING_DBM = "— dBm"

    fun dbm(rssiDbm: Int?): String {
        val rssi = rssiDbm ?: return MISSING_DBM
        if (!DroneNetworkPolicy.validRssi(rssi)) return MISSING_DBM
        return "−${-rssi} dBm"
    }

    fun mbps(linkSpeedMbps: Int?): String {
        val speed = linkSpeedMbps ?: return "— Mbps"
        if (speed <= 0) return "— Mbps"
        return "$speed Mbps"
    }

    fun hudBadge(rssiDbm: Int?, channel: Int?): String {
        return "${dbm(rssiDbm)} · ${WifiChannel.label(channel)}"
    }

    fun quality(rssiDbm: Int?, dutch: Boolean): String {
        val rssi = rssiDbm?.takeIf { DroneNetworkPolicy.validRssi(it) }
            ?: return if (dutch) "onbekend" else "unknown"
        return when {
            rssi >= -55 -> if (dutch) "uitstekend" else "excellent"
            rssi >= -66 -> if (dutch) "goed" else "good"
            rssi >= -77 -> if (dutch) "matig" else "fair"
            else -> if (dutch) "zwak" else "weak"
        }
    }

    fun lockPill(acquired: Boolean, enabled: Boolean, dutch: Boolean): String {
        return when {
            !enabled -> if (dutch) "lock uit" else "lock off"
            acquired -> if (dutch) "low-latency lock aan" else "low-latency lock on"
            else -> if (dutch) "lock vrij" else "lock idle"
        }
    }

    fun bindPill(bound: Boolean, dutch: Boolean): String {
        return if (bound) {
            if (dutch) "Wi-Fi vastgezet" else "Wi-Fi pinned"
        } else {
            if (dutch) "niet vastgezet" else "not pinned"
        }
    }
}
