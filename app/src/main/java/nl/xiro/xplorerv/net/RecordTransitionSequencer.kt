package nl.xiro.xplorerv.net

/**
 * Exact Novatek live↔record sequence:
 * pause polls → stop RTSP → (cmd=2009 on start) → cmd=2001 → settle → restart RTSP once → resume polls.
 */
class RecordTransitionSequencer(
    private val ports: Ports,
) {
    interface Ports {
        suspend fun waitInflight(timeoutMs: Long): Boolean
        fun pausePolls()
        fun resumePolls()
        suspend fun stopRtsp()
        suspend fun startRtspOnce()
        suspend fun waitRtspLive(timeoutMs: Long)
        suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String? = null): HttpProbeResult
        fun log(step: String, detail: String)
        suspend fun delayMs(ms: Long)
        fun nowMs(): Long
        suspend fun waitUntilConfirmed(timeoutMs: Long): Boolean = true
    }

    data class Outcome(
        val started: Boolean,
        val recording: Boolean,
        val abortedSdNotReady: Boolean,
        val error: String?,
        val steps: List<String>,
        val rtspRestarts: Int,
    )

    suspend fun start(dutch: Boolean = true): Outcome = run(start = true, dutch = dutch)

    suspend fun stop(dutch: Boolean = true): Outcome = run(start = false, dutch = dutch)

    private suspend fun run(start: Boolean, dutch: Boolean): Outcome {
        val steps = mutableListOf<String>()
        var rtspRestarts = 0
        fun mark(step: String, detail: String = "") {
            steps += step
            ports.log(step, detail)
        }
        ports.pausePolls()
        mark("WAIT_INFLIGHT")
        ports.waitInflight(CameraHttpGate.WAIT_INFLIGHT_MS)
        mark("PAUSE_POLLS")
        try {
            ports.stopRtsp()
            mark("RTSP_STOP")
            ports.delayMs(RTSP_SETTLE_MS)
            if (start) {
                val probe = ports.httpGet(NovatekCommands.MOVIE_MAX_RECORD_TIME, null, CMD_2009_TIMEOUT_MS)
                val parsed = NovatekXmlParser.parse(probe.body)
                val status = NovatekRecordFeedback.statusOf(parsed, NovatekCommands.MOVIE_MAX_RECORD_TIME)
                val value = NovatekRecordFeedback.valueOf(parsed, NovatekCommands.MOVIE_MAX_RECORD_TIME)
                mark("CMD_2009", "Status=${status ?: "—"} Value=${value ?: "—"} error=${probe.error ?: "—"}")
                if (probe.error == null && status == 0 && value == "0") {
                    mark("ERROR", NovatekRecordFeedback.sdNotReady(dutch))
                    ports.startRtspOnce()
                    rtspRestarts += 1
                    mark("RTSP_START")
                    ports.waitRtspLive(RTSP_LIVE_WAIT_MS)
                    return Outcome(
                        started = false,
                        recording = false,
                        abortedSdNotReady = true,
                        error = NovatekRecordFeedback.sdNotReady(dutch),
                        steps = steps,
                        rtspRestarts = rtspRestarts,
                    )
                }
            }
            val par = if (start) "1" else "0"
            val result = ports.httpGet(NovatekCommands.START_MOVIE, par, CMD_2001_TIMEOUT_MS)
            mark("CMD_2001", "par=$par ${NovatekRecordFeedback.message(NovatekCommands.START_MOVIE, result, dutch)}")
            val ok = NovatekRecordFeedback.succeeded(result, NovatekCommands.START_MOVIE)
            ports.delayMs(ENCODER_SETTLE_MS)
            mark("SETTLE")
            ports.startRtspOnce()
            rtspRestarts += 1
            mark("RTSP_START")
            ports.waitRtspLive(RTSP_LIVE_WAIT_MS)
            val recording = if (start) ok else !ok
            val error = if (ok) null else NovatekRecordFeedback.message(NovatekCommands.START_MOVIE, result, dutch)
            if (!ok) mark("ERROR", error ?: "2001 failed")
            return Outcome(
                started = ok && start,
                recording = recording,
                abortedSdNotReady = false,
                error = error,
                steps = steps,
                rtspRestarts = rtspRestarts,
            )
        } catch (t: Throwable) {
            mark("ERROR", t.javaClass.simpleName + ": " + (t.message ?: ""))
            runCatching {
                ports.startRtspOnce()
                rtspRestarts += 1
                mark("RTSP_START")
            }
            return Outcome(
                started = false,
                recording = !start,
                abortedSdNotReady = false,
                error = t.message ?: t.javaClass.simpleName,
                steps = steps,
                rtspRestarts = rtspRestarts,
            )
        } finally {
            ports.resumePolls()
            mark("RESUME_POLLS")
        }
    }

    companion object {
        const val RTSP_SETTLE_MS = 300L
        const val ENCODER_SETTLE_MS = 500L
        const val CMD_2009_TIMEOUT_MS = 2_000
        const val CMD_2001_TIMEOUT_MS = 8_000
        const val RTSP_LIVE_WAIT_MS = 8_000L
    }
}
