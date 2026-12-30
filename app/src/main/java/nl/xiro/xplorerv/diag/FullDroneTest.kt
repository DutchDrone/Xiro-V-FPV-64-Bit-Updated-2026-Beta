package nl.xiro.xplorerv.diag

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.net.DroneHttpClient
import nl.xiro.xplorerv.net.DroneNetworkManager
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekInterpreter
import nl.xiro.xplorerv.net.NovatekXmlParser
import nl.xiro.xplorerv.net.PortProbes
import nl.xiro.xplorerv.net.RtspHandshake
import nl.xiro.xplorerv.net.WifiSnapshot

class FullDroneTest(
    private val http: DroneHttpClient,
    private val network: DroneNetworkManager,
    private val udp6800Listener: nl.xiro.xplorerv.telemetry.Udp6800LiveListener? = null,
) {
    suspend fun run(
        settings: AppSettings,
        wifi: WifiSnapshot,
        fpvActive: Boolean = false,
        recording: Boolean = false,
        recordTransitioning: Boolean = false,
        firstFrameRendered: Boolean = false,
        emit: suspend (DiagnosticEntry) -> Unit,
    ): Boolean {
        val timeout = settings.requestTimeoutMs
        emit(
            DiagnosticEntry(
                System.currentTimeMillis(),
                "INFO",
                UiCopy.t("Start volledige drone-test", "Start full drone test"),
                buildString {
                    appendLine(UiCopy.t("Camera-IP: ${settings.cameraIp}", "Camera IP: ${settings.cameraIp}"))
                    appendLine(UiCopy.t("Flightcontroller-IP: ${settings.flightControllerIp}", "Flight controller IP: ${settings.flightControllerIp}"))
                    appendLine(UiCopy.t("Repeater-IP: ${settings.repeaterIp}", "Repeater IP: ${settings.repeaterIp}"))
                    appendLine("RTSP: ${settings.rtspUrl}")
                    appendLine(UiCopy.t("Time-out: ${timeout} ms", "Timeout: ${timeout} ms"))
                    appendLine(
                        UiCopy.t(
                            "Wi-Fi verbonden: ${if (wifi.wifiConnected) "ja" else "nee"}",
                            "Wi-Fi connected: ${if (wifi.wifiConnected) "yes" else "no"}",
                        ),
                    )
                    appendLine(
                        "SSID: ${wifi.ssid ?: if (wifi.ssidPermissionGranted) UiCopy.t("(onbekend)", "(unknown)") else UiCopy.t("(toestemming ontbreekt)", "(permission missing)")}",
                    )
                    appendLine(UiCopy.t("Toestel-IP: ${wifi.deviceIp ?: "(onbekend)"}", "Device IP: ${wifi.deviceIp ?: "(unknown)"}"))
                    appendLine("Gateway: ${wifi.gateway ?: UiCopy.t("(onbekend)", "(unknown)")}")
                    appendLine("Subnet: ${wifi.subnet ?: UiCopy.t("(onbekend)", "(unknown)")}")
                    appendLine(
                        UiCopy.t(
                            "Wi-Fi gebonden: ${if (wifi.wifiBound) "ja" else "nee"}",
                            "Wi-Fi bound: ${if (wifi.wifiBound) "yes" else "no"}",
                        ),
                    )
                    appendLine("RSSI: ${wifi.rssiDbm?.let { "$it dBm" } ?: "—"}")
                    if (wifi.note != null) appendLine(wifi.note)
                    appendLine(
                        UiCopy.t(
                            "Standaarddoelen: camera ${settings.cameraIp} en flightcontroller ${settings.flightControllerIp}.",
                            "Default targets: camera ${settings.cameraIp} and flight controller ${settings.flightControllerIp}.",
                        ),
                    )
                    appendLine(
                        UiCopy.t(
                            "4K-repeater ${settings.repeaterIp}: " +
                                if (settings.probeFourKRepeater) "opt-in aan" else "standaard uit",
                            "4K repeater ${settings.repeaterIp}: " +
                                if (settings.probeFourKRepeater) "opt-in on" else "off by default",
                        ),
                    )
                    appendLine(
                        UiCopy.t(
                            "TCP 7088: " + if (settings.probeTcp7088) "opt-in aan" else "standaard uit (echte Xplorer V weigert deze poort)",
                            "TCP 7088: " + if (settings.probeTcp7088) "opt-in on" else "off by default (real Xplorer V refuses this port)",
                        ),
                    )
                    append(
                        UiCopy.t(
                            "Er worden geen succeswaarden verzonnen; time-outs blijven zichtbaar.",
                            "No success values are invented; timeouts stay visible.",
                        ),
                    )
                },
            ),
        )

        for (target in DiagnosticPlan.httpTargets(settings)) {
            val result = http.get(target.url, timeout, maxBodyChars = target.maxBodyChars)
            val parsed = result.body?.let { NovatekXmlParser.parse(it) }
            emit(
                DiagnosticEntry(
                    System.currentTimeMillis(),
                    if (result.code != null) "HTTP" else "FOUT",
                    target.label,
                    buildString {
                        appendLine("URL: ${target.url}")
                        appendLine("Latency: ${result.latencyMs} ms")
                        if (result.code != null) appendLine(UiCopy.t("HTTP-code: ${result.code}", "HTTP code: ${result.code}"))
                        if (result.contentType != null) appendLine("Content-Type: ${result.contentType}")
                        if (result.error != null) appendLine(UiCopy.t("Fout: ${result.error}", "Error: ${result.error}"))
                        if (parsed != null) {
                            if (parsed.parseNote != null) appendLine("XML: ${parsed.parseNote}")
                            parsed.commands.forEach { cmd ->
                                appendLine(
                                    "Cmd=${cmd.cmd ?: "?"} Status=${cmd.status ?: "?"} " +
                                        "Value=${cmd.value ?: "-"} String=${cmd.stringValue ?: "-"}",
                                )
                            }
                            if (parsed.files.isNotEmpty()) {
                                appendLine(UiCopy.t("Bestanden in XML: ${parsed.files.size}", "Files in XML: ${parsed.files.size}"))
                            }
                            if (target.url.contains("cmd=${NovatekCommands.QUERY_COMMANDS}")) {
                                val ids = NovatekInterpreter.supportedCommandIds(parsed)
                                appendLine(NovatekInterpreter.capabilitySummary(ids))
                            }
                            val numericCmd = listOf(
                                NovatekCommands.DISK_FREE,
                                NovatekCommands.FREE_PIC_NUM,
                                NovatekCommands.CAMERA_BATTERY,
                            ).firstOrNull { target.url.contains("cmd=$it") }
                            if (numericCmd != null) {
                                appendLine(NovatekInterpreter.interpretNumeric(numericCmd, parsed, result.error).dutchSummary)
                            }
                        }
                        if (!result.body.isNullOrBlank()) {
                            appendLine("Body:")
                            append(result.body)
                        } else if (result.error == null) {
                            append(UiCopy.t("Lege body.", "Empty body."))
                        }
                    }.trimEnd(),
                ),
            )
        }

        for (target in DiagnosticPlan.tcpTargets(settings)) {
            val result = PortProbes.tcp(network, target.host, target.port, timeout)
            emit(
                DiagnosticEntry(
                    System.currentTimeMillis(),
                    if (result.reachable) "TCP" else "FOUT",
                    "${target.role} TCP ${target.host}:${target.port}",
                    UiCopy.t(
                        "Bereikbaar: ${if (result.reachable) "ja" else "nee"}\nLatency: ${result.latencyMs} ms\n${result.detail}",
                        "Reachable: ${if (result.reachable) "yes" else "no"}\nLatency: ${result.latencyMs} ms\n${result.detail}",
                    ),
                ),
            )
        }

        for (target in DiagnosticPlan.udpTargets(settings)) {
            val result = PortProbes.udp(network, target.host, target.port, timeout)
            emit(
                DiagnosticEntry(
                    System.currentTimeMillis(),
                    "UDP",
                    "${target.role} UDP ${target.host}:${target.port}",
                    "Latency: ${result.latencyMs} ms\n${result.detail}\n" +
                        UiCopy.t(
                            "Toelichting: dit is een lege datagram-probe, geen ZeroTech-vluchtframe.",
                            "Note: this is an empty datagram probe, not a ZeroTech flight frame.",
                        ),
                ),
            )
        }

        val passive6800 = PortProbes.passiveUdpListen(timeout, udp6800Listener)
        emit(
            DiagnosticEntry(
                System.currentTimeMillis(),
                "UDP",
                "Flightcontroller UDP ${settings.flightControllerIp}:6800",
                "Latency: ${passive6800.latencyMs} ms\n${passive6800.detail}\n" +
                    UiCopy.t(
                        "Toelichting: UDP 6800 wordt alleen passief beluisterd. 0 applicatiebytes naar de flightcontroller.",
                        "Note: UDP 6800 is listen-only. 0 application bytes to the flight controller.",
                    ),
            ),
        )

        val skipRtsp = nl.xiro.xplorerv.net.DiagnosticRtspPolicy.shouldSkipProbe(fpvActive, recording, recordTransitioning)
        val rtsp = if (skipRtsp) {
            null
        } else {
            RtspHandshake.probe(network, settings.rtspUrl, nl.xiro.xplorerv.net.DiagnosticRtspPolicy.DIAGNOSTIC_TIMEOUT_MS)
        }
        emit(
            DiagnosticEntry(
                System.currentTimeMillis(),
                if (skipRtsp) "INFO" else if (rtsp?.responded == true) "RTSP" else "FOUT",
                "RTSP OPTIONS/DESCRIBE",
                if (skipRtsp) {
                    nl.xiro.xplorerv.net.DiagnosticRtspPolicy.skipMessage(nl.xiro.xplorerv.data.UiLanguage.dutch)
                } else {
                    (rtsp?.log ?: "—") + "\n" + nl.xiro.xplorerv.net.DiagnosticRtspPolicy.describeLayers(
                        tcpReachable = rtsp?.responded == true,
                        statusLine = rtsp?.options?.statusLine,
                        sdpUsable = !rtsp?.describe?.body.isNullOrBlank(),
                        firstFrame = firstFrameRendered,
                        dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
                    )
                },
            ),
        )

        emit(
            DiagnosticEntry(
                System.currentTimeMillis(),
                "INFO",
                UiCopy.t("Test afgerond", "Test finished"),
                if (skipRtsp) {
                    UiCopy.t(
                        "RTSP OPTIONS/DESCRIBE overgeslagen omdat live FPV of opname actief is. Een statusregel alleen is geen videobeeld.",
                        "RTSP OPTIONS/DESCRIBE skipped because live FPV or recording is active. A status line alone is not video.",
                    )
                } else if (rtsp?.responded == true) {
                    UiCopy.t(
                        "RTSP gaf een statusregel terug. Live FPV kan worden geopend. Telemetrie blijft — tot protocol-offsets bevestigd zijn.",
                        "RTSP returned a status line. Live FPV can be opened. Telemetry stays — until protocol offsets are confirmed.",
                    )
                } else {
                    UiCopy.t(
                        "RTSP reageerde niet of gaf geen geldige statusregel. Open FPV alleen om de echte fout te zien.",
                        "RTSP did not respond or returned no valid status line. Open FPV only to see the real error.",
                    )
                },
            ),
        )
        return rtsp?.responded == true
    }
}
