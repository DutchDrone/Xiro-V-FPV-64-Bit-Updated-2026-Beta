package nl.xiro.xplorerv.data

enum class AppMode(val storageValue: String) {
    SIMPLE("simple"),
    ADVANCED("advanced");

    val simple: Boolean get() = this == SIMPLE

    companion object {
        fun fromStorage(value: String?): AppMode =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: SIMPLE
    }
}

enum class RtspTransport(val storageValue: String, val dutchLabel: String, val englishLabel: String) {
    AUTO("auto", "Auto (UDP→TCP)", "Auto (UDP→TCP)"),
    TCP("tcp", "TCP", "TCP"),
    UDP("udp", "UDP", "UDP");

    fun label(dutch: Boolean): String = if (dutch) dutchLabel else englishLabel

    companion object {
        fun fromStorage(value: String?): RtspTransport =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: AUTO
    }
}

data class AppSettings(
    val cameraIp: String = Defaults.CAMERA_IP,
    val flightControllerIp: String = Defaults.FLIGHT_CONTROLLER_IP,
    val repeaterIp: String = Defaults.REPEATER_IP,
    val rtspUrl: String = Defaults.RTSP_URL,
    val rtspTransport: RtspTransport = RtspTransport.AUTO,
    val requestTimeoutMs: Int = Defaults.REQUEST_TIMEOUT_MS,
    val autoBindDroneWifi: Boolean = true,
    val autoSyncDateTime: Boolean = true,
    val heartbeatEnabled: Boolean = false,
    val batteryVibrateEnabled: Boolean = true,
    val batterySoundEnabled: Boolean = true,
    val heartbeatIntervalMs: Int = Defaults.HEARTBEAT_INTERVAL_MS,
    val probeFourKRepeater: Boolean = false,
    val probeTcp7088: Boolean = false,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val lastSeenCameraFirmware: String = "",
    val manualFcFirmware: String = "",
    val manualGimbalFirmware: String = "",
    val manualExtenderFirmware: String = "",
    val sharpening: String = "off",
    val streamStatsVisible: Boolean = true,
    val crosshairEnabled: Boolean = false,
    val detectionEnabled: Boolean = false,
    val gpsMasked: Boolean = true,
    val gpsRedacted: Boolean = true,
    val liveRefreshEnabled: Boolean = true,
    val bufferPreset: String = "balanced",
    val streamPreset: String = "sharp",
    val voiceAlertsEnabled: Boolean = true,
    val voiceName: String = "",
    val voiceVolumePct: Int = 80,
    val voiceSpeechRate: Float = 0.90f,
    val hitBoxColor: String = "green",
    val hitBoxBoxStyle: String = "full",
    val hitBoxStroke: String = "normal",
    val hitBoxLabelMode: String = "name_pct",
    val hitBoxCenterDot: Boolean = false,
    val hitBoxConfidencePct: Int = 50,
    val hitBoxCategory: String = "all",
    val hitBoxMaxBoxes: Int = 5,
    val hitBoxFps: String = "normal",
    val hitBoxPersonAlert: Boolean = false,
    val hitBoxTapHighlight: Boolean = true,
    val hitBoxSteerArrow: Boolean = true,
    val hitBoxModel: String = "lite0",
    val streamAlertBeepEnabled: Boolean = true,
    val streamAlertVibrateEnabled: Boolean = true,
    val appMode: AppMode = AppMode.SIMPLE,
    val hasChosenAppMode: Boolean = false,
    val photoAutoModeSwitch: Boolean = false,
    val photoModePar: String = "0",
    val decoderLowLatency: Boolean = false,
    val wifiLowLatencyLock: Boolean = true,
    val showWifiHudBadge: Boolean = true,
    val customLiveBitrateMbps: Double = nl.xiro.xplorerv.net.LiveStreamBitrate.DEFAULT_MBPS,
    val liveEdgeCatchUpMs: Int = nl.xiro.xplorerv.net.LiveEdgeThreshold.DEFAULT_MS,
) {
    val rtspTransportMode: RtspTransport get() = rtspTransport

    object Defaults {
        const val CAMERA_IP = "192.168.1.254"
        const val FLIGHT_CONTROLLER_IP = "192.168.2.254"
        const val REPEATER_IP = "192.168.1.3"
        const val RTSP_URL = "rtsp://192.168.1.254:554/xxx.mov"
        const val REQUEST_TIMEOUT_MS = 2000
        const val MIN_TIMEOUT_MS = 500
        const val MAX_TIMEOUT_MS = 15000
        const val HEARTBEAT_INTERVAL_MS = 5000
        const val MIN_HEARTBEAT_MS = 2000
        const val MAX_HEARTBEAT_MS = 30000
    }

    companion object {
        fun defaults(): AppSettings = AppSettings()
    }
}

data class SettingsValidation(
    val cameraIpError: String? = null,
    val flightControllerIpError: String? = null,
    val repeaterIpError: String? = null,
    val rtspUrlError: String? = null,
    val timeoutError: String? = null,
) {
    val isValid: Boolean
        get() = cameraIpError == null &&
            flightControllerIpError == null &&
            repeaterIpError == null &&
            rtspUrlError == null &&
            timeoutError == null
}

