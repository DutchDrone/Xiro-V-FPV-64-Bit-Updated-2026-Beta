package nl.xiro.xplorerv.net

import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * Used when the drone Wi-Fi is not confirmed. Never falls back to cellular or the default route.
 */
class BlockingSocketFactory(
    private val reason: String = "drone Wi-Fi not confirmed",
) : SocketFactory() {
    override fun createSocket(): Socket = throw IOException(reason)

    override fun createSocket(host: String?, port: Int): Socket = throw IOException(reason)

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        throw IOException(reason)

    override fun createSocket(host: InetAddress?, port: Int): Socket = throw IOException(reason)

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int,
    ): Socket = throw IOException(reason)
}
