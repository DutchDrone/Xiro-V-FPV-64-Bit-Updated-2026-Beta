package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.time.Clocks
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class Udp6800LiveSnapshot(
    val listening: Boolean = false,
    val paused: Boolean = false,
    val status: String = "niet gestart",
    val packets: Int = 0,
    val validPackets: Int = 0,
    val badChecksum: Int = 0,
    val rejected: Int = 0,
    val hz: Double = 0.0,
    val stale: Boolean = true,
    val ageMs: Long? = null,
    val bytesSent: Int = 0,
    val lastFrame: DecodedFlightState? = null,
    val lastHex: String = "",
    val jsonl: String = "",
    val dropCount: Int = 0,
    val reconnectCount: Int = 0,
)

/**
 * Passieve UDP :6800 listener. Bindt 0.0.0.0:6800, ontvangt alleen, stuurt 0 bytes.
 */
class Udp6800LiveListener(
    private val binder: SocketBinder = SocketBinder.Default,
    private val port: Int = 6800,
) {
    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val packets = AtomicInteger(0)
    private val validPackets = AtomicInteger(0)
    private val badChecksum = AtomicInteger(0)
    private val rejected = AtomicInteger(0)
    private val lastPacketAt = AtomicLong(0)
    private val startedAt = AtomicLong(0)
    val applicationBytesSent = AtomicInteger(0)
    private val jsonl = CopyOnWriteArrayList<String>()
    private val recentValid = CopyOnWriteArrayList<Long>()
    @Volatile private var lastFrame: DecodedFlightState? = null
    @Volatile private var lastHex: String = ""
    @Volatile private var homeLat: Float? = null
    @Volatile private var homeLon: Float? = null
    @Volatile private var status: String = "niet gestart"
    @Volatile private var thread: Thread? = null
    @Volatile private var socket: DatagramSocket? = null
    private val dropCount = AtomicInteger(0)
    private val reconnectCount = AtomicInteger(0)
    @Volatile private var wasStale = false

    companion object {
        private val T_FIELD = Regex("\"t\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
    }

    fun start() {
        paused.set(false)
        if (!running.compareAndSet(false, true)) return
        packets.set(0)
        validPackets.set(0)
        badChecksum.set(0)
        rejected.set(0)
        applicationBytesSent.set(0)
        lastPacketAt.set(0)
        startedAt.set(Clocks.elapsedRealtime())
        jsonl.clear()
        recentValid.clear()
        lastFrame = null
        lastHex = ""
        homeLat = null
        homeLon = null
        dropCount.set(0)
        reconnectCount.set(0)
        wasStale = false
        status = "binden…"
        val worker = Thread({ loop() }, "xiro-udp-6800")
        worker.isDaemon = true
        thread = worker
        worker.start()
    }

    fun pause() {
        paused.set(true)
        stopSocket()
        running.set(false)
        status = "gepauzeerd"
    }

    fun resume() {
        paused.set(false)
        start()
    }

    fun stop() {
        paused.set(false)
        running.set(false)
        stopSocket()
        thread?.interrupt()
        thread = null
        status = "gestopt"
    }

    fun isRunning(): Boolean = running.get()

    fun snapshot(): Udp6800LiveSnapshot {
        val now = Clocks.elapsedRealtime()
        val last = lastPacketAt.get()
        val age = if (last == 0L) null else now - last
        val stale = last == 0L || LinkHealth.udpIsStale(age)
        if (running.get() && last != 0L) {
            if (stale && !wasStale) {
                dropCount.incrementAndGet()
                LinkEventLog.record("udp6800", "drop", "geen frame sinds ${age} ms (drempel ${LinkHealth.UDP_STALE_MS} ms)")
                recordEvent("udp_stale", "0.0.0.0:$port", mapOf("age_ms" to (age?.toString() ?: "")))
            } else if (!stale && wasStale && validPackets.get() > 0) {
                reconnectCount.incrementAndGet()
                LinkEventLog.record("udp6800", "reconnect", "UDP 6800 weer live na stilte")
                recordEvent("udp_recovered", "0.0.0.0:$port")
            }
            wasStale = stale
        }
        prune(now)
        val hz = currentHz(now)
        return Udp6800LiveSnapshot(
            listening = running.get(),
            paused = paused.get(),
            status = when {
                paused.get() -> "gepauzeerd"
                stale && running.get() && last != 0L -> "geen signaal / stale"
                else -> status
            },
            packets = packets.get(),
            validPackets = validPackets.get(),
            badChecksum = badChecksum.get(),
            rejected = rejected.get(),
            hz = hz,
            stale = stale,
            ageMs = age,
            bytesSent = applicationBytesSent.get(),
            lastFrame = lastFrame,
            lastHex = lastHex,
            jsonl = jsonl.joinToString("\n"),
            dropCount = dropCount.get(),
            reconnectCount = reconnectCount.get(),
        )
    }

    private fun loop() {
        val sock = DatagramSocket(null)
        socket = sock
        try {
            sock.reuseAddress = true
            binder.bindUdp(sock)
            sock.bind(InetSocketAddress(port))
            sock.soTimeout = 500
            status = "gebonden, alleen ontvangen"
            recordEvent("udp_bound", "0.0.0.0:$port")
            val buf = ByteArray(2048)
            while (running.get()) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(packet)
                } catch (_: java.net.SocketTimeoutException) {
                    continue
                }
                val data = packet.data.copyOf(packet.length)
                packets.incrementAndGet()
                lastPacketAt.set(Clocks.elapsedRealtime())
                try {
                    lastHex = data.joinToString("") { "%02x".format(it) }
                    recordPacket(packet, data)
                    when (val decoded = XiroTelemetryDecoder.decode(data, homeLat, homeLon)) {
                        is DecodeResult.Ok -> {
                            recentValid += Clocks.elapsedRealtime()
                            validPackets.incrementAndGet()
                            if (decoded.frame.homeUpdated) {
                                homeLat = decoded.frame.homeLatitude
                                homeLon = decoded.frame.homeLongitude
                            }
                            lastFrame = decoded.frame
                            status = "live"
                        }
                        is DecodeResult.Rejected -> {
                            rejected.incrementAndGet()
                            if (decoded.reason.startsWith("checksum")) {
                                badChecksum.incrementAndGet()
                            }
                        }
                    }
                } catch (packetError: Exception) {
                    rejected.incrementAndGet()
                    status = "framefout: ${packetError.javaClass.simpleName}"
                }
            }
        } catch (e: Exception) {
            if (running.get()) {
                status = "fout: ${e.javaClass.simpleName}: ${e.message}"
                recordEvent("udp_bind_failed", "0.0.0.0:$port", mapOf("error" to (e.message ?: "")))
            }
        } finally {
            try {
                sock.close()
            } catch (_: Exception) {
            }
            if (socket === sock) socket = null
        }
    }

    private fun stopSocket() {
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
    }

    private fun prune(now: Long) {
        recentValid.removeAll { now - it > 2_000 }
    }

    private fun currentHz(now: Long): Double {
        val fromJsonl = hzFromJsonl()
        if (fromJsonl > 0.0) return fromJsonl
        if (recentValid.size >= 2) {
            val spanMs = (recentValid.last() - recentValid.first()).coerceAtLeast(1L)
            return ((recentValid.size - 1) * 1000.0) / spanMs.toDouble()
        }
        return 0.0
    }

    private fun hzFromJsonl(): Double {
        val times = jsonl.mapNotNull { line ->
            if (!line.contains("\"hex\"")) return@mapNotNull null
            T_FIELD.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
        }
        if (times.size < 2) return 0.0
        val window = times.takeLast(20)
        if (window.size < 2) return 0.0
        val span = (window.last() - window.first()).coerceAtLeast(0.001)
        return (window.size - 1) / span
    }

    fun isPaused(): Boolean = paused.get()

    private fun recordPacket(packet: DatagramPacket, data: ByteArray) {
        val line = TelemetryJsonl.packetLine(
            TelemetryPacket(
                ts = TelemetryJsonl.nowIso(),
                t = elapsed(),
                proto = "udp",
                endpoint = "udp-bind:$port",
                dir = "device->host",
                src = packet.address?.hostAddress ?: "?",
                sport = packet.port,
                dst = "local",
                dport = port,
                data = data,
            ),
        )
        jsonl += line
        if (jsonl.size > 4000) jsonl.removeAt(0)
    }

    private fun recordEvent(event: String, endpoint: String, extra: Map<String, String> = emptyMap()) {
        jsonl += TelemetryJsonl.eventLine(TelemetryJsonl.nowIso(), elapsed(), event, endpoint, extra)
    }

    private fun elapsed(): Double {
        val start = startedAt.get()
        if (start == 0L) return 0.0
        return (Clocks.elapsedRealtime() - start) / 1000.0
    }
}
