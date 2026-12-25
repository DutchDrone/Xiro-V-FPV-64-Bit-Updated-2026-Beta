package nl.xiro.xplorerv.ui.fpv

import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.net.NovatekInterpreter
import nl.xiro.xplorerv.telemetry.EndpointStats
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder

object FpvHudFormat {
    const val UNKNOWN = "—"
    const val FLIGHT_WAIT_NOTICE = "Hoogte, satellieten, snelheid en gimbal blijven — tot die UDP 6800-velden bevestigd zijn."
    const val PLAYER_LIVE = "Live"
    const val PLAYER_ERROR = "Error"
    const val PLAYER_BUFFERING = "Buffering"
    const val PLAYER_IDLE = "Idle"
    const val PLAYER_ENDED = "Ended"
    const val PLAYER_UNKNOWN = "Unknown"
    const val PLAYER_NOT_CONNECTED = "NotConnected"
    const val PLAYER_CONNECTING = "Connecting"
    const val PLAYER_DECODER_READY = "DecoderReady"
    const val PLAYER_FIRST_FRAME = "FirstFrame"
    const val PLAYER_FROZEN = "Frozen"
    val CONFIRMED_TCP_PORTS = listOf(6666, 6662, 6660)

    const val MASKED_GPS = "••.•••, •.•••"

