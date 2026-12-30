package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.telemetry.LinkHealth

/**
 * HUD label for requested RTSP mode versus the transport actually in use.
 */
object RtspTransportStatus {
    fun hudLabel(
        requested: RtspTransport,
        activeRtp: String,
        forceTcpFallback: Boolean,
        firstFrameRendered: Boolean,
        startedAtMs: Long,
        nowMs: Long,
        udpTimeoutMs: Long = LinkHealth.RTSP_UDP_FALLBACK_MS,
    ): String {
        val active = activeRtp.trim().uppercase()
        return when (requested) {
            RtspTransport.TCP -> "TCP"
            RtspTransport.UDP -> {
                if (active == "TCP") {
                    "TCP"
                } else if (!firstFrameRendered && startedAtMs > 0L && nowMs - startedAtMs >= udpTimeoutMs) {
                    "UDP timeout"
                } else {
                    // Media3 does not expose a confirmed RTP transport after its own fallback.
                    "UDP (requested)"
                }
            }
            RtspTransport.AUTO -> {
                if (forceTcpFallback || active == "TCP") "TCP (fallback)" else "Auto (UDP requested)"
            }
        }
    }
}
