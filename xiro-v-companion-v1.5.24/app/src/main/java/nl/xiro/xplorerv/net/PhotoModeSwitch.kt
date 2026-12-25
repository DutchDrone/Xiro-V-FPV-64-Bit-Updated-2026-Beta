package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy

/**
 * Idle photo path: cmd=1001, or cmd=2017 while recording.
 * Experimental cmd=3001 auto-switch stays off by default. On this firmware it
 * can drop camera Wi-Fi/HTTP. If enabled, it runs only after 1001 returns -5
 * or -13, never while recording. 3001 polarity stays configurable.
 */
object PhotoModeSwitch {
    const val SETTLE_MS = 700L
    const val PHOTO_TIMEOUT_MS = PhotoCapture.TIMEOUT_MS

    fun moviePar(photoModePar: String): String = if (photoModePar == "1") "0" else "1"

    fun sanitizePhotoPar(raw: String?): String = if (raw == "1") "1" else "0"

    fun needsModeSwitch(status: String?): Boolean {
        val code = status?.toIntOrNull() ?: return false
        return code == -5 || code == -13
    }

    fun canAutoSwitch(
        autoEnabled: Boolean,
        recording: Boolean,
        transitioning: Boolean,
        supported: Set<Int>?,
        status: String?,
    ): Boolean {
        if (!autoEnabled) return false
        if (recording || transitioning) return false
        if (!needsModeSwitch(status)) return false
        return supported == null || NovatekCommands.MODE_CHANGE in supported
    }

    fun switchingHint(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        return UiCopy.t("Wisselen naar fotomodus (3001)...", "Switching to photo mode (3001)...", dutch)
    }

    fun stillFileError(
        photoModePar: String,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): String {
        return UiCopy.t(
            "Foto cmd=1001 geweigerd: WIFIAPP_RET_FILE_ERROR (-5) ook na fotomodus (3001 par=$photoModePar). Probeer 3001-polariteit om te draaien, of controleer SD-schrijffout/formattering. Formatteer niet met par=0.",
            "Photo cmd=1001 rejected: WIFIAPP_RET_FILE_ERROR (-5) even after photo mode (3001 par=$photoModePar). Try flipping 3001 polarity, or check SD write error/format. Do not format with par=0.",
            dutch,
        )
    }

    fun statusOf(result: HttpProbeResult, cmd: Int): String? {
        val parsed = result.body?.let { NovatekXmlParser.parse(it) } ?: return null
        return parsed.commands.firstOrNull { it.cmd == cmd.toString() }?.status
            ?: parsed.commands.firstOrNull()?.status
    }

    fun valueOf(result: HttpProbeResult, cmd: Int): String? {
        val parsed = result.body?.let { NovatekXmlParser.parse(it) } ?: return null
        return parsed.commands.firstOrNull { it.cmd == cmd.toString() }?.value
            ?: parsed.commands.firstOrNull { it.cmd == cmd.toString() }?.stringValue
            ?: parsed.commands.firstOrNull()?.value
    }
}

