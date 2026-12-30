package nl.xiro.xplorerv.net

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.net.SocketAddress
import java.nio.channels.SocketChannel
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory

/**
 * Counts RTSP/TCP payload bytes read by Media3. HTTP stays on the uncounted factory.
 */
object StreamByteCounter {
    private val bytes = AtomicLong(0)

    fun add(count: Int) {
        if (count > 0) bytes.addAndGet(count.toLong())
    }

    fun snapshot(): Long = bytes.get()

    fun reset() {
        bytes.set(0)
    }
}

class CountingSocketFactory(
    private val inner: SocketFactory,
    private val counter: StreamByteCounter = StreamByteCounter,
) : SocketFactory() {
    override fun createSocket(): Socket = ByteCountingSocket(inner.createSocket(), counter)

    override fun createSocket(host: String?, port: Int): Socket =
        ByteCountingSocket(inner.createSocket(host, port), counter)

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        ByteCountingSocket(inner.createSocket(host, port, localHost, localPort), counter)

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        ByteCountingSocket(inner.createSocket(host, port), counter)

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int,
    ): Socket = ByteCountingSocket(inner.createSocket(address, port, localAddress, localPort), counter)
}

private class ByteCountingSocket(
    private val inner: Socket,
    private val counter: StreamByteCounter,
) : Socket() {
    @Throws(IOException::class)
    override fun connect(endpoint: SocketAddress?) = inner.connect(endpoint)

    @Throws(IOException::class)
    override fun connect(endpoint: SocketAddress?, timeout: Int) = inner.connect(endpoint, timeout)

    @Throws(IOException::class)
    override fun bind(bindpoint: SocketAddress?) = inner.bind(bindpoint)

    override fun getInputStream(): InputStream = CountingInputStream(inner.getInputStream(), counter)

    override fun getOutputStream() = inner.getOutputStream()

    override fun close() = inner.close()

    override fun isConnected(): Boolean = inner.isConnected

    override fun isBound(): Boolean = inner.isBound

    override fun isClosed(): Boolean = inner.isClosed

    override fun isInputShutdown(): Boolean = inner.isInputShutdown

    override fun isOutputShutdown(): Boolean = inner.isOutputShutdown

    override fun setSoTimeout(timeout: Int) = inner.setSoTimeout(timeout)

    override fun getSoTimeout(): Int = inner.soTimeout

    override fun setTcpNoDelay(on: Boolean) = inner.setTcpNoDelay(on)

    override fun getTcpNoDelay(): Boolean = inner.tcpNoDelay

    override fun setKeepAlive(on: Boolean) = inner.setKeepAlive(on)

    override fun getKeepAlive(): Boolean = inner.keepAlive

    override fun getInetAddress(): InetAddress? = inner.inetAddress

    override fun getPort(): Int = inner.port

    override fun getLocalAddress(): InetAddress = inner.localAddress

    override fun getLocalPort(): Int = inner.localPort

    override fun getRemoteSocketAddress(): SocketAddress? = inner.remoteSocketAddress

    override fun getLocalSocketAddress(): SocketAddress? = inner.localSocketAddress

    override fun shutdownInput() = inner.shutdownInput()

    override fun shutdownOutput() = inner.shutdownOutput()

    override fun setReuseAddress(on: Boolean) = inner.setReuseAddress(on)

    override fun getReuseAddress(): Boolean = inner.reuseAddress

    override fun setReceiveBufferSize(size: Int) = inner.setReceiveBufferSize(size)

    override fun getReceiveBufferSize(): Int = inner.receiveBufferSize

    override fun setSendBufferSize(size: Int) = inner.setSendBufferSize(size)

    override fun getSendBufferSize(): Int = inner.sendBufferSize

    override fun setSoLinger(on: Boolean, linger: Int) = inner.setSoLinger(on, linger)

    override fun getSoLinger(): Int = inner.soLinger

    override fun setTrafficClass(tc: Int) = inner.setTrafficClass(tc)

    override fun getTrafficClass(): Int = inner.trafficClass

    override fun getChannel(): SocketChannel? = inner.channel

    override fun setOOBInline(on: Boolean) = inner.setOOBInline(on)

    override fun getOOBInline(): Boolean = inner.oobInline

    override fun setPerformancePreferences(connectionTime: Int, latency: Int, bandwidth: Int) =
        inner.setPerformancePreferences(connectionTime, latency, bandwidth)
}

private class CountingInputStream(
    inner: InputStream,
    private val counter: StreamByteCounter,
) : FilterInputStream(inner) {
    override fun read(): Int {
        val value = super.read()
        if (value >= 0) counter.add(1)
        return value
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) counter.add(n)
        return n
    }
}
