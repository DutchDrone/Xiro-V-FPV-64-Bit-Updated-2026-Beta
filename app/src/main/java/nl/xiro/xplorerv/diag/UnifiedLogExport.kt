package nl.xiro.xplorerv.diag

import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.BitrateReadback
import nl.xiro.xplorerv.net.CameraWriteLog
import nl.xiro.xplorerv.net.LiveStreamBitrate
import nl.xiro.xplorerv.net.MovieResolutionVerify
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekUrlBuilder
import nl.xiro.xplorerv.net.NovatekXmlParser
import nl.xiro.xplorerv.net.StreamStatsStore
import nl.xiro.xplorerv.net.WifiRadarFormat
import nl.xiro.xplorerv.telemetry.EndpointStats
import nl.xiro.xplorerv.telemetry.GpsRedactor
import nl.xiro.xplorerv.telemetry.LinkEventLog
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UnifiedLogInput(
    val generatedAtMs: Long = System.currentTimeMillis(),
    val versionName: String,
    val versionCode: Int,
    val packageName: String,
    val deviceManufacturer: String,
    val deviceModel: String,
    val sdkInt: Int,
    val settings: AppSettings,
    val wifiDbm: Int?,
    val wifiMbps: Int?,
    val wifiChannel: Int?,
    val wifiFrequencyMhz: Int?,
    val wifiLockAcquired: Boolean,
    val wifiBound: Boolean,
    val bindState: String,
    val rtspTransport: String,
    val videoWidth: Int?,
    val videoHeight: Int?,
    val fps: Float?,
    val kbps: Int?,
    val sdpAsKbps: Int?,
    val cmd3002: String,
    val cmd3014: String,
    val liveSize2010: String,
    val liveBitrate2014: String,
    val sdFree: String,
    val cameraWrites: String,
    val linkEvents: String,
    val udp: Udp6800LiveSnapshot,
    val tcpStats: List<EndpointStats>,
    val tcpBytesSent: Int,
    val udpBytesSent: Int,
    val crashLog: String? = null,
    val voiceDiagnostics: String = "voice: engine=— init=Idle language=— voices=0 lastError=—",
)

@OptIn(UnstableApi::class)
object UnifiedLogExport {
    const val FILE_NAME = "xiro-v-companion-log.txt"
    const val SECTION_APP = "=== App / settings ==="
    const val SECTION_WIFI = "=== Wi-Fi radar / network ==="
    const val SECTION_CAMERA = "=== Camera capabilities / readbacks ==="
    const val SECTION_LINK = "=== Link-events ==="
    const val SECTION_UDP = "=== UDP :6800 ==="
    const val SECTION_TCP = "=== Passive TCP listeners ==="

    private val ssidLeak = Regex("""(?i)\b(?:ssid|bssid)\s*[=:]\s*\S+""")
    private val macLeak = Regex("""\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\b""")