class PhotoModeSwitchSequencer(
    private val ports: RecordTransitionSequencer.Ports,
) {
    data class Outcome(
        val ok: Boolean,
        val blocked: Boolean,
        val switched: Boolean,
        val error: String?,
        val hint: String?,
        val steps: List<String>,
        val sent3001: Int,
        val sent1001: Int,
        val sent1003: Int,
        val rtspRestarts: Int,
        val lastStatus: String?,
    )

    suspend fun capture(
        photoModePar: String,
        autoEnabled: Boolean,
        recording: Boolean,
        transitioning: Boolean,
        supported: Set<Int>?,
        timeoutMs: Int,
        dutch: Boolean = true,
    ): Outcome {
        val steps = mutableListOf<String>()
        var sent3001 = 0
        var sent1001 = 0
        var sent1003 = 0
        var rtspRestarts = 0
        var switched = false
        val photoPar = PhotoModeSwitch.sanitizePhotoPar(photoModePar)
        val moviePar = PhotoModeSwitch.moviePar(photoPar)
        val photoTimeout = PhotoCapture.timeoutMs(timeoutMs)

        fun mark(step: String, detail: String = "") {
            steps += step
            ports.log(step, detail)
            nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "info", "PHOTO $step $detail")
        }

        if (recording || transitioning) {
            mark("BLOCKED", "recording=$recording transitioning=$transitioning")
            return Outcome(
                ok = false,
                blocked = true,
                switched = false,
                error = CameraCommandGuard.blockedMessage(NovatekCommands.TAKE_PHOTO, dutch),
                hint = CameraCommandGuard.blockedMessage(NovatekCommands.TAKE_PHOTO, dutch),
                steps = steps,
                sent3001 = 0,
                sent1001 = 0,
                sent1003 = 0,
                rtspRestarts = 0,
                lastStatus = null,
            )
        }

        val first = ports.httpGet(NovatekCommands.TAKE_PHOTO, null, photoTimeout)
        sent1001 += 1
        val firstStatus = PhotoModeSwitch.statusOf(first, NovatekCommands.TAKE_PHOTO)
        val firstMessage = PhotoCapture.resultMessage(NovatekCommands.TAKE_PHOTO, first, firstStatus, dutch)
        mark("CMD_1001", "HTTP ${first.code ?: "—"} Status=${firstStatus ?: "—"}")
        if (PhotoCapture.succeeded(first, firstStatus)) {
            return Outcome(
                ok = true,
                blocked = false,
                switched = false,
                error = null,
                hint = firstMessage,
                steps = steps,
                sent3001 = 0,
                sent1001 = sent1001,
                sent1003 = 0,
                rtspRestarts = 0,
                lastStatus = firstStatus,
            )
        }

        if (!PhotoModeSwitch.canAutoSwitch(autoEnabled, recording, transitioning, supported, firstStatus)) {
            val named = NovatekStatusNames.photoHint(firstStatus, dutch)
            val error = listOfNotNull(firstMessage, named).distinct().joinToString(" ")
            return Outcome(
                ok = false,
                blocked = false,
                switched = false,
                error = error,
                hint = error,
                steps = steps,
                sent3001 = 0,
                sent1001 = sent1001,
                sent1003 = 0,
                rtspRestarts = 0,
                lastStatus = firstStatus,
            )
        }

        ports.pausePolls()
        mark("PAUSE_POLLS")
        var retryStatus: String? = firstStatus
        var retryMessage = firstMessage
        var retryOk = false
        try {
            ports.stopRtsp()
            mark("RTSP_STOP")
            ports.delayMs(RecordTransitionSequencer.RTSP_SETTLE_MS)
            mark("HINT", PhotoModeSwitch.switchingHint(dutch))
            val modePhoto = ports.httpGet(NovatekCommands.MODE_CHANGE, photoPar, photoTimeout)
            sent3001 += 1
            switched = true
            val modePhotoStatus = PhotoModeSwitch.statusOf(modePhoto, NovatekCommands.MODE_CHANGE)
            mark("CMD_3001_PHOTO", "par=$photoPar Status=${modePhotoStatus ?: "—"}")
            ports.delayMs(PhotoModeSwitch.SETTLE_MS)
            mark("SETTLE_PHOTO")
            val free = ports.httpGet(NovatekCommands.FREE_PIC_NUM, null, timeoutMs.coerceAtLeast(2_000))
            sent1003 += 1
            val freeValue = PhotoModeSwitch.valueOf(free, NovatekCommands.FREE_PIC_NUM)
            mark("CMD_1003", "Value=${freeValue ?: "—"} Status=${PhotoModeSwitch.statusOf(free, NovatekCommands.FREE_PIC_NUM) ?: "—"}")
            val retry = ports.httpGet(NovatekCommands.TAKE_PHOTO, null, photoTimeout)
            sent1001 += 1
            retryStatus = PhotoModeSwitch.statusOf(retry, NovatekCommands.TAKE_PHOTO)
            retryOk = PhotoCapture.succeeded(retry, retryStatus)
            retryMessage = PhotoCapture.resultMessage(NovatekCommands.TAKE_PHOTO, retry, retryStatus, dutch)
            mark("CMD_1001_RETRY", "HTTP ${retry.code ?: "—"} Status=${retryStatus ?: "—"}")
        } catch (t: Throwable) {
            mark("ERROR", t.message ?: t.javaClass.simpleName)
            retryOk = false
            retryMessage = t.message ?: t.javaClass.simpleName
        } finally {
            runCatching {
                val modeMovie = ports.httpGet(NovatekCommands.MODE_CHANGE, moviePar, photoTimeout)
                sent3001 += 1
                val modeMovieStatus = PhotoModeSwitch.statusOf(modeMovie, NovatekCommands.MODE_CHANGE)
                mark("CMD_3001_MOVIE", "par=$moviePar Status=${modeMovieStatus ?: "—"}")
                ports.delayMs(PhotoModeSwitch.SETTLE_MS)
                mark("SETTLE_MOVIE")
            }
            runCatching {
                ports.startRtspOnce()
                rtspRestarts += 1
                mark("RTSP_RESTORE")
                ports.waitRtspLive(RecordTransitionSequencer.RTSP_LIVE_WAIT_MS)
            }
            ports.resumePolls()
            mark("RESUME_POLLS")
        }

        val error = when {
            retryOk -> null
            retryStatus == "-5" -> PhotoModeSwitch.stillFileError(photoPar, dutch)
            else -> retryMessage
        }
        return Outcome(
            ok = retryOk,
            blocked = false,
            switched = switched,
            error = error,
            hint = if (retryOk) retryMessage else error,
            steps = steps,
            sent3001 = sent3001,
            sent1001 = sent1001,
            sent1003 = sent1003,
            rtspRestarts = rtspRestarts,
            lastStatus = retryStatus,
        )
    }
}