    fun flightSlots(
        live: Udp6800LiveSnapshot? = null,
        privacyMaskGps: Boolean = true,
    ): List<Pair<String, String>> {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale }
        val gps = if (frame != null) {
            if (privacyMaskGps) {
                MASKED_GPS
            } else {
                "${XiroTelemetryDecoder.formatCoord(frame.latitude, false)}, ${XiroTelemetryDecoder.formatCoord(frame.longitude, false)}"
            }
        } else {
            UNKNOWN
        }
        val distance = frame?.distanceToHomeMeters?.let { "${it.toInt()} m" } ?: UNKNOWN
        val heading = if (frame != null) XiroTelemetryDecoder.headingLabel(frame) else UNKNOWN
        return listOf(
            "D" to distance,
            "GPS" to gps,
            "HDG" to heading,
        )
    }

    fun compactHz(live: Udp6800LiveSnapshot?): String {
        if (live == null || !live.listening || live.stale) return UNKNOWN
        return String.format(java.util.Locale.US, "%.1f Hz", live.hz)
    }

    fun compactGps(live: Udp6800LiveSnapshot?, privacyMaskGps: Boolean = true): String {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return UNKNOWN
        if (privacyMaskGps) return MASKED_GPS
        return String.format(
            java.util.Locale.US,
            "%.3f,%.3f",
            frame.latitude,
            frame.longitude,
        )
    }

    fun compactDistance(live: Udp6800LiveSnapshot?): String {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return UNKNOWN
        return frame.distanceToHomeMeters?.let { "${it.toInt()} m" } ?: UNKNOWN
    }

    fun compactHeading(live: Udp6800LiveSnapshot?): String {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return UNKNOWN
        return XiroTelemetryDecoder.headingLabel(frame)
    }

    fun compactSwitch(live: Udp6800LiveSnapshot?): String? {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return null
        return XiroTelemetryDecoder.switchLabel(frame)
    }

    fun compactBattery(live: Udp6800LiveSnapshot?): String {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return UNKNOWN
        return XiroTelemetryDecoder.candidateBatteryLabel(frame)
    }

    fun compactBatteryPct(live: Udp6800LiveSnapshot?): Int? {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return null
        return frame.candidateBatteryPct
    }

    fun batteryWarningArgb(pct: Int?): Long {
        if (pct == null) return 0xFFF4F7FA
        return when {
            pct < 20 -> 0xFFFF5A6A
            pct < 30 -> 0xFFFFC107
            else -> 0xFFF4F7FA
        }
    }

    fun homeRelativeBearingDeg(live: Udp6800LiveSnapshot?): Float? {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return null
        return XiroTelemetryDecoder.homeRelativeBearingDeg(frame)?.toFloat()
    }

    fun cameraOnline(heartbeatOk: Boolean?, playerState: String, freeSdBytes: Long?): Boolean {
        return heartbeatOk == true || playerState == PLAYER_LIVE || playerState == "Live" ||
            playerState == PLAYER_FIRST_FRAME ||
            (freeSdBytes != null && freeSdBytes >= 0L)
    }

    fun statusPar(chips: List<String>, cmd: Int): Int? {
        val prefix = "$cmd="
        return chips.firstOrNull { it.startsWith(prefix) }?.substringAfter("=")?.toIntOrNull()
    }

    fun compactSd(bytes: Long?, dutch: Boolean = UiLanguage.dutch): String {
        if (bytes == null || bytes < 0L) return UNKNOWN
        return nl.xiro.xplorerv.net.StorageFormat.decimalAndBinary(bytes, dutch)
    }

    fun compactRes(width: Int?, height: Int?, fps: Float?): String {
        if (height == null || height <= 0) return UNKNOWN
        val label = when {
            height >= 1080 || (width != null && width >= 1920) -> "1080p"
            height >= 720 || (width != null && width >= 1280) -> "720p"
            else -> "${height}p"
        }
        val fpsPart = fps?.takeIf { it > 0f }?.let { "·${kotlin.math.round(it).toInt()}" } ?: ""
        return label + fpsPart
    }

    fun compactWifi(rssiDbm: Int?): String {
        return rssiDbm?.let { "$it" } ?: UNKNOWN
    }

    fun compactSpeed(label: String?): String {
        val value = label?.trim().orEmpty()
        return value.ifBlank { UNKNOWN }
    }

    fun udp6800Pill(live: Udp6800LiveSnapshot?, dutch: Boolean = UiLanguage.dutch): String {
        if (live == null || (!live.listening && !live.paused)) return "UDP 6800 —"
        if (live.paused) return if (dutch) "UDP 6800 gepauzeerd" else "UDP 6800 paused"
        if (live.stale) return "UDP 6800 stale · ${live.validPackets} pkt"
        val hz = String.format(java.util.Locale.US, "%.1f Hz", live.hz)
        return "UDP 6800 $hz · ${live.validPackets} pkt"
    }

    fun homeLine(
        live: Udp6800LiveSnapshot?,
        privacyMaskGps: Boolean = true,
        dutch: Boolean = UiLanguage.dutch,
    ): String {
        val frame = live?.lastFrame?.takeIf { live.listening && !live.stale } ?: return "Home $UNKNOWN"
        val dist = frame.distanceToHomeMeters?.let { "${it.toInt()} m" } ?: UNKNOWN
        val distanceLabel = if (dutch) "GPS-afstand tot home-punt" else "GPS distance to home point"
        if (privacyMaskGps) return "Home $MASKED_GPS · $distanceLabel $dist"
        val lat = XiroTelemetryDecoder.formatCoord(frame.homeLatitude, false)
        val lon = XiroTelemetryDecoder.formatCoord(frame.homeLongitude, false)
        return "Home $lat, $lon · $distanceLabel $dist"
    }

    fun cameraSurfaceHint(
        playerState: String,
        playerError: String?,
        videoReady: Boolean,
        dutch: Boolean = UiLanguage.dutch,
    ): String? {
        if ((playerState == PLAYER_LIVE || playerState == "Live") && playerError == null) return null
        if (videoReady && playerError == null) return null
        if (playerState == PLAYER_FROZEN) {
            return if (dutch) "Beeld bevroren — opnieuw verbinden…" else "Video frozen — reconnecting…"
        }
        if (playerState == PLAYER_DECODER_READY) {
            return if (dutch) "Decoder klaar — wacht op eerste frame…" else "Decoder ready — waiting for first frame…"
        }
        val detail = (playerError ?: playerState).lowercase()
        val unreachable = playerError != null ||
            playerState == PLAYER_ERROR ||
            playerState == "Fout" ||
            detail.contains("enetunreach") ||
            detail.contains("timeout") ||
            detail.contains("econn") ||
            detail.contains("unreachable") ||
            detail.contains("failed to connect") ||
            detail.contains("niet verbonden") ||
            detail.contains("not connected")
        return if (unreachable) {
            if (dutch) {
                "Camera niet bereikbaar — check wifi-LED op zender"
            } else {
                "Camera unreachable — check the Wi-Fi LED on the transmitter"
            }
        } else {
            if (dutch) "Opnieuw verbinden…" else "Reconnecting…"
        }
    }

    fun utcLine(live: Udp6800LiveSnapshot?): String {
        val utc = live?.lastFrame?.utc?.takeIf { live.listening && !live.stale } ?: return "FC UTC $UNKNOWN"
        return "FC ${utc.isoUtc()}"
    }

    fun camRegLabel(value: Int?, dutch: Boolean = UiLanguage.dutch): String {
        if (value == null) return "Cam-reg: $UNKNOWN"
        val short = when (value) {
            0 -> if (dutch) "vol" else "full"
            1 -> "med"
            2 -> if (dutch) "laag" else "low"
            3, 4 -> if (dutch) "leeg" else "empty"
            5 -> if (dutch) "laden" else "charging"
            else -> "?"
        }
        return "Cam-reg: $value ($short)"
    }

    fun clockUnsynced(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return text.contains("1969") || text.contains("1970")
    }

    fun capturePill(endpoints: List<EndpointStats>, host: String): String {
        return CONFIRMED_TCP_PORTS.joinToString(" · ") { port ->
            val endpoint = "$host:$port"
            val bytes = endpoints.firstOrNull { it.endpoint == endpoint }?.bytes ?: 0L
            "$port: $bytes B"
        }
    }

    fun wifiLine(
        connected: Boolean,
        rssiDbm: Int?,
        bars: Int?,
        bound: Boolean,
        dutch: Boolean = UiLanguage.dutch,
    ): String {
        val link = if (connected) "Wi-Fi" else if (dutch) "geen Wi-Fi" else "no Wi-Fi"
        val signal = when {
            rssiDbm != null && bars != null -> "$rssiDbm dBm · $bars/4"
            rssiDbm != null -> "$rssiDbm dBm"
            else -> "RSSI —"
        }
        val bind = when {
            bound && dutch -> "gebonden"
            bound -> "bound"
            dutch -> "niet gebonden"
            else -> "not bound"
        }
        return "$link · $signal · $bind"
    }

    fun videoLine(state: String, width: Int?, height: Int?, fps: Float?, codec: String?, latencyMs: Long?): String {
        val size = if (width != null && height != null && width > 0 && height > 0) "${width}x${height}" else UNKNOWN
        val fpsText = if (fps != null && fps > 0f) String.format(java.util.Locale.US, "%.1f fps", fps) else UNKNOWN
        val codecText = codec?.ifBlank { null } ?: UNKNOWN
        val latency = latencyMs?.let { "$it ms" } ?: UNKNOWN
        return "$state · $size · $fpsText · $codecText · $latency"
    }

    fun recordingLabel(recording: Boolean, seconds: Long?, dutch: Boolean = UiLanguage.dutch): String {
        if (!recording) return if (dutch) "REC uit" else "REC off"
        val timer = seconds?.let { "%02d:%02d".format(it / 60, it % 60) } ?: UNKNOWN
        return "REC $timer"
    }

    fun heartbeatLabel(ok: Boolean?, dutch: Boolean = UiLanguage.dutch): String = when (ok) {
        true -> "HB OK"
        false -> if (dutch) "HB FOUT" else "HB FAIL"
        null -> "HB $UNKNOWN"
    }

    fun modeLabel(raw: String?, dutch: Boolean = UiLanguage.dutch): String {
        val prefix = if (dutch) "Modus" else "Mode"
        return if (raw.isNullOrBlank()) "$prefix $UNKNOWN" else "$prefix raw=$raw"
    }

    fun displayPlayerState(token: String, dutch: Boolean = UiLanguage.dutch): String = when (token) {
        PLAYER_LIVE, "Live" -> "Live"
        PLAYER_ERROR, "Fout" -> if (dutch) "Fout" else "Error"
        PLAYER_BUFFERING, "Bufferen…" -> if (dutch) "Bufferen…" else "Buffering…"
        PLAYER_IDLE, "Idle / niet verbonden" -> if (dutch) "Idle / niet verbonden" else "Idle / not connected"
        PLAYER_ENDED, "Stream beëindigd" -> if (dutch) "Stream beëindigd" else "Stream ended"
        PLAYER_NOT_CONNECTED, "Nog niet verbonden" -> if (dutch) "Nog niet verbonden" else "Not connected yet"
        PLAYER_CONNECTING -> if (dutch) "Verbinden" else "Connecting"
        PLAYER_DECODER_READY -> if (dutch) "Decoder klaar" else "Decoder ready"
        PLAYER_FIRST_FRAME -> if (dutch) "Eerste frame" else "First frame"
        PLAYER_FROZEN -> if (dutch) "Bevroren" else "Frozen"
        PLAYER_UNKNOWN, "Onbekende status" -> if (dutch) "Onbekende status" else "Unknown status"
        else -> token
    }
}
