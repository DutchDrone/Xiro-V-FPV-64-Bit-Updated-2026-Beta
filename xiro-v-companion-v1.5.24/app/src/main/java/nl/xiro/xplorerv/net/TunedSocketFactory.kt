package nl.xiro.xplorerv.net

import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

class TunedSocketFactory(
    private val delegate: SocketFactory,
    private val receiveBufferBytes: Int = 256 * 1024,
) : SocketFactory() {
    override fun createSocket(): Socket = tune(delegate.createSocket())

    override fun createSocket(host: String, port: Int): Socket = tune(delegate.createSocket(host, port))

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        tune(delegate.createSocket(host, port, localHost, localPort))

    override fun createSocket(host: InetAddress, port: Int): Socket = tune(delegate.createSocket(host, port))

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        tune(delegate.createSocket(address, port, localAddress, localPort))

    private fun tune(socket: Socket): Socket {
        runCatching { socket.tcpNoDelay = true }
        runCatching { socket.receiveBufferSize = receiveBufferBytes.coerceAtLeast(256 * 1024) }
        runCatching { socket.sendBufferSize = receiveBufferBytes.coerceAtLeast(256 * 1024) }
        return socket
    }
}
