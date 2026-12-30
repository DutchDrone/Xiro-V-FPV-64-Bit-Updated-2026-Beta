package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.data.AppSettings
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
    val receivedPackets: Int = 0,
    val validFrames: Int = 0,
    val invalidFrames: Int = 0,
    val ignoredSenders: Int = 0,
    val lastPacketReceivedAt: Long = 0L,
    val lastValidFrameAt: Long = 0L,
)

object Udp6800SenderPolicy {
    fun isAllowed(
        senderIp: String?,
        cameraIp: String,
        flightControllerIp: String,
        repeaterIp: String,
    ): Boolean {
        val sender = normalize(senderIp) ?: return false
        if (sender == "127.0.0.1" || sender == "::1") return true
        val targets = listOf(cameraIp, flightControllerIp, repeaterIp).mapNotNull { normalize(it) }
        if (sender in targets) return true
        return targets.any { sameSlash24(sender, it) }
    }

    private fun normalize(ip: String?): String? {
        var raw = ip?.trim().orEmpty()
        if (raw.isEmpty()) return null
        raw = raw.substringBefore('%')
        if (raw.startsWith("::ffff:", ignoreCase = true)) {
            raw = raw.substring(7)
        }
        return raw.ifBlank { null }
    }

    private fun sameSlash24(left: String, right: String): Boolean {
        val a = left.split('.')
        val b = right.split('.')
        if (a.size != 4 || b.size != 4) return false
        return a[0] == b[0] && a[1] == b[1] && a[2] == b[2]
    }
}

/**
 * Passieve UDP :6800 listener. Bindt 0.0.0.0:6800, ontvangt alleen, stuurt 0 bytes.
 * Staleness volgt alleen lastValidFrameAt, nooit een corrupt of vreemd datagram.
 */
