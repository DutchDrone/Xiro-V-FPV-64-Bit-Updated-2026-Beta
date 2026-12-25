package nl.xiro.xplorerv.diag

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekUrlBuilder

data class HttpProbeTarget(val label: String, val url: String, val maxBodyChars: Int = 8000)

data class TcpProbeTarget(val role: String, val host: String, val port: Int)

data class UdpProbeTarget(val role: String, val host: String, val port: Int)

/**
 * Default diagnostics follow the real Xplorer V: camera 192.168.1.254 and FC 192.168.2.254.
 * 4K repeater 192.168.1.3 and TCP 7088 are opt-in.
 */
object DiagnosticPlan {
    const val INDEX_HTM_MAX_CHARS = 16_384

    fun httpTargets(settings: AppSettings, dutch: Boolean = UiLanguage.dutch): List<HttpProbeTarget> {
        val targets = mutableListOf(
            HttpProbeTarget(UiCopy.t("Camera ondersteunde commando's cmd=3002", "Camera supported commands cmd=3002", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.QUERY_COMMANDS)),
            HttpProbeTarget(UiCopy.t("Camera status cmd=3014", "Camera status cmd=3014", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.CURRENT_STATUS)),
            HttpProbeTarget(UiCopy.t("Camera versie cmd=3012", "Camera version cmd=3012", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.VERSION)),
            HttpProbeTarget(UiCopy.t("Camera bestanden cmd=3015", "Camera files cmd=3015", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.ALL_FILES)),
            HttpProbeTarget(UiCopy.t("Camera vrije SD cmd=3017", "Camera free SD cmd=3017", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.DISK_FREE)),
            HttpProbeTarget(UiCopy.t("Camera resterende foto's cmd=1003", "Camera remaining photos cmd=1003", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.FREE_PIC_NUM)),
            HttpProbeTarget(UiCopy.t("Novatek-accuregister cmd=3019", "Novatek battery register cmd=3019", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.CAMERA_BATTERY)),
            HttpProbeTarget(UiCopy.t("Camera heartbeat cmd=3016", "Camera heartbeat cmd=3016", dutch), NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.HEARTBEAT)),
            HttpProbeTarget(UiCopy.t("Camera root", "Camera root", dutch), NovatekUrlBuilder.rootUrl(settings.cameraIp)),
            HttpProbeTarget(UiCopy.t("Flightcontroller root", "Flight controller root", dutch), NovatekUrlBuilder.rootUrl(settings.flightControllerIp)),
            HttpProbeTarget(
                "Flightcontroller index.htm",
                NovatekUrlBuilder.indexHtmUrl(settings.flightControllerIp),
                INDEX_HTM_MAX_CHARS,
            ),
        )
        if (settings.probeFourKRepeater) {
            targets += HttpProbeTarget("Range Extender root", NovatekUrlBuilder.rootUrl(settings.repeaterIp))
            targets += HttpProbeTarget(UiCopy.t("Range Extender versie-JSON", "Range Extender version JSON", dutch), NovatekUrlBuilder.repeaterVersionUrl(settings.repeaterIp))
        }
        return targets
    }

    fun tcpTargets(settings: AppSettings, dutch: Boolean = UiLanguage.dutch): List<TcpProbeTarget> {
        val camera = UiCopy.t("Camera", "Camera", dutch)
        val fc = UiCopy.t("Flightcontroller", "Flight controller", dutch)
        val targets = mutableListOf<TcpProbeTarget>()
        listOf(80, 554, 7078).forEach { targets += TcpProbeTarget(camera, settings.cameraIp, it) }
        listOf(80, 554, 6666, 6662, 6660).forEach { targets += TcpProbeTarget(fc, settings.flightControllerIp, it) }
        if (settings.probeTcp7088) {
            targets += TcpProbeTarget(fc, settings.flightControllerIp, 7088)
        }
        if (settings.probeFourKRepeater) {
            listOf(80, 8666, 16662).forEach { targets += TcpProbeTarget("Range Extender", settings.repeaterIp, it) }
        }
        return targets
    }

    fun udpTargets(settings: AppSettings, dutch: Boolean = UiLanguage.dutch): List<UdpProbeTarget> {
        val fc = UiCopy.t("Flightcontroller", "Flight controller", dutch)
        val targets = mutableListOf(
            UdpProbeTarget(fc, settings.flightControllerIp, 6800),
            UdpProbeTarget(fc, settings.flightControllerIp, 9000),
            UdpProbeTarget("Camera RTP", settings.cameraIp, 7078),
        )
        if (settings.probeTcp7088) {
            targets += UdpProbeTarget(fc, settings.flightControllerIp, 7088)
        }
        if (settings.probeFourKRepeater) {
            targets += UdpProbeTarget("Range Extender", settings.repeaterIp, 8666)
        }
        return targets
    }
}
