package nl.xiro.xplorerv.diag

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.net.CameraWriteLog
import nl.xiro.xplorerv.net.H264SpsParser
import nl.xiro.xplorerv.net.MovieResolutionVerify
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekUrlBuilder
import nl.xiro.xplorerv.net.NovatekXmlParser
import nl.xiro.xplorerv.net.RtspHandshake
import nl.xiro.xplorerv.net.StreamStatsStore
import nl.xiro.xplorerv.telemetry.GpsRedactor
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import java.util.Locale

@OptIn(UnstableApi::class)
object DiagnosticBundle {
    fun collect(app: XiroApp, settings: AppSettings, gpsRedacted: Boolean = true): String {
        return try {
            collectUnguarded(app, settings, gpsRedacted)
        } catch (t: Throwable) {
            val crash = CrashLogStore.readSanitized(app) ?: UiCopy.t("Geen crashlog.", "No crash log.")
            buildString {
                appendLine("=== Crashlog ===")
                appendLine(crash)
                appendLine()
                appendLine("XIRO V Companion diagnostic bundle")
                appendLine("gpsRedacted=$gpsRedacted")
                appendLine("bundleError=${t.javaClass.name}: ${t.message ?: "—"}")
            }.trim()
        }
    }

    fun formatLiveStream(rtsp: nl.xiro.xplorerv.net.RtspUiState): String {
        val player = when (rtsp.playerState) {
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_IDLE,
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_NOT_CONNECTED,
            -> "IDLE"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_BUFFERING,
            -> "BUFFERING"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_CONNECTING,
            -> "CONNECTING"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_DECODER_READY,
            -> "DECODER_READY"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_FIRST_FRAME,
            -> "FIRST_FRAME"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_LIVE -> "LIVE"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_FROZEN -> "FROZEN"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_ENDED -> "ENDED"
            nl.xiro.xplorerv.ui.fpv.FpvHudFormat.PLAYER_ERROR ->
                "ERROR: ${rtsp.playerError ?: "unknown"}"
            else -> rtsp.playerState
        }
        val videoW = rtsp.videoWidth ?: 0
        val videoH = rtsp.videoHeight ?: 0
        val error = rtsp.playerError ?: "—"
        return "player=$player firstFrame=${rtsp.firstFrameRendered} transport=${rtsp.rtpTransport} retry=${rtsp.reconnectAttempt} surface=${rtsp.surfaceWidth}x${rtsp.surfaceHeight} video=${videoW}x${videoH} error=$error"
    }

    fun formatMeasuredStream(rtsp: nl.xiro.xplorerv.net.RtspUiState): String {
        val declaredFps = rtsp.declaredFps?.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        val declaredBitrate = rtsp.declaredBitrateBps?.takeIf { it > 0 }?.toString() ?: "—"
        val measuredFps = rtsp.measuredFps?.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        val p95 = rtsp.p95IntervalMs?.toString() ?: "—"
        val bytes = rtsp.measuredBytesPerSec?.toString() ?: "—"
        val ttff = rtsp.timeToFirstFrameMs?.toString() ?: "—"
        val recovery = rtsp.recoveryDurationMs?.toString() ?: "—"
        return "declaredFps=$declaredFps declaredBitrateBps=$declaredBitrate measuredFps=$measuredFps p95IntervalMs=$p95 bytesPerSec=$bytes decoderDrops=${rtsp.decoderDroppedFrames} timeToFirstFrameMs=$ttff recoveryDurationMs=$recovery sdpAsKbps=${rtsp.sdpAsKbps ?: "—"} stalls=${rtsp.stallCount} lastStallGapMs=${rtsp.lastStallGapMs}"
    }

    fun formatHitBox(snapshot: nl.xiro.xplorerv.vision.HitBoxRuntimeSnapshot): String {
        val reason = snapshot.reason ?: "—"
        return "kind=${snapshot.kind} chip=${snapshot.chipLabel ?: "—"} reason=$reason"
    }

    fun formatUdpHeader(udp: Udp6800LiveSnapshot, gpsRedacted: Boolean): String {
        val hz = String.format(Locale.US, "%.1f", udp.hz)
        return "UDP :6800 gpsRedacted=$gpsRedacted listening=${udp.listening} packets=${udp.validPackets} hz=$hz"
    }

