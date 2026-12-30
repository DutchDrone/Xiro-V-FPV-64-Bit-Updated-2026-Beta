package nl.xiro.xplorerv.net

import javax.net.SocketFactory

/**
 * Automatic drone sockets stay on a confirmed drone Network.
 * Missing confirmation never falls back to the default or cellular route.
 */
object DroneTrafficGate {
    fun socketFactory(
        confirmed: Boolean,
        boundFactory: SocketFactory?,
        testBypass: Boolean,
        defaultFactory: SocketFactory = SocketFactory.getDefault(),
    ): SocketFactory {
        if (confirmed && boundFactory != null) return boundFactory
        if (testBypass) return defaultFactory
        return BlockingSocketFactory()
    }

    fun allowLookupFallback(confirmed: Boolean, testBypass: Boolean): Boolean {
        return confirmed || testBypass
    }

    fun notConfirmedMessage(dutch: Boolean): String {
        return if (dutch) "drone-Wi-Fi niet bevestigd" else "drone Wi-Fi not confirmed"
    }
}
