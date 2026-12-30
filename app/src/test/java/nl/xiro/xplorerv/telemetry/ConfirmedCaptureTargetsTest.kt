package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class ConfirmedCaptureTargetsTest {
    @Test
    fun defaultTcpCaptureUsesConfirmedOpenPortsOnly() {
        val targets = ConfirmedCaptureTargets.tcp(AppSettings.defaults())
        assertEquals(listOf(6666, 6662, 6660), targets.map { it.port })
        assertTrue(targets.all { it.host == "192.168.2.254" })
        assertFalse(ConfirmedCaptureTargets.udp(AppSettings.defaults()).any { it.first == 7088 })
        assertFalse(ConfirmedCaptureTargets.udp(AppSettings.defaults()).any { it.first == 8666 })
    }

    @Test
    fun wifiAwareBinderIsInvokedAndListenerSendsZeroBytesOnThreePorts() {
        val binds = AtomicInteger(0)
        val received = AtomicInteger(0)
        val servers = (1..3).map {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("127.0.0.1", 0))
            }
        }
        val ports = servers.map { it.localPort }
        val acceptors = servers.map { server ->
            thread(isDaemon = true) {
                server.soTimeout = 4000
                try {
                    val client = server.accept()
                    client.soTimeout = 800
                    val buf = ByteArray(256)
                    try {
                        val n = client.getInputStream().read(buf)
                        if (n > 0) received.addAndGet(n)
                    } catch (_: Exception) {
                    }
                    client.getOutputStream().write(ByteArray(8) { 0x53 })
                    Thread.sleep(200)
                    client.close()
                } catch (_: Exception) {
                }
            }
        }
        val binder = object : SocketBinder {
            override fun bindTcp(socket: Socket) {
                binds.incrementAndGet()
            }
            override fun bindUdp(socket: java.net.DatagramSocket) {}
            override fun lookup(host: String) = java.net.InetAddress.getByName(host)
        }
        val listener = PassiveTelemetryListener(binder, connectTimeoutMs = 1500)
        listener.start(ports.map { TcpTarget("127.0.0.1", it, "confirmed") }, emptyList())
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline && listener.snapshot().count { it.packets > 0 } < 3) {
            Thread.sleep(50)
        }
        listener.stop()
        acceptors.forEach { it.join(1000) }
        servers.forEach { it.close() }
        assertEquals(0, listener.applicationBytesSent.get())
        assertEquals(0, received.get())
        assertTrue(binds.get() >= 3)
    }
}