class Udp6800LiveListener(
    private val binder: SocketBinder = SocketBinder.Default,
    private val port: Int = 6800,
) {
    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val bound = AtomicBoolean(false)
    private val packets = AtomicInteger(0)
    private val validPackets = AtomicInteger(0)
    private val invalidFrames = AtomicInteger(0)
    private val ignoredSenders = AtomicInteger(0)
    private val badChecksum = AtomicInteger(0)
    private val rejected = AtomicInteger(0)
    private val lastPacketReceivedAt = AtomicLong(0)
    private val lastValidFrameAt = AtomicLong(0)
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
    @Volatile private var cameraIp: String = AppSettings.Defaults.CAMERA_IP
    @Volatile private var flightControllerIp: String = AppSettings.Defaults.FLIGHT_CONTROLLER_IP
    @Volatile private var repeaterIp: String = AppSettings.Defaults.REPEATER_IP
    private val dropCount = AtomicInteger(0)
    private val reconnectCount = AtomicInteger(0)
    @Volatile private var wasStale = false
    private val lifecycleLock = Any()
    private val staleLock = Any()

    companion object {
        private val T_FIELD = Regex("\"t\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
        const val BACKOFF_START_MS = 200L
        const val BACKOFF_MAX_MS = 5_000L
        const val JOIN_TIMEOUT_MS = 1_500L
        const val WORKER_NAME = "xiro-udp-6800"
    }

    fun updateAllowedSenders(cameraIp: String, flightControllerIp: String, repeaterIp: String) {
        this.cameraIp = cameraIp
        this.flightControllerIp = flightControllerIp
        this.repeaterIp = repeaterIp
    }

    fun start() {
        synchronized(lifecycleLock) {
            startLocked()
        }
    }

    fun pause() {
        synchronized(lifecycleLock) {
            paused.set(true)
            haltWorkerLocked()
            status = "gepauzeerd"
        }
    }

    fun resume() {
        synchronized(lifecycleLock) {
            paused.set(false)
            startLocked()
        }
    }

    fun stop() {
        synchronized(lifecycleLock) {
            paused.set(false)
            haltWorkerLocked()
            thread = null
            status = "gestopt"
        }
    }

    private fun startLocked() {
        val existing = thread
        if (existing != null && existing.isAlive) {
            if (running.get()) return
            existing.interrupt()
            joinWorker(existing)
            if (existing.isAlive) {
                status = "fout: vorige worker nog actief"
                return
            }
        }
        if (!running.compareAndSet(false, true)) return
        packets.set(0)
        validPackets.set(0)
        invalidFrames.set(0)
        ignoredSenders.set(0)
        badChecksum.set(0)
        rejected.set(0)
        applicationBytesSent.set(0)
        lastPacketReceivedAt.set(0)
        lastValidFrameAt.set(0)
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
        bound.set(false)
        status = "binden…"
        val worker = Thread({ recoverLoop() }, WORKER_NAME)
        worker.isDaemon = true
        thread = worker
        worker.start()
    }

    private fun haltWorkerLocked() {
        running.set(false)
        bound.set(false)
        stopSocket()
        val worker = thread
        worker?.interrupt()
        if (worker != null) joinWorker(worker)
        if (worker?.isAlive != true) thread = null
    }

    private fun joinWorker(worker: Thread) {
        try {
            worker.join(JOIN_TIMEOUT_MS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    fun isRunning(): Boolean = running.get()

    fun snapshot(): Udp6800LiveSnapshot {
        val now = Clocks.elapsedRealtime()
        val lastValid = lastValidFrameAt.get()
        val age = if (lastValid == 0L) null else now - lastValid
        val stale = lastValid == 0L || LinkHealth.udpIsStale(age)
        val hz = currentHz(now)
        val received = packets.get()
        val valid = validPackets.get()
        return Udp6800LiveSnapshot(
            listening = running.get() && bound.get() && !paused.get(),
            paused = paused.get(),
            status = when {
                paused.get() -> "gepauzeerd"
                stale && running.get() && lastValid != 0L -> "geen signaal / stale"
                else -> status
            },
            packets = received,
            validPackets = valid,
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
            receivedPackets = received,
            validFrames = valid,
            invalidFrames = invalidFrames.get(),
            ignoredSenders = ignoredSenders.get(),
            lastPacketReceivedAt = lastPacketReceivedAt.get(),
            lastValidFrameAt = lastValid,
        )
    }

    private fun recoverLoop() {
        var backoff = BACKOFF_START_MS
        while (running.get()) {
            val ok = bindAndReceive()
            bound.set(false)
            if (!running.get()) break
            if (ok) {
                backoff = BACKOFF_START_MS
            }
            status = if (status.startsWith("fout:")) status else "fout: listener herstart"
            try {
                Thread.sleep(backoff)
            } catch (_: InterruptedException) {
                break
            }
            backoff = (backoff * 2).coerceAtMost(BACKOFF_MAX_MS)
        }
        bound.set(false)
    }

    private fun bindAndReceive(): Boolean {
        val sock = DatagramSocket(null)
        socket = sock
        return try {
            sock.reuseAddress = true
            binder.bindUdp(sock)
            sock.bind(InetSocketAddress(port))
            sock.soTimeout = 500
            bound.set(true)
            status = "gebonden, alleen ontvangen"
            recordEvent("udp_bound", "0.0.0.0:$port")
            val buf = ByteArray(2048)
            while (running.get()) {
                noteFreshness()
                val packet = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(packet)
                } catch (_: java.net.SocketTimeoutException) {
                    continue
                } catch (receiveError: Exception) {
                    if (!running.get()) return true
                    bound.set(false)
                    status = "fout: ${receiveError.javaClass.simpleName}: ${receiveError.message}"
                    recordEvent("udp_receive_failed", "0.0.0.0:$port", mapOf("error" to (receiveError.message ?: "")))
                    return false
                }
                handleDatagram(packet)
            }
            true
        } catch (e: Exception) {
            bound.set(false)
            if (running.get()) {
                status = "fout: ${e.javaClass.simpleName}: ${e.message}"
                recordEvent("udp_bind_failed", "0.0.0.0:$port", mapOf("error" to (e.message ?: "")))
            }
            false
        } finally {
            bound.set(false)
            try {
                sock.close()
            } catch (_: Exception) {
            }
            if (socket === sock) socket = null
        }
    }

    private fun handleDatagram(packet: DatagramPacket) {
        val now = Clocks.elapsedRealtime()
        packets.incrementAndGet()
        lastPacketReceivedAt.set(now)
        val sender = packet.address?.hostAddress
        if (!Udp6800SenderPolicy.isAllowed(sender, cameraIp, flightControllerIp, repeaterIp)) {
            ignoredSenders.incrementAndGet()
            rejected.incrementAndGet()
            return
        }
        val data = packet.data.copyOf(packet.length)
        try {
            lastHex = data.joinToString("") { "%02x".format(it) }
            recordPacket(packet, data)
            when (val decoded = XiroTelemetryDecoder.decode(data, homeLat, homeLon)) {
                is DecodeResult.Ok -> {
                    val validAt = Clocks.elapsedRealtime()
                    lastValidFrameAt.set(validAt)
                    recentValid += validAt
                    validPackets.incrementAndGet()
                    if (decoded.frame.homeUpdated) {
                        homeLat = decoded.frame.homeLatitude
                        homeLon = decoded.frame.homeLongitude
                    }
                    lastFrame = decoded.frame
                    status = "live"
                    noteFreshness()
                }
                is DecodeResult.Rejected -> {
                    invalidFrames.incrementAndGet()
                    rejected.incrementAndGet()
                    if (decoded.reason.startsWith("checksum")) {
                        badChecksum.incrementAndGet()
                    }
                }
            }
        } catch (packetError: Exception) {
            invalidFrames.incrementAndGet()
            rejected.incrementAndGet()
            status = "framefout: ${packetError.javaClass.simpleName}"
        }
    }

    private fun stopSocket() {
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
    }

    private fun noteFreshness() {
        synchronized(staleLock) {
            val now = Clocks.elapsedRealtime()
            val lastValid = lastValidFrameAt.get()
            val age = if (lastValid == 0L) null else now - lastValid
            val stale = lastValid == 0L || LinkHealth.udpIsStale(age)
            prune(now)
            if (running.get() && lastValid != 0L) {
                if (stale && !wasStale) {
                    dropCount.incrementAndGet()
                    LinkEventLog.record("udp6800", "drop", "geen geldig frame sinds ${age} ms (drempel ${LinkHealth.UDP_STALE_MS} ms)")
                    recordEvent("udp_stale", "0.0.0.0:$port", mapOf("age_ms" to (age?.toString() ?: "")))
                } else if (!stale && wasStale && validPackets.get() > 0) {
                    reconnectCount.incrementAndGet()
                    LinkEventLog.record("udp6800", "reconnect", "UDP 6800 weer live na stilte")
                    recordEvent("udp_recovered", "0.0.0.0:$port")
                }
                wasStale = stale
            }
        }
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
