package nl.xiro.xplorerv.net

import java.security.MessageDigest

enum class NetworkBindState {
    SEARCHING,
    CANDIDATE,
    CONFIRMED,
}

data class NetworkLinkView(
    val networkId: String,
    val wifi: Boolean,
    val deviceIp: String?,
    val prefixLength: Int?,
    val gateway: String?,
    val routeDestinations: List<String> = emptyList(),
    val hasInternet: Boolean = false,
)

data class NetworkDecision(
    val state: NetworkBindState,
    val selectedId: String?,
    val reason: String,
)

/**
 * Pure Wi-Fi selection: a 192.168.1/2 address is only a candidate until the
 * configured camera / flight-controller subnet or route matches.
 */
object DroneNetworkPolicy {
    fun decide(
        links: List<NetworkLinkView>,
        cameraIp: String,
        flightControllerIp: String,
    ): NetworkDecision {
        val wifi = links.filter { it.wifi }
        if (wifi.isEmpty()) {
            return NetworkDecision(NetworkBindState.SEARCHING, null, "no wifi")
        }
        val confirmed = wifi.firstOrNull { confirms(it, cameraIp, flightControllerIp) }
        if (confirmed != null) {
            return NetworkDecision(NetworkBindState.CONFIRMED, confirmed.networkId, "subnet-or-route")
        }
        val candidate = wifi.firstOrNull { looksLikeDroneLan(it.deviceIp) }
        if (candidate != null) {
            return NetworkDecision(NetworkBindState.CANDIDATE, candidate.networkId, "unvalidated drone-like lan")
        }
        return NetworkDecision(NetworkBindState.SEARCHING, wifi.first().networkId, "wifi without drone route")
    }

    fun confirms(link: NetworkLinkView, cameraIp: String, flightControllerIp: String): Boolean {
        if (!link.wifi) return false
        val device = link.deviceIp ?: return false
        val prefix = link.prefixLength ?: 24
        val cameraMatch = sameSubnet(device, cameraIp, prefix) || routeMentions(link, cameraIp)
        val fcMatch = sameSubnet(device, flightControllerIp, prefix) || routeMentions(link, flightControllerIp)
        return cameraMatch || fcMatch
    }

    fun looksLikeDroneLan(deviceIp: String?): Boolean {
        if (deviceIp.isNullOrBlank()) return false
        return deviceIp.startsWith("192.168.1.") || deviceIp.startsWith("192.168.2.")
    }

    fun sameSubnet(deviceIp: String, targetIp: String, prefixLength: Int): Boolean {
        val device = ipv4ToInt(deviceIp) ?: return false
        val target = ipv4ToInt(targetIp) ?: return false
        val prefix = prefixLength.coerceIn(0, 32)
        if (prefix == 0) return true
        val mask = if (prefix == 32) -1 else (-1 shl (32 - prefix))
        return (device and mask) == (target and mask)
    }

    fun validRssi(rssi: Int?): Boolean {
        if (rssi == null) return false
        return rssi in -126..-1
    }

    fun fingerprint(cameraIp: String, gatewayIp: String?): String {
        val material = cameraIp.trim() + "|" + (gatewayIp?.trim().orEmpty().ifBlank { "none" })
        val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun routeMentions(link: NetworkLinkView, host: String): Boolean {
        return link.routeDestinations.any { dest ->
            dest == host || dest.startsWith("$host/") || sameSubnet(dest.substringBefore("/"), host, dest.substringAfter("/", "24").toIntOrNull() ?: 24)
        }
    }

    private fun ipv4ToInt(ip: String): Int? {
        val parts = ip.split('.')
        if (parts.size != 4) return null
        var value = 0
        for (part in parts) {
            val octet = part.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            value = (value shl 8) or octet
        }
        return value
    }
}

class WifiLossDeduper {
    private var lastLostEpoch: Long = Long.MIN_VALUE
    private var lastRecoveryEpoch: Long = Long.MIN_VALUE

    @Synchronized
    fun onLost(epoch: Long): Boolean {
        if (epoch == lastLostEpoch) return false
        lastLostEpoch = epoch
        return true
    }

    @Synchronized
    fun onRecovered(epoch: Long): Boolean {
        if (epoch == lastRecoveryEpoch) return false
        lastRecoveryEpoch = epoch
        return true
    }
}