    fun collect(app: XiroApp, settings: AppSettings, gpsRedacted: Boolean = settings.gpsRedacted): String {
        val timeout = settings.requestTimeoutMs.coerceAtLeast(2000)
        val wifi = app.networkManager.snapshot.value
        val rtsp = app.rtspSession.ui.value
        val stream = StreamStatsStore.last
        val cmd3002 = get(app, settings, NovatekCommands.QUERY_COMMANDS, timeout)
        val cmd3014 = get(app, settings, NovatekCommands.CURRENT_STATUS, timeout)
        val cmd2010 = get(app, settings, NovatekCommands.LIVE_SIZE, timeout)
        val cmd2014 = get(app, settings, NovatekCommands.LIVE_BITRATE, timeout)
        val cmd3017 = get(app, settings, NovatekCommands.DISK_FREE, timeout)
        val parsed2014 = NovatekXmlParser.parse(cmd2014.body)
        val versionName = runCatching { nl.xiro.xplorerv.BuildConfig.VERSION_NAME }.getOrDefault("1.5.31")
        val versionCode = runCatching { nl.xiro.xplorerv.BuildConfig.VERSION_CODE }.getOrDefault(37)
        val linkEvents = LinkEventLog.render(dutch = false)
        val live2014 = BitrateReadback.kbPerSec(parsed2014, 2014)
        if (!live2014.isNullOrBlank()) {
            nl.xiro.xplorerv.net.LiveBitrateStore.lastReadbackKbps = live2014
        }
        val write2014 = CameraWriteLog.snapshot().firstOrNull { it.cmd == NovatekCommands.LIVE_BITRATE }?.requested
        return render(
            UnifiedLogInput(
                versionName = versionName,
                versionCode = versionCode,
                packageName = app.packageName,
                deviceManufacturer = Build.MANUFACTURER.orEmpty(),
                deviceModel = Build.MODEL.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                settings = settings,
                wifiDbm = wifi.rssiDbm,
                wifiMbps = wifi.linkSpeedMbps,
                wifiChannel = wifi.channel,
                wifiFrequencyMhz = wifi.frequencyMhz,
                wifiLockAcquired = wifi.wifiLockAcquired || app.flightWifiLock.isHeld(),
                wifiBound = wifi.wifiBound || wifi.processBound,
                bindState = wifi.bindState,
                rtspTransport = rtsp.rtpTransport,
                videoWidth = rtsp.videoWidth ?: stream.width,
                videoHeight = rtsp.videoHeight ?: stream.height,
                fps = rtsp.measuredFps
                    ?: app.rtspSession.lastKnownFps
                    ?: stream.fps
                    ?: DiagnosticFieldFallback.measuredFps(linkEvents),
                kbps = rtsp.measuredBytesPerSec?.let { ((it * 8L) / 1000L).toInt() }
                    ?: stream.bitrateBps?.div(1000),
                sdpAsKbps = rtsp.sdpAsKbps
                    ?: app.rtspSession.lastKnownSdpAsKbps
                    ?: DiagnosticFieldFallback.sdpAsKbps(linkEvents),
                cmd3002 = cmd3002.body ?: cmd3002.error ?: "—",
                cmd3014 = cmd3014.body ?: cmd3014.error ?: "—",
                liveSize2010 = MovieResolutionVerify.cmdValuePreferValue(NovatekXmlParser.parse(cmd2010.body), 2010)
                    ?: cmd2010.error ?: "—",
                liveBitrate2014 = live2014
                    ?: nl.xiro.xplorerv.net.LiveBitrateStore.lastReadbackKbps
                    ?: nl.xiro.xplorerv.net.LiveBitrateStore.lastRequestedKbps
                    ?: write2014
                    ?: cmd2014.error
                    ?: "—",
                sdFree = MovieResolutionVerify.cmdValuePreferValue(NovatekXmlParser.parse(cmd3017.body), 3017)
                    ?: cmd3017.body ?: cmd3017.error ?: "—",
                cameraWrites = CameraWriteLog.render(dutch = false),
                linkEvents = linkEvents,
                udp = app.udp6800Listener.snapshot(),
                tcpStats = app.telemetryListener.snapshot(),
                tcpBytesSent = app.telemetryListener.applicationBytesSent.get(),
                udpBytesSent = app.udp6800Listener.applicationBytesSent.get(),
                crashLog = CrashLogStore.exportText(app),
                voiceDiagnostics = runCatching { app.voiceAlerts.diagnosticsLine() }
                    .getOrDefault("voice: engine=— init=Idle language=— voices=0 lastError=—"),
            ),
            gpsRedacted = gpsRedacted,
        )
    }

