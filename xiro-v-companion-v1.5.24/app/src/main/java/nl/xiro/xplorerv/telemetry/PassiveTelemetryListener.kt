package nl.xiro.xplorerv.telemetry

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class TcpTarget(val host: String, val port: Int, val role: String)

data class EndpointStats(
    val endpoint: String,
    val role: String,
    val proto: String,
    val status: String,
    val packets: Int,
    val bytes: Long,
    val lastLength: Int?,
    val lastHexPreview: String?,
    val lastHints: List<String>,
)

/**
 * Passieve listener: TCP verbindt en leest alleen, UDP bindt en ontvangt alleen.
 * Er worden bewust 0 applicatiebytes naar de drone geschreven.
 */
class PassiveTelemetryListener(
    private val binder: SocketBinder = SocketBinder.Default,
    private val connectTimeoutMs: Int = 2000,
) {
    private val running = AtomicBoolean(false)
    private val threads = CopyOnWriteArrayList<Thread>()
    private val sockets = CopyOnWriteArrayList<AutoCloseable>()
    private val stats = ConcurrentHashMap<String, MutableStats>()
    private val jsonl = CopyOnWriteArrayList<String>()
    private val startedAt = AtomicLong(0)
    private val session = AtomicInteger(0)
    val applicationBytesSent = AtomicInteger(0)

    fun start(tcpTargets: List<TcpTarget>, udpPorts: List<Pair<Int, String>>) {
        if (!running.compareAndSet(false, true)) return
        val mySession = session.incrementAndGet()
        startedAt.set(nl.xiro.xplorerv.time.Clocks.elapsedRealtime())
        applicationBytesSent.set(0)
        jsonl.clear()
        stats.clear()
        tcpTargets.forEach { target ->
            val endpoint = "${target.host}:${target.port}"
            stats[endpoint] = MutableStats(endpoint, target.role, "tcp", "verbinden…")
            val thread = Thread({ runTcp(target, mySession) }, "xiro-tcp-$endpoint")
            thread.isDaemon = true
            threads += thread
            thread.start()
        }
        udpPorts.forEach { (port, role) ->
            val endpoint = "udp-bind:$port"
            stats[endpoint] = MutableStats(endpoint, role, "udp", "binden…")
            val thread = Thread({ runUdp(port, role, mySession) }, "xiro-udp-$port")
            thread.isDaemon = true
            threads += thread
            thread.start()
        }
    }

    fun stop() {
        running.set(false)
        session.incrementAndGet()
        sockets.forEach {
            try {
                it.close()
            } catch (_: Exception) {
            }
        }
        sockets.clear()
        threads.forEach { it.interrupt() }
        threads.clear()
        stats.values.forEach { current ->
            if (current.status.startsWith("verbonden") || current.status.startsWith("gebonden") || current.status.startsWith("verbinden") || current.status.startsWith("binden")) {
                current.status = "gestopt"
            }
        }
    }

    private fun active(mySession: Int): Boolean = running.get() && session.get() == mySession

    fun isRunning(): Boolean = running.get()

    fun snapshot(): List<EndpointStats> = stats.values.map { it.toPublic() }.sortedBy { it.endpoint }

    fun jsonlText(): String = jsonl.joinToString("\n")

    fun hexLogText(): String = jsonl.joinToString("\n") { line ->
        val hex = Regex("\"hex\":\"([0-9a-f]*)\"").find(line)?.groupValues?.get(1)
        hex ?: line
    }

    private fun runTcp(target: TcpTarget, mySession: Int) {
        val endpoint = "${target.host}:${target.port}"
        val current = stats[endpoint] ?: return
        while (active(mySession)) {
            val socket = Socket()
            sockets += socket
            try {
                binder.bindTcp(socket)
                val address = binder.lookup(target.host)
                socket.connect(InetSocketAddress(address, target.port), connectTimeoutMs)
                socket.soTimeout = 1000
                current.status = "verbonden, alleen lezen"
                recordEvent("tcp_connected", endpoint, mapOf("role" to target.role))
                val input = socket.getInputStream()
                val buf = ByteArray(65535)
                while (active(mySession)) {
                    val n = try {
                        input.read(buf)
                    } catch (_: java.net.SocketTimeoutException) {
                        continue
                    }
                    if (n < 0) {
                        current.status = if (target.port == 6660) {
                            "peer sloot, opnieuw verbinden"
                        } else {
                            "peer sloot verbinding"
                        }
                        recordEvent("tcp_closed_by_peer", endpoint, mapOf("reconnect" to "ja"))
                        if (LinkHealth.isExpectedTcp6660Close(target.port)) {
                            LinkEventLog.record("tcp6660", "reconnect", "peer sloot TCP 6660 (normaal FC-gedrag)")
                        } else {
                            LinkEventLog.record("tcp", "drop", "peer sloot $endpoint")
                        }
                        break
                    }
                    if (n == 0) continue
                    val data = buf.copyOf(n)
                    val local = socket.localSocketAddress as? InetSocketAddress
                    recordPacket(
                        proto = "tcp",
                        endpoint = endpoint,
                        src = target.host,
                        sport = target.port,
                        dst = local?.address?.hostAddress ?: "?",
                        dport = local?.port ?: 0,
                        data = data,
                        stats = current,
                    )
                }
            } catch (e: Exception) {
                if (active(mySession)) {
                    if (target.port == 6660 && isPeerClose(e)) {
                        current.status = "peer sloot, opnieuw verbinden"
                        recordEvent("tcp_closed_by_peer", endpoint, mapOf("reconnect" to "ja"))
                        LinkEventLog.record("tcp6660", "reconnect", "TCP 6660 opnieuw verbinden na peer-close")
                    } else {
                        current.status = "fout: ${e.javaClass.simpleName}: ${e.message}"
                        recordEvent("tcp_connect_failed", endpoint, mapOf("error" to (e.message ?: "")))
                        LinkEventLog.record("tcp", "drop", "${e.javaClass.simpleName}: ${e.message ?: ""}")
                    }
                }
            } finally {
                try {
                    socket.close()
                } catch (_: Exception) {
                }
                sockets.remove(socket)
            }
            if (active(mySession)) {
                try {
                    val wait = if (target.port == 6660) LinkHealth.TCP_6660_RECONNECT_MS else LinkHealth.backoffMs(1)
                    Thread.sleep(wait)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun runUdp(port: Int, role: String, mySession: Int) {
        val endpoint = "udp-bind:$port"
        val current = stats[endpoint] ?: return
        val socket = DatagramSocket(null)
        sockets += socket
        try {
            socket.reuseAddress = true
            binder.bindUdp(socket)
            socket.bind(InetSocketAddress(port))
            socket.soTimeout = 1000
            current.status = "gebonden, alleen ontvangen"
            recordEvent("udp_bound", "0.0.0.0:$port", mapOf("role" to role))
            val buf = ByteArray(65535)
            while (active(mySession)) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(packet)
                } catch (_: java.net.SocketTimeoutException) {
                    continue
                }
                val data = packet.data.copyOf(packet.length)
                recordPacket(
                    proto = "udp",
                    endpoint = endpoint,
                    src = packet.address?.hostAddress ?: "?",
                    sport = packet.port,
                    dst = "local",
                    dport = port,
                    data = data,
                    stats = current,
                )
            }
        } catch (e: Exception) {
            if (active(mySession)) {
                current.status = "fout: ${e.javaClass.simpleName}: ${e.message}"
                recordEvent("udp_bind_failed", endpoint, mapOf("error" to (e.message ?: "")))
            }
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            sockets.remove(socket)
        }
    }

    private fun recordPacket(
        proto: String,
        endpoint: String,
        src: String,
        sport: Int,
        dst: String,
        dport: Int,
        data: ByteArray,
        stats: MutableStats,
    ) {
        stats.bytes += data.size
        stats.lastLength = data.size
        stats.lastHexPreview = TelemetryJsonl.hexPreview(data)
        stats.lastHints = TelemetryJsonl.frameHints(data)
        stats.packets += 1
        val packet = TelemetryPacket(
            ts = TelemetryJsonl.nowIso(),
            t = elapsed(),
            proto = proto,
            endpoint = endpoint,
            dir = "device->host",
            src = src,
            sport = sport,
            dst = dst,
            dport = dport,
            data = data,
        )
        jsonl += TelemetryJsonl.packetLine(packet)
    }

    private fun recordEvent(event: String, endpoint: String, extra: Map<String, String> = emptyMap()) {
        jsonl += TelemetryJsonl.eventLine(TelemetryJsonl.nowIso(), elapsed(), event, endpoint, extra)
    }

    private fun elapsed(): Double {
        val start = startedAt.get()
        if (start == 0L) return 0.0
        return (nl.xiro.xplorerv.time.Clocks.elapsedRealtime() - start) / 1000.0
    }

    private fun isPeerClose(error: Exception): Boolean {
        val text = (error.message ?: "").lowercase()
        return error is java.net.SocketException ||
            error is java.io.EOFException ||
            text.contains("reset") ||
            text.contains("broken pipe") ||
            text.contains("closed")
    }

    private class MutableStats(
        val endpoint: String,
        val role: String,
        val proto: String,
        @Volatile var status: String,
    ) {
        @Volatile var packets: Int = 0
        @Volatile var bytes: Long = 0
        @Volatile var lastLength: Int? = null
        @Volatile var lastHexPreview: String? = null
        @Volatile var lastHints: List<String> = emptyList()

        fun toPublic() = EndpointStats(
            endpoint, role, proto, status, packets, bytes, lastLength, lastHexPreview, lastHints,
        )
    }
}
