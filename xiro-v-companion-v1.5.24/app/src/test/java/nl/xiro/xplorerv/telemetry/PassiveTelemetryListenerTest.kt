package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class PassiveTelemetryListenerTest {
    @Test
    fun tcpListenerReadsSynthetic98ByteFrameAndSendsZeroApplicationBytes() {
        val receivedByDevice = AtomicInteger(0)
        val server = ServerSocket()
        server.reuseAddress = true
        server.bind(InetSocketAddress("127.0.0.1", 0))
        val port = server.localPort
        val frame = syntheticFrame(98)
        val acceptor = thread(isDaemon = true, name = "mock-tcp") {
            server.soTimeout = 4000
            try {
                val client = server.accept()
                client.soTimeout = 800
                val buf = ByteArray(1024)
                val deadline = System.currentTimeMillis() + 1500
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val n = client.getInputStream().read(buf)
                        if (n > 0) receivedByDevice.addAndGet(n)
                        if (n < 0) break
                    } catch (_: Exception) {
                        break
                    }
                }
                client.getOutputStream().write(frame)
                client.getOutputStream().flush()
                Thread.sleep(400)
                client.close()
            } catch (_: Exception) {
            }
        }

        val listener = PassiveTelemetryListener(connectTimeoutMs = 1500)
        listener.start(listOf(TcpTarget("127.0.0.1", port, "loopback")), emptyList())
        val snapshot = waitForPackets(listener, "127.0.0.1:$port", 1, 4000)
        listener.stop()
        acceptor.join(2000)
        server.close()

        assertEquals(0, listener.applicationBytesSent.get())
        assertEquals(0, receivedByDevice.get())
        assertTrue(snapshot != null)
        assertEquals(98, snapshot!!.lastLength)
        assertTrue(snapshot.lastHints.any { it.contains("98") })
        val jsonl = listener.jsonlText()
        assertTrue(jsonl.contains("\"len\":98"))
        assertTrue(jsonl.contains("\"hex\":"))
        assertTrue(listener.hexLogText().contains(frame.joinToString("") { "%02x".format(it) }))
    }

    @Test
    fun udpListenerReceivesSynthetic99ByteFrameAndSendsZeroApplicationBytes() {
        val bind = DatagramSocket(null)
        bind.reuseAddress = true
        bind.bind(InetSocketAddress("127.0.0.1", 0))
        val port = bind.localPort
        bind.close()

        val receivedByDevice = AtomicInteger(0)
        val frame = syntheticFrame(99)
        val listener = PassiveTelemetryListener()
        listener.start(emptyList(), listOf(port to "loopback-udp"))
        Thread.sleep(250)
        val sender = thread(isDaemon = true, name = "mock-udp") {
            val sock = DatagramSocket()
            sock.soTimeout = 500
            val deadline = System.currentTimeMillis() + 2500
            while (System.currentTimeMillis() < deadline) {
                try {
                    sock.send(
                        DatagramPacket(frame, frame.size, InetAddress.getByName("127.0.0.1"), port),
                    )
                } catch (_: Exception) {
                }
                try {
                    val buf = ByteArray(256)
                    val packet = DatagramPacket(buf, buf.size)
                    sock.receive(packet)
                    receivedByDevice.addAndGet(packet.length)
                } catch (_: Exception) {
                }
                Thread.sleep(150)
            }
            sock.close()
        }

        val snapshot = waitForPackets(listener, "udp-bind:$port", 1, 4000)
        listener.stop()
        sender.join(3000)

        assertEquals(0, listener.applicationBytesSent.get())
        assertEquals(0, receivedByDevice.get())
        assertTrue(snapshot != null)
        assertEquals(99, snapshot!!.lastLength)
        assertTrue(snapshot.lastHints.any { it.contains("99") })
        assertTrue(listener.jsonlText().contains("\"proto\":\"udp\""))
    }

    private fun waitForPackets(
        listener: PassiveTelemetryListener,
        endpoint: String,
        minPackets: Int,
        timeoutMs: Long,
    ): EndpointStats? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val stats = listener.snapshot().firstOrNull { it.endpoint == endpoint }
            if (stats != null && stats.packets >= minPackets) return stats
            Thread.sleep(50)
        }
        return listener.snapshot().firstOrNull { it.endpoint == endpoint }
    }

    private fun syntheticFrame(length: Int): ByteArray {
        val buf = ByteArray(length)
        val label = "SYNTHETIC".toByteArray()
        buf[0] = 0x53
        System.arraycopy(label, 0, buf, 1, label.size)
        var sum = 0
        for (i in 0 until length - 1) sum = (sum + (buf[i].toInt() and 0xFF)) and 0xFF
        buf[length - 1] = sum.toByte()
        return buf
    }
}
