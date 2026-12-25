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
    fun tcp(networkManager: DroneNetworkManager, host: String, port: Int, timeoutMs: Int): PortProbeResult {
        val started = System.nanoTime()
        val socket = Socket()
        return try {
            networkManager.bindSocket(socket)
            val address = networkManager.lookup(host).firstOrNull()
                ?: return PortProbeResult(host, port, "TCP", false, elapsed(started), t("DNS/lookup gaf geen adres.", "DNS/lookup returned no address."))
            socket.connect(InetSocketAddress(address, port), timeoutMs)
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

    private fun elapsed(started: Long): Long = (System.nanoTime() - started) / 1_000_000

    private fun t(dutch: String, english: String): String =
        nl.xiro.xplorerv.data.UiCopy.t(dutch, english)
}
