package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.VerifiedXplorerV

object ConfirmedCaptureTargets {
    fun tcp(settings: AppSettings): List<TcpTarget> {
        val host = settings.flightControllerIp
        val targets = mutableListOf(
            TcpTarget(host, 6666, "flightcontroller drone params"),
            TcpTarget(host, 6662, "drone params camera"),
            TcpTarget(host, 6660, "high frequency"),
        )
        if (settings.probeTcp7088) {
            targets += TcpTarget(host, 7088, "TCP_PORT 7088 (opt-in)")
        }
        if (settings.probeFourKRepeater) {
            targets += TcpTarget(settings.repeaterIp, 16662, "range extender (opt-in)")
        }
        return targets
    }

    fun udp(settings: AppSettings): List<Pair<Int, String>> {
        val ports = mutableListOf(
            9000 to "UDP 9000",
        )
        if (settings.probeTcp7088) {
            ports += 7088 to "UDP_PORT / UDP_RCV_PORT (opt-in)"
        }
        if (settings.probeFourKRepeater) {
            ports += 8666 to "range extender UDP (opt-in)"
        }
        return ports
    }

    fun confirmedHostPorts(host: String): List<String> =
        VerifiedXplorerV.CONFIRMED_TCP_PORTS.map { "$host:$it" }
}
