package nl.xiro.xplorerv.net

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket

data class PortProbeResult(
    val host: String,
    val port: Int,
    val protocol: String,
    val reachable: Boolean,
    val latencyMs: Long,
    val detail: String,
)

object PortProbes {
    val FC_NO_WRITE_PORTS = setOf(6660, 6662, 6666, 6800, 7088)

    fun forbidsApplicationWrite(port: Int): Boolean = port in FC_NO_WRITE_PORTS

    fun tcp(networkManager: DroneNetworkManager, host: String, port: Int, timeoutMs: Int): PortProbeResult {
        val started = System.nanoTime()
        val socket = Socket()
        return try {
            networkManager.bindSocket(socket)
            val address = networkManager.lookup(host).firstOrNull()
                ?: return PortProbeResult(host, port, "TCP", false, elapsed(started), t("DNS/lookup gaf geen adres.", "DNS/lookup returned no address."))
            socket.connect(InetSocketAddress(address, port), timeoutMs)
            // Handshake only: never write application bytes to FC/extender ports.
            PortProbeResult(host, port, "TCP", true, elapsed(started), t("TCP-verbinding gelukt.", "TCP connection succeeded."))
        } catch (e: Exception) {
            PortProbeResult(
                host,
                port,
                "TCP",
                false,
                elapsed(started),
                e.javaClass.simpleName + ": " + (e.message ?: t("TCP mislukt", "TCP failed")),
            )
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Lichte UDP-probe zonder protocolframes: stuurt een lege datagram en wacht kort op enig antwoord.
     * Geen antwoord betekent niet automatisch dat de poort dicht is; dat wordt eerlijk gemeld.
     */
    fun udp(networkManager: DroneNetworkManager, host: String, port: Int, timeoutMs: Int): PortProbeResult {
        val started = System.nanoTime()
        if (forbidsApplicationWrite(port)) {
            return PortProbeResult(
                host,
                port,
                "UDP",
                false,
                elapsed(started),
                t(
                    "Geen UDP-probe: poort $port krijgt 0 applicatiebytes. Alleen passief luisteren.",
                    "No UDP probe: port $port receives 0 application bytes. Listen only.",
                ),
            )
        }
        var socket: DatagramSocket? = null
        return try {
            val address = networkManager.lookup(host).firstOrNull()
                ?: return PortProbeResult(host, port, "UDP", false, elapsed(started), t("DNS/lookup gaf geen adres.", "DNS/lookup returned no address."))
            socket = DatagramSocket()
            networkManager.bindSocket(socket)
            socket.soTimeout = timeoutMs
            val payload = ByteArray(1)
            socket.send(DatagramPacket(payload, payload.size, address, port))
            val buf = ByteArray(512)
            val packet = DatagramPacket(buf, buf.size)
            return try {
                socket.receive(packet)
                PortProbeResult(
                    host,
                    port,
                    "UDP",
                    true,
                    elapsed(started),
                    t(
                        "UDP-antwoord ontvangen (${packet.length} bytes) van ${packet.address?.hostAddress}:${packet.port}.",
                        "UDP reply received (${packet.length} bytes) from ${packet.address?.hostAddress}:${packet.port}.",
                    ),
                )
            } catch (e: Exception) {
                PortProbeResult(
                    host,
                    port,
                    "UDP",
                    false,
                    elapsed(started),
                    t(
                        "Datagram verzonden, geen antwoord binnen ${timeoutMs} ms (${e.javaClass.simpleName}: ${e.message}). UDP kan stil zijn zonder dat de poort dicht is.",
                        "Datagram sent, no reply within ${timeoutMs} ms (${e.javaClass.simpleName}: ${e.message}). UDP can stay silent without the port being closed.",
                    ),
                )
            }
        } catch (e: Exception) {
            PortProbeResult(
                host,
                port,
                "UDP",
                false,
                elapsed(started),
                e.javaClass.simpleName + ": " + (e.message ?: t("UDP mislukt", "UDP failed")),
            )
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    fun passiveUdpListen(
        timeoutMs: Int,
        liveListener: nl.xiro.xplorerv.telemetry.Udp6800LiveListener? = null,
    ): PortProbeResult {
        val started = System.nanoTime()
        if (liveListener != null && (liveListener.isRunning() || liveListener.isPaused())) {
            val snap = liveListener.snapshot()
            val heard = snap.validFrames > 0 || snap.receivedPackets > 0 || snap.listening
            return PortProbeResult(
                "0.0.0.0",
                6800,
                "UDP",
                heard,
                elapsed(started),
                t(
                    "Live listener actief; snapshot hergebruikt. packets=${snap.receivedPackets} valid=${snap.validFrames} listening=${snap.listening}. 0 bytes verzonden.",
                    "Live listener active; reused snapshot. packets=${snap.receivedPackets} valid=${snap.validFrames} listening=${snap.listening}. 0 bytes sent.",
                ),
            )
        }
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket(null)
            socket.reuseAddress = true
            socket.soTimeout = timeoutMs.coerceAtLeast(200)
            socket.bind(InetSocketAddress(6800))
            val buf = ByteArray(2048)
            val packet = DatagramPacket(buf, buf.size)
            return try {
                socket.receive(packet)
                PortProbeResult(
                    "0.0.0.0",
                    6800,
                    "UDP",
                    true,
                    elapsed(started),
                    t(
                        "Passief ${packet.length} bytes ontvangen. 0 bytes verzonden.",
                        "Passively received ${packet.length} bytes. 0 bytes sent.",
                    ),
                )
            } catch (e: Exception) {
                PortProbeResult(
                    "0.0.0.0",
                    6800,
                    "UDP",
                    false,
                    elapsed(started),
                    t(
                        "Passief geluisterd, geen frame binnen ${timeoutMs} ms (${e.javaClass.simpleName}). 0 bytes verzonden.",
                        "Listened passively, no frame within ${timeoutMs} ms (${e.javaClass.simpleName}). 0 bytes sent.",
                    ),
                )
            }
        } catch (e: Exception) {
            PortProbeResult(
                "0.0.0.0",
                6800,
                "UDP",
                false,
                elapsed(started),
                t(
                    "Passief luisteren op UDP 6800 niet mogelijk (${e.javaClass.simpleName}: ${e.message}). 0 bytes verzonden.",
                    "Passive UDP 6800 listen unavailable (${e.javaClass.simpleName}: ${e.message}). 0 bytes sent.",
                ),
            )
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun elapsed(started: Long): Long = (System.nanoTime() - started) / 1_000_000

    private fun t(dutch: String, english: String): String =
        nl.xiro.xplorerv.data.UiCopy.t(dutch, english)
}
