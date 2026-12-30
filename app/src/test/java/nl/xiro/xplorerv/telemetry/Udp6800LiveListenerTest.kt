package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

class Udp6800LiveListenerTest {
    @Test
    fun bindsPassivelyDecodesVectorAndSendsZeroBytes() {
        val probe = DatagramSocket(null)
        probe.reuseAddress = true
        probe.bind(InetSocketAddress("127.0.0.1", 0))
        val port = probe.localPort
        probe.close()

        val binder = object : SocketBinder {
            var binds = 0
            override fun bindTcp(socket: java.net.Socket) {}
            override fun bindUdp(socket: DatagramSocket) {
                binds += 1
            }
            override fun lookup(host: String) = InetAddress.getByName(host)
        }
        val listener = Udp6800LiveListener(binder, port)
        listener.start()
        Thread.sleep(200)
        val frame = hex("0a62010e7e51425c8f9c4086c99c40bf7d5142aad946c0051a0c190a0001ff969d9695959998c10000bcff049500a70200020000300003001ff6ffdbfffbffffff0000000014098d010000a7000000290002001d000076ba0000000000feffe1c68f")
        val sender = DatagramSocket()
        repeat(6) {
            sender.send(DatagramPacket(frame, frame.size, InetAddress.getByName("127.0.0.1"), port))
            Thread.sleep(180)
        }
        val deadline = System.currentTimeMillis() + 3000
        var snap = listener.snapshot()
        while (System.currentTimeMillis() < deadline && snap.validPackets < 6) {
            Thread.sleep(40)
            snap = listener.snapshot()
        }
        sender.close()
        val liveHz = snap.hz
        listener.stop()
        val stopped = listener.snapshot()

        assertEquals(0, listener.applicationBytesSent.get())
        assertTrue(binder.binds >= 1)
        assertTrue(snap.validPackets >= 1)
        assertTrue(snap.listening)
        assertTrue(liveHz > 2.0)
        assertTrue(liveHz < 12.0)
        assertTrue(stopped.validPackets >= 1)
        assertTrue(stopped.hz > 2.0)
        assertEquals(0, snap.badChecksum)
        assertFalse(snap.lastFrame == null)
        assertEquals("Z", snap.lastFrame!!.headingCardinal)
        assertTrue(snap.jsonl.contains("\"dport\":$port") || snap.jsonl.contains("udp-bind:$port"))
        assertTrue(snap.jsonl.contains("0a6201"))
    }

    private fun hex(text: String): ByteArray =
        text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
