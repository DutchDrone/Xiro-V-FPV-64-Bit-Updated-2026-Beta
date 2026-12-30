package nl.xiro.xplorerv.net

/**
 * Idle stream-resolution change on NT96655 / LIVE555:
 * pause polls → stop RTSP → cmd=2015&par=0 → cmd=2010 → cmd=2014 →
 * cmd=2015&par=1 → reopen RTSP → resume polls.
 * If 2015=0 fails, 2010/2014 still run, then 2015=1 and RTSP reopen still run.
 */
class StreamChangeSequencer(
    private val ports: RecordTransitionSequencer.Ports,
) {
    data class Outcome(
        val ok: Boolean,
        val blocked: Boolean,
        val error: String?,
        val steps: List<String>,
        val rtspRestarts: Int,
        val sent2010: Int,
        val sent2014: Int,
        val sent2015: Int,
        val appliedLiveSizePar: String?,
    )

    suspend fun apply(
        liveSizePar: String?,
        liveBitrateKbps: String?,
        recording: Boolean,
        transitioning: Boolean,
        dutch: Boolean = true,
        fallbackLiveSizePar: String? = null,
    ): Outcome {
        val steps = mutableListOf<String>()
        var sent2010 = 0
        var sent2014 = 0
        var sent2015 = 0
        var rtspRestarts = 0
        var appliedPar = liveSizePar
        var ok = false
        var error: String? = null
        fun mark(step: String, detail: String = "") {
            steps += step
            ports.log(step, detail)
            nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "info", "STREAM $step $detail")
        }
        if (recording || transitioning) {
            mark("BLOCKED", "recording=$recording transitioning=$transitioning")
            return Outcome(
                ok = false,
                blocked = true,
                error = blockedMessage(dutch),
                steps = steps,
                rtspRestarts = 0,
                sent2010 = 0,
                sent2014 = 0,
                sent2015 = 0,
                appliedLiveSizePar = null,
            )
        }
        mark("WAIT_CONFIRMED")
        if (!ports.waitUntilConfirmed(DroneConfirmWait.TIMEOUT_MS)) {
            val reason = "STREAM aborted: drone Wi-Fi not confirmed after ${DroneConfirmWait.TIMEOUT_MS} ms"
            mark("WAIT_CONFIRMED_TIMEOUT", reason)
            return Outcome(
                ok = false,
                blocked = false,
                error = reason,
                steps = steps,
                rtspRestarts = 0,
                sent2010 = 0,
                sent2014 = 0,
                sent2015 = 0,
                appliedLiveSizePar = null,
            )
        }
        ports.pausePolls()
        mark("WAIT_INFLIGHT")
        ports.waitInflight(CameraHttpGate.WAIT_INFLIGHT_MS)
        mark("PAUSE_POLLS")
        var liveViewStopped = false
        try {
            ports.stopRtsp()
            mark("RTSP_STOP")
            ports.delayMs(RecordTransitionSequencer.RTSP_SETTLE_MS)
            liveViewStopped = true
            val stopLive = ports.httpGet(NovatekCommands.LIVE_START, "0", 4_000)
            sent2015 += 1
            mark("CMD_2015_STOP", describe(stopLive, NovatekCommands.LIVE_START, "par=0"))
            ports.delayMs(LIVEVIEW_SETTLE_MS)
            if (!liveSizePar.isNullOrBlank()) {
                val result = ports.httpGet(NovatekCommands.LIVE_SIZE, liveSizePar, 4_000)
                sent2010 += 1
                mark("CMD_2010", describe(result, NovatekCommands.LIVE_SIZE, "par=$liveSizePar"))
                if (accepted(result, NovatekCommands.LIVE_SIZE)) {
                    CameraWriteLog.record(
                        NovatekCommands.LIVE_SIZE,
                        liveSizePar,
                        "HTTP ${result.code ?: "—"} Status=${statusOf(result, NovatekCommands.LIVE_SIZE) ?: "—"}",
                    )
                }
                if (!accepted(result, NovatekCommands.LIVE_SIZE) &&
                    !fallbackLiveSizePar.isNullOrBlank() &&
                    fallbackLiveSizePar != liveSizePar
                ) {
                    val fallback = ports.httpGet(NovatekCommands.LIVE_SIZE, fallbackLiveSizePar, 4_000)
                    sent2010 += 1
                    appliedPar = fallbackLiveSizePar
                    mark("CMD_2010_FALLBACK", describe(fallback, NovatekCommands.LIVE_SIZE, "par=$fallbackLiveSizePar"))
                    if (accepted(fallback, NovatekCommands.LIVE_SIZE)) {
                        CameraWriteLog.record(
                            NovatekCommands.LIVE_SIZE,
                            fallbackLiveSizePar,
                            "HTTP ${fallback.code ?: "—"} Status=${statusOf(fallback, NovatekCommands.LIVE_SIZE) ?: "—"}",
                        )
                    }
                }
            }
            if (!liveBitrateKbps.isNullOrBlank()) {
                val result = ports.httpGet(NovatekCommands.LIVE_BITRATE, null, 4_000, str = liveBitrateKbps)
                sent2014 += 1
                mark("CMD_2014", describe(result, NovatekCommands.LIVE_BITRATE, "str=$liveBitrateKbps"))
                if (accepted(result, NovatekCommands.LIVE_BITRATE)) {
                    CameraWriteLog.record(
                        NovatekCommands.LIVE_BITRATE,
                        liveBitrateKbps,
                        "HTTP ${result.code ?: "—"} Status=${statusOf(result, NovatekCommands.LIVE_BITRATE) ?: "—"}",
                    )
                    LiveBitrateStore.lastRequestedKbps = liveBitrateKbps
                }
            }
            ports.delayMs(STREAM_SETTLE_MS)
            mark("SETTLE")
            ok = true
        } catch (t: Throwable) {
            mark("ERROR", t.message ?: t.javaClass.simpleName)
            ok = false
            error = t.message ?: t.javaClass.simpleName
        } finally {
            if (liveViewStopped) {
                runCatching {
                    val startLive = ports.httpGet(NovatekCommands.LIVE_START, "1", 4_000)
                    sent2015 += 1
                    mark("CMD_2015_START", describe(startLive, NovatekCommands.LIVE_START, "par=1"))
                    ports.delayMs(LIVEVIEW_SETTLE_MS)
                }.onFailure { t ->
                    mark("CMD_2015_START_ERROR", t.message ?: t.javaClass.simpleName)
                }
            }
            runCatching {
                ports.startRtspOnce()
                rtspRestarts += 1
                mark("RTSP_START")
                ports.waitRtspLive(RecordTransitionSequencer.RTSP_LIVE_WAIT_MS)
            }.onFailure { t ->
                mark("RTSP_START_ERROR", t.message ?: t.javaClass.simpleName)
            }
            ports.resumePolls()
            mark("RESUME_POLLS")
        }
        return Outcome(
            ok = ok,
            blocked = false,
            error = error,
            steps = steps,
            rtspRestarts = rtspRestarts,
            sent2010 = sent2010,
            sent2014 = sent2014,
            sent2015 = sent2015,
            appliedLiveSizePar = appliedPar,
        )
    }

    companion object {
        const val STREAM_SETTLE_MS = 400L
        const val LIVEVIEW_SETTLE_MS = 300L

        fun blockedMessage(dutch: Boolean): String {
            return if (dutch) {
                "Stop eerst de opname om streamresolutie te wisselen"
            } else {
                "Stop recording first to change stream resolution"
            }
        }

        fun statusOf(result: HttpProbeResult, cmd: Int): String? {
            val parsed = result.body?.let { NovatekXmlParser.parse(it) } ?: return null
            return parsed.commands.firstOrNull { it.cmd == cmd.toString() }?.status
                ?: parsed.commands.firstOrNull()?.status
        }

        fun accepted(result: HttpProbeResult, cmd: Int): Boolean {
            if (result.error != null) return false
            if (result.code != null && result.code !in 200..299) return false
            val status = statusOf(result, cmd)?.toIntOrNull() ?: return result.code in 200..299
            return status >= 0
        }

        fun describe(result: HttpProbeResult, cmd: Int, extra: String): String {
            val status = statusOf(result, cmd) ?: "—"
            return "$extra HTTP ${result.code ?: "—"} Status=$status error=${result.error ?: "—"}"
        }
    }
}
