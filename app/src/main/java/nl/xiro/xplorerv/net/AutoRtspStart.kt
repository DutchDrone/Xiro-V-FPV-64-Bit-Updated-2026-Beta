package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.RtspTransport

object AutoRtspStart {
    fun useTcp(
        transport: RtspTransport,
        forceTcpFallback: Boolean,
        provenTransport: String?,
    ): Boolean {
        return when (transport) {
            RtspTransport.TCP -> true
            RtspTransport.UDP -> false
            RtspTransport.AUTO -> forceTcpFallback
        }
    }

    fun shouldFallback(
        transport: RtspTransport,
        running: Boolean,
        firstFrameRendered: Boolean,
        startedAtMs: Long,
        nowMs: Long,
        rtpTransport: String,
        alreadyFellBack: Boolean,
        fallbackMs: Long,
    ): Boolean {
        if (transport != RtspTransport.AUTO) return false
        if (!running || firstFrameRendered || alreadyFellBack) return false
        if (startedAtMs <= 0L) return false
        return nowMs - startedAtMs >= fallbackMs
    }

    fun fallbackTargetTcp(currentRtp: String): Boolean = currentRtp != "TCP"
}