object SettingsValidator {
    private val ipv4 = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$",
    )

    fun isValidIpv4(value: String): Boolean = ipv4.matches(value.trim())

    fun isValidRtspUrl(value: String): Boolean {
        val trimmed = value.trim()
        if (!trimmed.startsWith("rtsp://", ignoreCase = true) &&
            !trimmed.startsWith("rtspt://", ignoreCase = true)
        ) {
            return false
        }
        val withoutScheme = trimmed.substringAfter("://")
        if (withoutScheme.isBlank()) return false
        val hostPort = withoutScheme.substringBefore("/")
        if (hostPort.isBlank()) return false
        val host = hostPort.substringBefore(":")
        return host.isNotBlank()
    }

    fun parseTimeoutMs(raw: String): Int? {
        val value = raw.trim().toIntOrNull() ?: return null
        if (value < AppSettings.Defaults.MIN_TIMEOUT_MS || value > AppSettings.Defaults.MAX_TIMEOUT_MS) {
            return null
        }
        return value
    }

    fun validate(
        cameraIp: String,
        flightControllerIp: String,
        repeaterIp: String,
        rtspUrl: String,
        timeoutRaw: String,
        dutch: Boolean = UiLanguage.dutch,
    ): SettingsValidation {
        return SettingsValidation(
            cameraIpError = ipAllowlistError(cameraIp, dutch, "camera", "camera"),
            flightControllerIpError = ipAllowlistError(flightControllerIp, dutch, "flightcontroller", "flight controller"),
            repeaterIpError = ipAllowlistError(repeaterIp, dutch, "repeater", "repeater"),
            rtspUrlError = rtspAllowlistError(rtspUrl, dutch),
            timeoutError = if (parseTimeoutMs(timeoutRaw) != null) {
                null
            } else if (dutch) {
                "Time-out moet een geheel getal zijn tussen ${AppSettings.Defaults.MIN_TIMEOUT_MS} en ${AppSettings.Defaults.MAX_TIMEOUT_MS} ms."
            } else {
                "Timeout must be a whole number between ${AppSettings.Defaults.MIN_TIMEOUT_MS} and ${AppSettings.Defaults.MAX_TIMEOUT_MS} ms."
            },
        )
    }

    fun sanitize(settings: AppSettings): AppSettings {
        val cameraIp = settings.cameraIp.trim()
        val flightControllerIp = settings.flightControllerIp.trim()
        val repeaterIp = settings.repeaterIp.trim()
        return settings.copy(
            cameraIp = if (nl.xiro.xplorerv.net.CleartextHosts.isAllowed(cameraIp)) {
                cameraIp
            } else {
                AppSettings.Defaults.CAMERA_IP
            },
            flightControllerIp = if (nl.xiro.xplorerv.net.CleartextHosts.isAllowed(flightControllerIp)) {
                flightControllerIp
            } else {
                AppSettings.Defaults.FLIGHT_CONTROLLER_IP
            },
            repeaterIp = if (nl.xiro.xplorerv.net.CleartextHosts.isAllowed(repeaterIp)) {
                repeaterIp
            } else {
                AppSettings.Defaults.REPEATER_IP
            },
            rtspUrl = settings.rtspUrl.trim().ifBlank { AppSettings.Defaults.RTSP_URL }.let { url ->
                val host = nl.xiro.xplorerv.net.CleartextHosts.rtspHost(url)
                if (nl.xiro.xplorerv.net.CleartextHosts.isAllowed(host)) url else AppSettings.Defaults.RTSP_URL
            },
            requestTimeoutMs = settings.requestTimeoutMs.coerceIn(
                AppSettings.Defaults.MIN_TIMEOUT_MS,
                AppSettings.Defaults.MAX_TIMEOUT_MS,
            ),
            heartbeatIntervalMs = settings.heartbeatIntervalMs.coerceIn(
                AppSettings.Defaults.MIN_HEARTBEAT_MS,
                AppSettings.Defaults.MAX_HEARTBEAT_MS,
            ),
            voiceName = settings.voiceName.trim(),
            voiceVolumePct = settings.voiceVolumePct.coerceIn(0, 100),
            voiceSpeechRate = settings.voiceSpeechRate.coerceIn(0.60f, 1.30f),
            photoModePar = if (settings.photoModePar == "1") "1" else "0",
            customLiveBitrateMbps = nl.xiro.xplorerv.net.LiveStreamBitrate.sanitizeMbps(settings.customLiveBitrateMbps),
            liveEdgeCatchUpMs = nl.xiro.xplorerv.net.LiveEdgeThreshold.sanitize(settings.liveEdgeCatchUpMs),
        ).let { nl.xiro.xplorerv.vision.HitBoxSettings.sanitize(it) }
    }

    private fun ipAllowlistError(value: String, dutch: Boolean, roleNl: String, roleEn: String): String? {
        if (!isValidIpv4(value)) {
            return if (dutch) "Ongeldig IPv4-adres voor de $roleNl." else "Invalid IPv4 address for the $roleEn."
        }
        if (!nl.xiro.xplorerv.net.CleartextHosts.isAllowed(value)) {
            return if (dutch) {
                "Alleen 192.168.1.x, 192.168.2.x of 127.0.0.1 zijn toegestaan (cleartext-allowlist)."
            } else {
                "Only 192.168.1.x, 192.168.2.x, or 127.0.0.1 are allowed (cleartext allowlist)."
            }
        }
        return null
    }

    private fun rtspAllowlistError(rtspUrl: String, dutch: Boolean): String? {
        if (!isValidRtspUrl(rtspUrl)) {
            return if (dutch) {
                "RTSP-URL moet beginnen met rtsp:// en een host bevatten."
            } else {
                "RTSP URL must start with rtsp:// and include a host."
            }
        }
        val host = nl.xiro.xplorerv.net.CleartextHosts.rtspHost(rtspUrl)
        if (!nl.xiro.xplorerv.net.CleartextHosts.isAllowed(host)) {
            return if (dutch) {
                "RTSP-host moet op de cleartext-allowlist staan (192.168.1.x / 192.168.2.x / localhost)."
            } else {
                "RTSP host must be on the cleartext allowlist (192.168.1.x / 192.168.2.x / localhost)."
            }
        }
        return null
    }
}