    private fun collectUnguarded(app: XiroApp, settings: AppSettings, gpsRedacted: Boolean): String {
        val dutch = app.localeController.isDutch()
        val timeout = settings.requestTimeoutMs.coerceAtLeast(2000)
        val udp = app.udp6800Listener.snapshot()
        val rtspUi = app.rtspSession.ui.value
        val skipRtsp = nl.xiro.xplorerv.net.DiagnosticRtspPolicy.shouldSkipProbe(
            fpvActive = rtspUi.running,
            recording = app.recordingActive.get(),
            recordTransitioning = app.cameraHttpGate.isRecordTransitioning,
        )
        val udpJsonl = if (gpsRedacted) GpsRedactor.redactCaptureJsonl(udp.jsonl) else udp.jsonl
        val crash = CrashLogStore.readSanitized(app)
            ?: UiCopy.t("Geen crashlog.", "No crash log.", dutch)
        val cmd3002 = get(app, settings, NovatekCommands.QUERY_COMMANDS, timeout)
        val cmd3014 = get(app, settings, NovatekCommands.CURRENT_STATUS, timeout)
        val cmd2009 = get(app, settings, NovatekCommands.MOVIE_MAX_RECORD_TIME, timeout)
        val cmd3017 = get(app, settings, NovatekCommands.DISK_FREE, timeout)
        val fileList = app.httpClient.getFileList(
            NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.ALL_FILES),
            timeout.coerceAtLeast(8_000),
        )
        val handshake = if (skipRtsp) {
            null
        } else {
            RtspHandshake.probe(
                app.networkManager,
                settings.rtspUrl,
                nl.xiro.xplorerv.net.DiagnosticRtspPolicy.DIAGNOSTIC_TIMEOUT_MS,
            )
        }
        val sdp = handshake?.describe?.body.orEmpty()
        val sps = H264SpsParser.parseSdp(sdp)
        val stream = StreamStatsStore.last
        val rtsp = rtspUi
        val hitBox = nl.xiro.xplorerv.vision.HitBoxRuntimeStore.snapshot.value
        val udpSummary = buildString {
            appendLine(formatUdpHeader(udp, gpsRedacted))
            if (udpJsonl.isBlank()) {
                appendLine(UiCopy.t("geen UDP-frames in deze sessie", "no UDP frames in this session", dutch))
            } else {
                append(udpJsonl.lineSequence().take(8).joinToString("\n"))
            }
        }
        val value2009 = MovieResolutionVerify.cmdValuePreferValue(NovatekXmlParser.parse(cmd2009.body), 2009)
        val raw = buildString {
            appendLine("=== Crashlog ===")
            appendLine(crash)
            appendLine()
            appendLine("XIRO V Companion diagnostic bundle")
            appendLine("gpsRedacted=$gpsRedacted")
            appendLine()
            appendLine("=== cmd=3002 ===")
            appendLine(cmd3002.body ?: cmd3002.error ?: "—")
            appendLine()
            appendLine("=== cmd=3014 ===")
            appendLine(cmd3014.body ?: cmd3014.error ?: "—")
            appendLine()
            appendLine("=== cmd=2009 ===")
            appendLine(cmd2009.body ?: cmd2009.error ?: "—")
            appendLine("parsed Value=$value2009")
            appendLine()
            appendLine("=== cmd=3017 ===")
            appendLine(cmd3017.body ?: cmd3017.error ?: "—")
            appendLine()
            appendLine("=== cmd=3015 ===")
            appendLine(fileList.first.body ?: fileList.first.error ?: "—")
            appendLine("files=${fileList.second?.files?.size ?: 0} status=${fileList.second?.status ?: "—"}")
            appendLine()
            appendLine("=== RTSP SDP ===")
            if (skipRtsp) {
                appendLine(nl.xiro.xplorerv.net.DiagnosticRtspPolicy.skipMessage(dutch))
            } else {
                appendLine(if (sdp.isBlank()) (handshake?.error ?: "—") else sdp)
                appendLine(
                    nl.xiro.xplorerv.net.DiagnosticRtspPolicy.describeLayers(
                        tcpReachable = handshake?.responded == true || handshake?.options != null,
                        statusLine = handshake?.options?.statusLine,
                        sdpUsable = sdp.isNotBlank(),
                        firstFrame = rtsp.firstFrameRendered,
                        dutch = dutch,
                    ),
                )
            }
            appendLine()
            appendLine("=== H.264 SPS ===")
            appendLine(sps.summary())
            if (sps.parseNote != null) appendLine(sps.parseNote)
            appendLine()
            appendLine("=== last camera writes ===")
            appendLine(CameraWriteLog.render(dutch))
            appendLine()
            appendLine("=== live stream ===")
            appendLine(stream.pill())
            appendLine(formatLiveStream(rtsp))
            appendLine(formatMeasuredStream(rtsp))
            appendLine(
                "wifiLock acquired=${app.flightWifiLock.isHeld()} refCount=${app.flightWifiLock.heldCount()} lastError=${app.flightWifiLock.lastError ?: "—"}",
            )
            appendLine(
                "network bindState=${app.networkManager.bindState} epoch=${app.networkManager.networkEpoch} rssiDbm=${app.networkManager.snapshot.value.rssiDbm ?: "—"} rssiAgeMs=${app.networkManager.snapshot.value.rssiAgeMs ?: "—"}",
            )
            appendLine(nl.xiro.xplorerv.telemetry.LinkEventLog.hitBoxSummary())
            appendLine()
            appendLine("=== HitBox ===")
            appendLine(formatHitBox(hitBox))
            appendLine()
            appendLine("=== UDP :6800 ===")
            append(udpSummary)
        }.trim()
        return if (gpsRedacted) GpsRedactor.sanitizeText(raw) else raw
    }

    private fun get(
        app: XiroApp,
        settings: AppSettings,
        cmd: Int,
        timeout: Int,
    ): nl.xiro.xplorerv.net.HttpProbeResult {
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd)
        return app.httpClient.get(url, timeout, maxBodyChars = 200_000)
    }
}
