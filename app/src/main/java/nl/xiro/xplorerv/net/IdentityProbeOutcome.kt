package nl.xiro.xplorerv.net

/**
 * Result of one identity probe. Only [Success] and [Miss] change the cache.
 * [Ignored] is a programming or environment failure and must not count as a miss.
 */
sealed class IdentityProbeOutcome {
    data object Success : IdentityProbeOutcome()
    data class Miss(val reason: String) : IdentityProbeOutcome()
    data class Ignored(val error: Throwable) : IdentityProbeOutcome()
}

fun interface IdentityProbe {
    fun probe(network: android.net.Network, cameraIp: String): IdentityProbeOutcome
}