    fun render(input: UnifiedLogInput, gpsRedacted: Boolean = true): String {
        val settings = input.settings
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(input.generatedAtMs))
        val raw = buildString {
            appendLine("XIRO V Companion unified log & telemetry export")
            appendLine("generated=$stamp")
            appendLine("gpsRedacted=$gpsRedacted")
            appendLine("gpsMasked=${settings.gpsMasked}")
            appendLine()
            appendLine(SECTION_APP)
            appendLine("app=XIRO V Companion")
            appendLine("package=${input.packageName}")
            appendLine("versionName=${input.versionName}")
            appendLine("versionCode=${input.versionCode}")
            appendLine("userAgent=XIRO-V-Companion/${input.versionName}")
            appendLine("device=${input.deviceManufacturer} ${input.deviceModel} sdk=${input.sdkInt}")
            appendLine("appMode=${settings.appMode.storageValue}")
            appendLine("rtspTransportMode=${settings.rtspTransportMode.storageValue}")
            appendLine("wifiLowLatencyLock=${settings.wifiLowLatencyLock}")
            appendLine("showWifiHudBadge=${settings.showWifiHudBadge}")
            appendLine("streamPreset=${settings.streamPreset}")
            appendLine("customLiveBitrate=${LiveStreamBitrate.label(settings.customLiveBitrateMbps, dutch = false)}")
            appendLine("liveCatchUp=off")
            appendLine(input.voiceDiagnostics)
            appendLine("photoAutoModeSwitch=${settings.photoAutoModeSwitch}")
            appendLine("gpsRedacted=${settings.gpsRedacted}")
            appendLine("gpsMasked=${settings.gpsMasked}")
            appendLine("bufferPreset=${settings.bufferPreset}")
            appendLine("decoderLowLatency=${settings.decoderLowLatency}")
            if (!input.crashLog.isNullOrBlank()) {
                appendLine("crashLog:")
                appendLine(input.crashLog)
            }
            appendLine()
            appendLine(SECTION_WIFI)
            appendLine("rssi=${WifiRadarFormat.dbm(input.wifiDbm)}")
            appendLine("linkSpeed=${WifiRadarFormat.mbps(input.wifiMbps)}")
            appendLine("channel=${input.wifiChannel?.let { "ch $it" } ?: "ch —"} frequencyMhz=${input.wifiFrequencyMhz ?: "—"}")
            appendLine("quality=${WifiRadarFormat.quality(input.wifiDbm, dutch = false)}")
            appendLine("wifiLock=${if (input.wifiLockAcquired) "acquired" else "released"} enabled=${settings.wifiLowLatencyLock}")
            appendLine("bind=${if (input.wifiBound) "pinned" else "unpinned"} state=${input.bindState}")
            appendLine("rtspTransport=${input.rtspTransport}")
            appendLine("resolution=${input.videoWidth ?: "—"}x${input.videoHeight ?: "—"}")
            appendLine("fps=${input.fps?.let { String.format(Locale.US, "%.1f", it) } ?: "—"}")
            appendLine("kbps=${input.kbps ?: "—"}")
            appendLine("sdpAsKbps=${input.sdpAsKbps ?: "—"}")
            appendLine()
            appendLine(SECTION_CAMERA)
            appendLine("cmd=2010 liveSize=${input.liveSize2010}")
            appendLine("cmd=2014 liveBitrateKbps=${input.liveBitrate2014}")
            appendLine("cmd=3017 sdFree=${input.sdFree}")
            appendLine("cmd=3002:")
            appendLine(input.cmd3002)
            appendLine("cmd=3014:")
            appendLine(input.cmd3014)
            appendLine(input.cameraWrites)
            appendLine()
            appendLine(SECTION_LINK)
            appendLine(input.linkEvents.ifBlank { "No link events yet." })
            appendLine()
            appendLine(SECTION_UDP)
            append(formatUdp(input.udp, gpsRedacted))
            appendLine()
            appendLine(SECTION_TCP)
            appendLine("tcpApplicationBytesSent=${input.tcpBytesSent}")
            appendLine("udpApplicationBytesSent=${input.udpBytesSent}")
            appendLine("passiveTxZero=${input.tcpBytesSent == 0 && input.udpBytesSent == 0}")
            val wanted = listOf(6660, 6662, 6666)
            wanted.forEach { port ->
                val row = input.tcpStats.firstOrNull { it.endpoint.endsWith(":$port") }
                if (row == null) {
                    appendLine("tcp:$port status=— packets=0 bytes=0 tx=0")
                } else {
                    appendLine(
                        "tcp:$port status=${row.status} packets=${row.packets} bytes=${row.bytes} tx=0 lastLen=${row.lastLength ?: "—"}",
                    )
                }
            }
            input.tcpStats.filter { stats -> wanted.none { stats.endpoint.endsWith(":$it") } }.forEach { row ->
                appendLine("${row.proto}:${row.endpoint} status=${row.status} packets=${row.packets} bytes=${row.bytes} tx=0")
            }
        }.trim()
        val redacted = if (gpsRedacted) GpsRedactor.sanitizeText(raw) else raw
        return stripWifiIds(redacted)
    }

    fun formatUdp(udp: Udp6800LiveSnapshot, gpsRedacted: Boolean): String {
        val jsonl = if (gpsRedacted) GpsRedactor.redactCaptureJsonl(udp.jsonl) else udp.jsonl
        val hex = when {
            udp.lastHex.isBlank() -> "—"
            gpsRedacted -> redactHex(udp.lastHex)
            else -> udp.lastHex
        }
        val frame = udp.lastFrame
        return buildString {
            appendLine(DiagnosticBundle.formatUdpHeader(udp, gpsRedacted))
            appendLine("bytesSent=${udp.bytesSent} stale=${udp.stale} dropCount=${udp.dropCount}")
            if (frame == null) {
                appendLine("lastFrame=—")
            } else if (gpsRedacted) {
                appendLine(
                    "lastFrame heading=${"%.1f".format(Locale.US, frame.headingDeg)} battery=${frame.candidateBatteryPct ?: "—"} gps=redacted home=redacted b[3..18]=00",
                )
            } else {
                appendLine(
                    "lastFrame lat=${frame.latitude} lon=${frame.longitude} homeLat=${frame.homeLatitude ?: "—"} homeLon=${frame.homeLongitude ?: "—"} heading=${"%.1f".format(Locale.US, frame.headingDeg)}",
                )
            }
            appendLine("lastHex=$hex")
            if (jsonl.isBlank()) {
                appendLine("no UDP frames in this session")
            } else {
                appendLine("recent frames:")
                append(jsonl.lineSequence().toList().takeLast(12).joinToString("\n"))
                appendLine()
            }
        }
    }

    fun redactHex(hex: String): String {
        val raw = hex.chunked(2).mapNotNull { chunk ->
            chunk.toIntOrNull(16)?.toByte()
        }.toByteArray()
        if (raw.isEmpty()) return hex
        return GpsRedactor.redactUdp6800Frame(raw).joinToString("") { "%02x".format(it) }
    }

    fun stripWifiIds(text: String): String {
        return macLeak.replace(ssidLeak.replace(text, "wifi-id=redacted"), "bssid-redacted")
    }

    private fun get(
        app: XiroApp,
        settings: AppSettings,
        cmd: Int,
        timeout: Int,
    ) = app.httpClient.get(
        NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd),
        timeout,
        maxBodyChars = 200_000,
    )
}
