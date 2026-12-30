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
 * Pure Wi-Fi selection: routes, subnets, the repeater IP and the FC IP only
 * make a network a CANDIDATE. CONFIRMED requires a validated camera identity
 * response on that same network.
 */
object DroneNetworkPolicy {
    fun decide(
        links: List<NetworkLinkView>,
        cameraIp: String,
        flightControllerIp: String,
        repeaterIp: String = "",
        cameraReachable: Boolean = false,
        cameraReachableNetworkId: String? = null,
    ): NetworkDecision {
        val wifi = links.filter { it.wifi }
        if (wifi.isEmpty()) {
            return NetworkDecision(NetworkBindState.SEARCHING, null, "no wifi")
        }
        val confirmed = wifi.firstOrNull {
            confirms(it, cameraIp, flightControllerIp, repeaterIp, cameraReachable, cameraReachableNetworkId)
        }
        if (confirmed != null) {
            return NetworkDecision(NetworkBindState.CONFIRMED, confirmed.networkId, "camera-identity")
        }
        val candidate = wifi.firstOrNull {
            looksLikeDroneLan(it.deviceIp) || subnetOrRouteMatch(it, cameraIp, flightControllerIp, repeaterIp)
        }
        if (candidate != null) {
            return NetworkDecision(NetworkBindState.CANDIDATE, candidate.networkId, "unvalidated drone-like lan")
        }
        return NetworkDecision(NetworkBindState.SEARCHING, wifi.first().networkId, "wifi without drone route")
    }

    @Suppress("UNUSED_PARAMETER")
    fun confirms(
        link: NetworkLinkView,
        cameraIp: String,
        flightControllerIp: String,
        repeaterIp: String = "",
        cameraReachable: Boolean = false,
        cameraReachableNetworkId: String? = null,
    ): Boolean {
        if (!link.wifi) return false
        val prefix = link.prefixLength ?: return false
        if (prefix !in 1..32) return false
        if (link.deviceIp.isNullOrBlank()) return false
        return cameraReachable &&
            (cameraReachableNetworkId == null || link.networkId == cameraReachableNetworkId)
    }

    fun subnetOrRouteMatch(
        link: NetworkLinkView,
        cameraIp: String,
        flightControllerIp: String,
        repeaterIp: String = "",
    ): Boolean {
        if (!link.wifi) return false
        val device = link.deviceIp ?: return false
        val prefix = link.prefixLength ?: return false
        if (prefix !in 1..32) return false
        val targets = listOf(cameraIp, flightControllerIp, repeaterIp).filter { it.isNotBlank() }
        return targets.any { target ->
            sameSubnet(device, target, prefix) || routeMentions(link, target)
        }
    }

    fun looksLikeDroneLan(deviceIp: String?): Boolean {
        if (deviceIp.isNullOrBlank()) return false
        return deviceIp.startsWith("192.168.1.") || deviceIp.startsWith("192.168.2.")
    }

    fun sameSubnet(deviceIp: String, targetIp: String, prefixLength: Int): Boolean {
        val device = ipv4ToInt(deviceIp) ?: return false
        val target = ipv4ToInt(targetIp) ?: return false
        if (prefixLength !in 1..32) return false
        val prefix = prefixLength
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

    fun isDefaultRoute(destination: String): Boolean {
        val raw = destination.trim()
        if (raw.equals("0.0.0.0/0", ignoreCase = true) || raw == "0.0.0.0") return true
        if (raw.equals("::/0", ignoreCase = true) || raw == "::") return true
        val prefix = raw.substringAfter("/", missingDelimiterValue = "").toIntOrNull()
        return prefix != null && prefix <= 0
    }

    private fun routeMentions(link: NetworkLinkView, host: String): Boolean {
        return link.routeDestinations.any { dest ->
            if (isDefaultRoute(dest)) return@any false
            val prefix = dest.substringAfter("/", missingDelimiterValue = "").toIntOrNull() ?: return@any false
            if (prefix !in 1..32) return@any false
            dest == host || dest.startsWith("$host/") || sameSubnet(dest.substringBefore("/"), host, prefix)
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
