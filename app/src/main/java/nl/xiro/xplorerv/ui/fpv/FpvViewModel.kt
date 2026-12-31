package nl.xiro.xplorerv.ui.fpv

import android.app.Application
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.util.UnstableApi
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.net.BitrateVerify
import nl.xiro.xplorerv.net.CameraExtraFormat
import nl.xiro.xplorerv.net.CameraWriteLog
import nl.xiro.xplorerv.net.MovieResolutionVerify
import nl.xiro.xplorerv.net.RecordCapacity
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekInterpreter
import nl.xiro.xplorerv.net.NovatekUrlBuilder
import nl.xiro.xplorerv.net.NovatekXmlParser
import nl.xiro.xplorerv.net.RtspHandshake
import nl.xiro.xplorerv.telemetry.ConfirmedCaptureTargets
import nl.xiro.xplorerv.telemetry.EndpointStats
import nl.xiro.xplorerv.telemetry.GpsRedactor
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.time.Clocks
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FpvUiState(
    val lastCommand: String? = null,
    val lastResponse: String? = null,
    val recordingGuess: Boolean = false,
    val heartbeatNote: String? = null,
    val heartbeatOk: Boolean? = null,
    val heartbeatLatencyMs: Long? = null,
    val recordingSeconds: Long? = null,
    val freeSdBytes: Long? = null,
    val remainingPhotos: Long? = null,
    val camReg: Int? = null,
    val firmware: String? = null,
    val statusChips: List<String> = emptyList(),
    val modeRaw: String? = null,
    val clockWarning: Boolean = false,
    val rtspDate: String? = null,
    val rtspLatencyMs: Long? = null,
    val pollNote: String? = null,
    val captureListening: Boolean = false,
    val captureEndpoints: List<EndpointStats> = emptyList(),
    val captureBytesSent: Int = 0,
    val udp6800: Udp6800LiveSnapshot = Udp6800LiveSnapshot(),
    val gpsFixSafe: Boolean = false,
    val gpsSpeedLabel: String = nl.xiro.xplorerv.telemetry.GpsSpeedCalculator.UNKNOWN,
    val supportedCommands: Set<Int>? = null,
    val lastXmlError: String? = null,
    val streamRefreshTick: Int = 0,
    val batteryAlert: String? = null,
    val resolutionVerifyNote: String? = null,
    val bitrateVerifyNote: String? = null,
    val extraVerifyNote: String? = null,
    val maxRecordSeconds: Long? = null,
    val capacityNote: String? = null,
    val movieBitrateKb: String? = null,
    val liveBitrateKb: String? = null,
    val isRecordTransitioning: Boolean = false,
    val recordHint: String? = null,
    val photoHint: String? = null,
    val streamHint: String? = null,
    val flyTabVisible: Boolean = true,
    val activityStarted: Boolean = true,
    val hitBoxPaused: Boolean = false,
    val streamBannerLevel: String = "NONE",
    val streamBannerText: String? = null,
)

@OptIn(UnstableApi::class)
class FpvViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XiroApp
    private val _state = MutableStateFlow(FpvUiState())
    val state: StateFlow<FpvUiState> = _state.asStateFlow()
    private var capturePoll: Job? = null
    private val recordBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private val streamBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private val photoBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var sdpProbed = false
    @Volatile private var lastRecordTransitionAtMs = 0L
    @Volatile private var lastRecordStartAtMs = 0L
    @Volatile private var quietUntilMs = 0L
    @Volatile private var rtspHeldForDownload = false
    private var rtspWatchStarted = false
    private val streamAlerts = nl.xiro.xplorerv.telemetry.StreamAlertMachine()
    private var flyWifiHeld = false
    @Volatile private var cachedSettings: AppSettings? = null
    @Volatile private var lastNetworkEpoch = -1L
    @Volatile private var pendingStreamChange: PendingStreamChange? = null
    val rtspUi = app.rtspSession.ui

    private data class PendingStreamChange(
        val settings: AppSettings,
        val liveSizePar: String?,
        val liveBitrateKbps: String?,
        val persistId: String?,
        val fallbackLiveSizePar: String?,
    )

    private fun retryPendingStreamChange() {
        val pending = pendingStreamChange ?: return
        if (!app.networkManager.droneTrafficAllowed()) return
        pendingStreamChange = null
        changeStream(
            pending.settings,
            pending.liveSizePar,
            pending.liveBitrateKbps,
            pending.persistId,
            pending.fallbackLiveSizePar,
        )
    }

    init {
        app.flyWifiLockSync = { syncFlyWifiLock() }
        viewModelScope.launch {
            app.settingsRepository.settings.collect {
                cachedSettings = it
                syncFlyWifiLock()
            }
        }
        viewModelScope.launch {
            app.networkManager.snapshot.collect {
                syncFlyWifiLock()
                if (app.networkManager.droneTrafficAllowed()) {
                    syncRtsp()
                    retryPendingStreamChange()
                }
            }
        }
        app.rtspSession.onProvenTransport = { transport ->
            val fingerprint = app.networkManager.currentFingerprint()
            viewModelScope.launch {
                app.settingsRepository.rememberProvenTransport(fingerprint, transport)
                app.rtspSession.updateProvenTransport(transport)
            }
        }
    }

    companion object {
        private val EXTRA_REPOLL_CMDS = setOf(
            NovatekCommands.DIGITAL_ZOOM,
            NovatekCommands.ANTI_FLICKER,
            NovatekCommands.ISO,
            NovatekCommands.WHITE_BALANCE,
            NovatekCommands.SHARPNESS,
            NovatekCommands.METERING,
            NovatekCommands.BURST,
            NovatekCommands.PHOTO_FORMAT,
            NovatekCommands.MOVIE_HDR,
            NovatekCommands.MOVIE_EV,
        )
    }

    fun send(settings: AppSettings, cmd: Int, par: String? = null, str: String? = null, label: String) {
        if (nl.xiro.xplorerv.net.CameraCommandGuard.forbiddenWifiCredential(cmd)) {
            val message = nl.xiro.xplorerv.net.CameraCommandGuard.wifiCredentialBlockedMessage()
            _state.value = _state.value.copy(lastXmlError = message, lastCommand = label, lastResponse = message)
            return
        }
        if (cmd == NovatekCommands.START_MOVIE) {
            toggleRecord(settings, start = par != "0")
            return
        }
        if (cmd == NovatekCommands.LIVE_SIZE || cmd == NovatekCommands.LIVE_BITRATE) {
            changeStream(settings, liveSizePar = if (cmd == NovatekCommands.LIVE_SIZE) par else null, liveBitrateKbps = if (cmd == NovatekCommands.LIVE_BITRATE) str else null)
            return
        }
        if (nl.xiro.xplorerv.net.CameraCommandGuard.blocked(cmd, _state.value.recordingGuess, _state.value.isRecordTransitioning)) {
            val message = nl.xiro.xplorerv.net.CameraCommandGuard.blockedMessage(cmd)
            _state.value = _state.value.copy(lastXmlError = message, lastCommand = label, lastResponse = message)
            return
        }
        viewModelScope.launch {
            val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd, par, str)
            var before2009: nl.xiro.xplorerv.net.HttpProbeResult? = null
            var previousBitrate: String? = null
            if (cmd == NovatekCommands.MOVIE_BITRATE_2013 && !str.isNullOrBlank()) {
                before2009 = queryCommand(settings, NovatekCommands.MOVIE_MAX_RECORD_TIME)
                previousBitrate = readBitrate(queryCommand(settings, NovatekCommands.MOVIE_BITRATE_2013))
            }
            val timeoutMs = if (cmd == NovatekCommands.TAKE_PHOTO || cmd == NovatekCommands.PHOTO_IN_MOVIE) {
                nl.xiro.xplorerv.net.PhotoCapture.timeoutMs(settings.requestTimeoutMs)
            } else {
                settings.requestTimeoutMs
            }
            val result = withContext(Dispatchers.IO) {
                app.httpClient.get(url, timeoutMs)
            }
            val parsed = result.body?.let { NovatekXmlParser.parse(it) }
            val status = parsed?.commands?.firstOrNull { it.cmd == cmd.toString() }?.status
                ?: parsed?.commands?.firstOrNull()?.status
            val rejected = status?.toIntOrNull()?.let { it < 0 } == true
            val summary = buildString {
                appendLine(url)
                if (result.code != null) appendLine("HTTP ${result.code} in ${result.latencyMs} ms")
                if (result.error != null) appendLine(result.error)
                parsed?.commands?.forEach {
                    appendLine("Cmd=${it.cmd} Status=${it.status} String=${it.stringValue ?: "-"}")
                }
                if (!result.body.isNullOrBlank()) append(result.body.take(1500))
            }.trim()
            if (result.error != null) {
                nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "drop", "cmd=$cmd ${result.error}")
            } else if (rejected) {
                nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                    "http",
                    "drop",
                    "cmd=$cmd HTTP ${result.code ?: "—"} Status=$status",
                )
            }
            val recording = _state.value.recordingGuess
            val photoCmd = cmd == NovatekCommands.TAKE_PHOTO || cmd == NovatekCommands.PHOTO_IN_MOVIE
            if (photoCmd) {
                quietUntilMs = Clocks.elapsedRealtime() + nl.xiro.xplorerv.net.CameraPollPolicy.QUIET_AFTER_WRITE_MS
            }
            val photoMessage = if (photoCmd) {
                nl.xiro.xplorerv.net.PhotoCapture.resultMessage(cmd, result, status)
            } else {
                null
            }
            if (photoCmd && photoMessage != null) {
                nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                    "http",
                    if (nl.xiro.xplorerv.net.PhotoCapture.succeeded(result, status)) "info" else "drop",
                    photoMessage,
                )
            }
            val xmlError = when {
                photoCmd && photoMessage != null && !nl.xiro.xplorerv.net.PhotoCapture.succeeded(result, status) -> photoMessage
                result.error != null -> result.error
                rejected -> UiCopy.t(
                    "Camera gaf Status=$status voor cmd=$cmd. Geen succes aangenomen.\n${result.body ?: ""}",
                    "Camera returned Status=$status for cmd=$cmd. Success is not assumed.\n${result.body ?: ""}",
                )
                else -> null
            }
            var verifyNote = _state.value.resolutionVerifyNote
            if ((cmd == NovatekCommands.MOVIE_SIZE || cmd == NovatekCommands.LIVE_SIZE) && !par.isNullOrBlank()) {
                verifyNote = verifyResolution(settings, cmd, par, result)
                applyStatus(settings)
            }
            var bitrateNote = _state.value.bitrateVerifyNote
            if (cmd == NovatekCommands.MOVIE_BITRATE_2013 && !str.isNullOrBlank()) {
                bitrateNote = verifyBitrate(settings, str, result, before2009, previousBitrate)
                CameraWriteLog.record(cmd, str, bitrateNote)
            }
            if ((cmd == NovatekCommands.MOVIE_SIZE || cmd == NovatekCommands.LIVE_SIZE) && !par.isNullOrBlank()) {
                CameraWriteLog.record(cmd, par, verifyNote ?: "")
            }
            if (cmd == NovatekCommands.LIVE_BITRATE && !str.isNullOrBlank()) {
                CameraWriteLog.record(cmd, str, "Status=${status ?: "—"}")
            }
            var extraNote = _state.value.extraVerifyNote
            if (cmd in EXTRA_REPOLL_CMDS && !par.isNullOrBlank()) {
                extraNote = verifyResolution(settings, cmd, par, result)
                applyStatus(settings)
                CameraWriteLog.record(cmd, par, extraNote)
            }
            if (cmd == NovatekCommands.PHOTO_IN_MOVIE) {
                extraNote = CameraExtraFormat.photoInMovie(status)
                CameraWriteLog.record(cmd, par ?: "", extraNote)
            }
            if (nl.xiro.xplorerv.net.PhotoCapture.shouldFallbackTo2017(
                    attemptedCmd = cmd,
                    recording = recording,
                    supported = _state.value.supportedCommands,
                    failed = photoCmd && !nl.xiro.xplorerv.net.PhotoCapture.succeeded(result, status),
                )
            ) {
                val fallbackUrl = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.PHOTO_IN_MOVIE)
                val fallback = withContext(Dispatchers.IO) {
                    app.httpClient.get(fallbackUrl, timeoutMs)
                }
                val fallbackParsed = fallback.body?.let { NovatekXmlParser.parse(it) }
                val fallbackStatus = fallbackParsed?.commands?.firstOrNull { it.cmd == "2017" }?.status
                    ?: fallbackParsed?.commands?.firstOrNull()?.status
                val fallbackMessage = nl.xiro.xplorerv.net.PhotoCapture.resultMessage(
                    NovatekCommands.PHOTO_IN_MOVIE,
                    fallback,
                    fallbackStatus,
                )
                nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                    "http",
                    if (nl.xiro.xplorerv.net.PhotoCapture.succeeded(fallback, fallbackStatus)) "info" else "drop",
                    "cmd=1001 mislukt; fallback $fallbackMessage",
                )
                _state.value = _state.value.copy(
                    lastCommand = label,
                    lastResponse = summary + "\n" + fallbackMessage,
                    lastXmlError = if (nl.xiro.xplorerv.net.PhotoCapture.succeeded(fallback, fallbackStatus)) null else fallbackMessage,
                    photoHint = fallbackMessage,
                )
                return@launch
            }
            val recAfter = queryCommand(settings, NovatekCommands.MOVIE_MAX_RECORD_TIME)
            val seconds = readSeconds(recAfter) ?: _state.value.maxRecordSeconds
            _state.value = _state.value.copy(
                lastCommand = label,
                lastResponse = summary,
                recordingGuess = recording,
                lastXmlError = xmlError,
                photoHint = photoMessage ?: _state.value.photoHint,
                streamRefreshTick = if (
                    (cmd == NovatekCommands.LIVE_SIZE || cmd == NovatekCommands.LIVE_BITRATE) &&
                    result.error == null && !rejected
                ) {
                    _state.value.streamRefreshTick + 1
                } else {
                    _state.value.streamRefreshTick
                },
                resolutionVerifyNote = verifyNote,
                bitrateVerifyNote = bitrateNote,
                extraVerifyNote = extraNote,
                maxRecordSeconds = seconds,
                capacityNote = RecordCapacity.cardNote(seconds, _state.value.freeSdBytes, str ?: previousBitrate),
            )
        }
    }

    private suspend fun verifyResolution(
        settings: AppSettings,
        cmd: Int,
        requestedPar: String,
        writeResult: nl.xiro.xplorerv.net.HttpProbeResult,
    ): String {
        val writeParsed = writeResult.body?.let { NovatekXmlParser.parse(it) }
        val writeStatus = writeParsed?.let { MovieResolutionVerify.writeStatus(it, cmd) }
        val url3014 = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.CURRENT_STATUS)
        val status3014 = withContext(Dispatchers.IO) {
            app.httpClient.get(url3014, settings.requestTimeoutMs)
        }
        val parsed3014 = NovatekXmlParser.parse(status3014.body)
        val actual = if (status3014.error == null) MovieResolutionVerify.cmdValue(parsed3014, cmd) else null
        val supported = _state.value.supportedCommands
        val query2009 = cmd == NovatekCommands.MOVIE_SIZE &&
            (supported == null || NovatekCommands.MOVIE_MAX_RECORD_TIME in supported)
        var error2009: String? = null
        var actual2009: String? = null
        if (query2009) {
            val url2009 = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.MOVIE_MAX_RECORD_TIME)
            val result2009 = withContext(Dispatchers.IO) {
                app.httpClient.get(url2009, settings.requestTimeoutMs)
            }
            error2009 = result2009.error
            if (result2009.error == null) {
                actual2009 = MovieResolutionVerify.cmdValuePreferValue(
                    NovatekXmlParser.parse(result2009.body),
                    NovatekCommands.MOVIE_MAX_RECORD_TIME,
                )
            }
        }
        return MovieResolutionVerify.note(
            cmd = cmd,
            requestedPar = requestedPar,
            writeError = writeResult.error,
            writeStatus = writeStatus,
            status3014Error = status3014.error,
            actualFrom3014 = actual,
            queried2009 = query2009,
            error2009 = error2009,
            actual2009 = actual2009,
        )
    }

    private suspend fun queryCommand(
        settings: AppSettings,
        cmd: Int,
    ): nl.xiro.xplorerv.net.HttpProbeResult {
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd)
        return withContext(Dispatchers.IO) {
            app.httpClient.get(url, settings.requestTimeoutMs)
        }
    }

    private fun readBitrate(
        result: nl.xiro.xplorerv.net.HttpProbeResult,
        cmd: Int = NovatekCommands.MOVIE_BITRATE_2013,
    ): String? {
        return nl.xiro.xplorerv.net.BitrateReadback.kbPerSec(result, cmd)
    }

    private fun readSeconds(result: nl.xiro.xplorerv.net.HttpProbeResult?): Long? {
        if (result == null || result.error != null) return null
        return BitrateVerify.parseSeconds(
            MovieResolutionVerify.cmdValuePreferValue(
                NovatekXmlParser.parse(result.body),
                NovatekCommands.MOVIE_MAX_RECORD_TIME,
            ),
        )
    }

    private suspend fun verifyBitrate(
        settings: AppSettings,
        requested: String,
        writeResult: nl.xiro.xplorerv.net.HttpProbeResult,
        before2009: nl.xiro.xplorerv.net.HttpProbeResult?,
        previousBitrate: String?,
    ): String {
        val after2009 = queryCommand(settings, NovatekCommands.MOVIE_MAX_RECORD_TIME)
        val after2013 = queryCommand(settings, NovatekCommands.MOVIE_BITRATE_2013)
        val writeParsed = writeResult.body?.let { NovatekXmlParser.parse(it) }
        val delta = BitrateVerify.delta(
            beforeSeconds = readSeconds(before2009),
            afterSeconds = readSeconds(after2009),
            requestedKbPerSec = requested,
            previousKbPerSec = previousBitrate,
        )
        return BitrateVerify.note(
            requestedKbPerSec = requested,
            writeError = writeResult.error,
            writeStatus = writeParsed?.let { MovieResolutionVerify.writeStatus(it, NovatekCommands.MOVIE_BITRATE_2013) },
            previousKbPerSec = previousBitrate,
            reportedKbPerSec = readBitrate(after2013),
            beforeError = before2009?.error,
            afterError = after2009.error,
            delta = delta,
        )
    }

    fun setRecordingGuessForTest(recording: Boolean) {
        _state.value = _state.value.copy(recordingGuess = recording)
    }

    fun discoverCapabilities(settings: AppSettings) {
        viewModelScope.launch {
            val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.QUERY_COMMANDS)
            val result = withContext(Dispatchers.IO) {
                app.httpClient.get(url, settings.requestTimeoutMs)
            }
            val parsed = result.body?.let { NovatekXmlParser.parse(it) }
            val ids = parsed?.let { NovatekInterpreter.supportedCommandIds(it) }?.toSet()
            _state.value = _state.value.copy(supportedCommands = ids)
        }
    }

    fun heartbeat(settings: AppSettings) {
        if (pollsBlocked()) return
        viewModelScope.launch {
            applyHeartbeat(settings)
        }
    }

    suspend fun pollHud(settings: AppSettings): Boolean {
        if (pollsBlocked()) return true
        if (Clocks.elapsedRealtime() < quietUntilMs) return true
        var anyTimeout = false
        anyTimeout = applyNumeric(settings, NovatekCommands.DISK_FREE) { reading ->
            _state.value = _state.value.copy(freeSdBytes = reading.numericValue)
        } || anyTimeout
        anyTimeout = applyNumeric(settings, NovatekCommands.MOVIE_MAX_RECORD_TIME) { reading ->
            val seconds = reading.numericValue
            _state.value = _state.value.copy(
                maxRecordSeconds = seconds,
                capacityNote = RecordCapacity.cardNote(seconds, _state.value.freeSdBytes, null),
            )
        } || anyTimeout
        anyTimeout = applyNumeric(settings, NovatekCommands.FREE_PIC_NUM) { reading ->
            _state.value = _state.value.copy(remainingPhotos = reading.numericValue)
        } || anyTimeout
        anyTimeout = applyNumeric(settings, NovatekCommands.CAMERA_BATTERY) { reading ->
            _state.value = _state.value.copy(camReg = reading.numericValue?.toInt())
        } || anyTimeout
        anyTimeout = applyStatus(settings) || anyTimeout
        val bitrate = queryCommand(settings, NovatekCommands.MOVIE_BITRATE_2013)
        val movieKb = readBitrate(bitrate, NovatekCommands.MOVIE_BITRATE_2013)
        if (movieKb != null) {
            _state.value = _state.value.copy(
                movieBitrateKb = movieKb,
                capacityNote = RecordCapacity.cardNote(
                    _state.value.maxRecordSeconds,
                    _state.value.freeSdBytes,
                    movieKb,
                ),
            )
        }
        val live = queryCommand(settings, NovatekCommands.LIVE_BITRATE)
        val liveKb = readBitrate(live, NovatekCommands.LIVE_BITRATE)
        if (liveKb != null) {
            _state.value = _state.value.copy(liveBitrateKb = liveKb)
        }
        if (_state.value.recordingGuess &&
            Clocks.elapsedRealtime() - lastRecordStartAtMs >= nl.xiro.xplorerv.net.CameraPollPolicy.RECORDING_TIME_GRACE_MS
        ) {
            anyTimeout = applyNumeric(settings, NovatekCommands.RECORDING_TIME) { reading ->
                _state.value = _state.value.copy(recordingSeconds = reading.numericValue)
            } || anyTimeout
        }
        if (_state.value.firmware == null) {
            fetchFirmware(settings)
        }
        if (_state.value.supportedCommands == null) {
            discoverCapabilities(settings)
        }
        _state.value = _state.value.copy(
            pollNote = if (anyTimeout) {
                UiCopy.t("Live-data: time-out, volgende ronde trager.", "Live data: timeout, next round slower.")
            } else {
                null
            },
        )
        return !anyTimeout
    }

    fun probeClock(settings: AppSettings) {
        viewModelScope.launch {
            if (nl.xiro.xplorerv.net.DiagnosticRtspPolicy.shouldSkipProbe(
                    fpvActive = app.rtspSession.ui.value.running,
                    recording = _state.value.recordingGuess || app.recordingActive.get(),
                    recordTransitioning = _state.value.isRecordTransitioning,
                )
            ) {
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                RtspHandshake.probe(
                    app.networkManager,
                    settings.rtspUrl,
                    nl.xiro.xplorerv.net.DiagnosticRtspPolicy.DIAGNOSTIC_TIMEOUT_MS,
                )
            }
            val date = result.options?.headers?.entries
                ?.firstOrNull { it.key.equals("Date", ignoreCase = true) }?.value
                ?: result.describe?.headers?.entries
                    ?.firstOrNull { it.key.equals("Date", ignoreCase = true) }?.value
            val warning = FpvHudFormat.clockUnsynced(date) ||
                FpvHudFormat.clockUnsynced(result.log)
            _state.value = _state.value.copy(
                rtspDate = date,
                rtspLatencyMs = result.optionsLatencyMs.takeIf { result.responded },
                clockWarning = warning || _state.value.clockWarning,
            )
        }
    }

    fun syncDateTime(settings: AppSettings) {
        if (_state.value.recordingGuess || _state.value.isRecordTransitioning) {
            val message = nl.xiro.xplorerv.net.CameraCommandGuard.blockedMessage(NovatekCommands.SET_DATE)
            _state.value = _state.value.copy(lastXmlError = message)
            return
        }
        viewModelScope.launch {
            val sync = withContext(Dispatchers.IO) {
                nl.xiro.xplorerv.net.CameraTimeSync.sync(app.httpClient, settings)
            }
            nl.xiro.xplorerv.net.TimeSyncLog.last = sync
            _state.value = _state.value.copy(
                lastCommand = UiCopy.t("Tijd sync cmd=3005/3006", "Time sync cmd=3005/3006"),
                lastResponse = sync.message + "\n" + (sync.dateXml ?: "") + "\n" + (sync.timeXml ?: ""),
            )
            probeClock(settings)
        }
    }

    fun toggleCapture(settings: AppSettings) {
        val listener = app.telemetryListener
        if (listener.isRunning()) {
            listener.stop()
            capturePoll?.cancel()
            publishCapture(listening = false)
            return
        }
        viewModelScope.launch(Dispatchers.IO) { app.networkManager.refresh() }
        if (!app.udp6800Listener.isRunning()) {
            app.udp6800Listener.start()
        }
        listener.start(ConfirmedCaptureTargets.tcp(settings).filter { it.port in listOf(6666, 6662, 6660) }, emptyList())
        publishCapture(listening = true)
        capturePoll?.cancel()
        capturePoll = viewModelScope.launch {
            while (isActive && listener.isRunning()) {
                publishCapture(listening = true)
                delay(400)
            }
            publishCapture(listening = listener.isRunning())
        }
    }

    fun exportCapture(gpsRedacted: Boolean = true): String {
        val tcp = app.telemetryListener.jsonlText()
        val udp = app.udp6800Listener.snapshot().jsonl
        val combined = listOf(tcp, udp).filter { it.isNotBlank() }.joinToString("\n")
        val links = nl.xiro.xplorerv.telemetry.LinkEventLog.render()
        if (combined.isBlank()) return links
        val body = if (gpsRedacted) GpsRedactor.redactCaptureJsonl(combined) else combined
        return body + "\n\n" + links
    }

    fun refreshCapture() {
        publishCapture(app.telemetryListener.isRunning())
        evaluateBatteryAlerts()
    }

    private fun evaluateBatteryAlerts() {
        val live = _state.value.udp6800
        val events = app.batteryAlerts.onSample(
            pct = live.lastFrame?.candidateBatteryPct,
            stale = live.stale,
            listening = live.listening && !live.paused,
        )
        if (events.isEmpty()) return
        viewModelScope.launch {
            val settings = app.settingsRepository.settings.first()
            if (!settings.batteryVibrateEnabled && !settings.batterySoundEnabled) return@launch
            events.forEach { event ->
                app.batteryAlertPlayer.play(settings.batteryVibrateEnabled, settings.batterySoundEnabled)
                _state.value = _state.value.copy(batteryAlert = event.label)
            }
        }
    }

    fun startUdp6800() {
        viewModelScope.launch(Dispatchers.IO) { app.networkManager.refresh() }
        app.udp6800Listener.start()
        publishCapture(app.telemetryListener.isRunning())
    }

    fun toggleUdp6800() {
        val live = app.udp6800Listener
        if (live.isRunning()) live.pause() else live.resume()
        publishCapture(app.telemetryListener.isRunning())
    }

    fun stopUdp6800() {
        app.udp6800Listener.stop()
        publishCapture(app.telemetryListener.isRunning())
        app.flightSafety.finishSession()
    }

    fun onFlightSafetyTick(
        settings: AppSettings,
        playerState: String,
        playerError: String?,
        wasLive: Boolean,
        reconnectAttempt: Int,
        rssiDbm: Int?,
        adaptiveSteppedDown: Boolean,
    ) {
        app.flightSafety.onTick(
            settings = settings,
            state = _state.value,
            playerState = playerState,
            playerError = playerError,
            wasLive = wasLive,
            reconnectAttempt = reconnectAttempt,
            rssiDbm = rssiDbm,
            adaptiveSteppedDown = adaptiveSteppedDown,
        )
        _state.value = _state.value.copy(
            gpsSpeedLabel = app.flightSafety.speedLabel(_state.value.gpsFixSafe),
        )
    }

    private fun publishCapture(listening: Boolean) {
        val udp = app.udp6800Listener.snapshot()
        _state.value = _state.value.copy(
            captureListening = listening,
            captureEndpoints = app.telemetryListener.snapshot(),
            captureBytesSent = app.telemetryListener.applicationBytesSent.get(),
            udp6800 = udp,
            gpsFixSafe = app.gpsFixSafety.evaluate(udp),
        )
    }

    private suspend fun applyHeartbeat(settings: AppSettings): Boolean {
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.HEARTBEAT)
        val timeout = settings.requestTimeoutMs.coerceAtMost(1500)
        val result = withContext(Dispatchers.IO) {
            app.httpClient.get(url, timeout)
        }
        val parsed = result.body?.let { NovatekXmlParser.parse(it) }
        val status = parsed?.commands?.firstOrNull()?.status
        val ok = result.error == null && result.code != null && (status == null || status.toIntOrNull() == null || status.toInt() >= 0)
        if (result.error != null) {
            nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "drop", "heartbeat cmd=3016 ${result.error}")
        } else if (_state.value.heartbeatOk == false) {
            nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                "http",
                "reconnect",
                UiCopy.t("heartbeat cmd=3016 weer OK", "heartbeat cmd=3016 OK again"),
            )
        }
        val note = when {
            result.error != null -> UiCopy.t("Heartbeat mislukt: ${result.error}", "Heartbeat failed: ${result.error}")
            status != null && status.toIntOrNull() != null && status.toInt() < 0 ->
                UiCopy.t(
                    "Heartbeat geweigerd (Status=$status). Camera ondersteunt cmd=3016 mogelijk niet.",
                    "Heartbeat rejected (Status=$status). The camera may not support cmd=3016.",
                )
            result.code != null -> "Heartbeat HTTP ${result.code}, Status=${status ?: UiCopy.t("onbekend", "unknown")}, ${result.latencyMs} ms"
            else -> UiCopy.t("Heartbeat gaf geen response.", "Heartbeat returned no response.")
        }
        _state.value = _state.value.copy(
            heartbeatNote = note,
            heartbeatOk = if (result.error != null) false else ok,
            heartbeatLatencyMs = result.latencyMs,
        )
        return result.error != null
    }

    suspend fun applyAdaptiveLive(
        settings: AppSettings,
        action: nl.xiro.xplorerv.net.AdaptiveAction,
    ): Boolean {
        if (_state.value.recordingGuess || _state.value.isRecordTransitioning) return false
        if (Clocks.elapsedRealtime() - lastRecordTransitionAtMs < nl.xiro.xplorerv.net.CameraPollPolicy.ADAPTIVE_COOLDOWN_AFTER_RECORD_MS &&
            lastRecordTransitionAtMs > 0L
        ) {
            return false
        }
        val liveSizePar: String?
        val liveBitrateKbps: String?
        val fallback: String?
        when (action) {
            is nl.xiro.xplorerv.net.AdaptiveAction.SetBitrate -> {
                liveSizePar = null
                liveBitrateKbps = action.kbps
                fallback = null
            }
            is nl.xiro.xplorerv.net.AdaptiveAction.SetResolution -> {
                liveSizePar = action.par
                liveBitrateKbps = null
                fallback = if (action.par == "2") "0" else null
            }
        }
        val outcome = nl.xiro.xplorerv.net.StreamChangeSequencer(sessionPorts(settings)).apply(
            liveSizePar = liveSizePar,
            liveBitrateKbps = liveBitrateKbps,
            recording = _state.value.recordingGuess,
            transitioning = _state.value.isRecordTransitioning,
            dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
            fallbackLiveSizePar = fallback,
        )
        sdpProbed = false
        if (outcome.ok && !liveBitrateKbps.isNullOrBlank()) {
            _state.value = _state.value.copy(liveBitrateKb = liveBitrateKbps)
        }
        if (!outcome.ok && outcome.error?.contains("not confirmed") == true) {
            pendingStreamChange = PendingStreamChange(settings, liveSizePar, liveBitrateKbps, null, fallback)
        }
        return outcome.ok
    }

    private suspend fun applyNumeric(
        settings: AppSettings,
        cmd: Int,
        apply: (nl.xiro.xplorerv.net.NovatekNumericReading) -> Unit,
    ): Boolean {
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd)
        val result = withContext(Dispatchers.IO) {
            app.httpClient.get(url, settings.requestTimeoutMs)
        }
        val parsed = NovatekXmlParser.parse(result.body)
        val reading = NovatekInterpreter.interpretNumeric(cmd, parsed, result.error)
        if (!reading.error) apply(reading)
        return result.error != null
    }

    private suspend fun applyStatus(settings: AppSettings): Boolean {
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.CURRENT_STATUS)
        val result = withContext(Dispatchers.IO) {
            app.httpClient.get(url, settings.requestTimeoutMs)
        }
        if (result.error != null) return true
        val parsed = NovatekXmlParser.parse(result.body)
        val chips = parsed.commands.mapNotNull { entry ->
            val cmd = entry.cmd ?: return@mapNotNull null
            val value = entry.status ?: entry.value ?: return@mapNotNull null
            "$cmd=$value"
        }
        val rec = parsed.commands.firstOrNull { it.cmd == "2016" }?.status?.toLongOrNull()
        val recording = if (_state.value.isRecordTransitioning) {
            _state.value.recordingGuess
        } else {
            nl.xiro.xplorerv.net.SdFormat.recordingFromStatus(chips, _state.value.recordingGuess)
        }
        app.recordingActive.set(recording)
        val clock = FpvHudFormat.clockUnsynced(result.body)
        _state.value = _state.value.copy(
            statusChips = chips,
            recordingGuess = recording,
            recordingSeconds = rec?.takeIf { recording },
            clockWarning = _state.value.clockWarning || clock,
        )
        return false
    }

    private suspend fun fetchFirmware(settings: AppSettings) {
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.VERSION)
        val result = withContext(Dispatchers.IO) {
            app.httpClient.get(url, settings.requestTimeoutMs)
        }
        val parsed = NovatekXmlParser.parse(result.body)
        val firmware = parsed.commands.firstOrNull { it.cmd == "3012" }?.stringValue
            ?: parsed.commands.firstOrNull()?.stringValue
        if (!firmware.isNullOrBlank()) {
            _state.value = _state.value.copy(firmware = firmware)
            viewModelScope.launch {
                val current = app.settingsRepository.settings.first()
                if (current.lastSeenCameraFirmware != firmware) {
                    app.settingsRepository.save(current.copy(lastSeenCameraFirmware = firmware))
                }
            }
        }
    }

    fun pollsBlocked(): Boolean {
        return app.cameraHttpGate.arePollsPaused ||
            app.sdDownloadActive.get() ||
            _state.value.isRecordTransitioning ||
            streamBusy.get()
    }

    fun inRecordCooldown(): Boolean {
        return lastRecordTransitionAtMs > 0L &&
            Clocks.elapsedRealtime() - lastRecordTransitionAtMs < nl.xiro.xplorerv.net.CameraPollPolicy.ADAPTIVE_COOLDOWN_AFTER_RECORD_MS
    }

    private fun droneWifiReady(): Boolean {
        val snap = app.networkManager.snapshot.value
        return app.networkManager.isConfirmed() || snap.wifiConnected
    }

    private fun syncFlyWifiLock() {
        val settings = cachedSettings ?: AppSettings.defaults()
        val want = nl.xiro.xplorerv.media.WifiLockPolicy.shouldHold(
            enabled = settings.wifiLowLatencyLock,
            activityStarted = _state.value.activityStarted,
            droneWifiReady = droneWifiReady(),
        )
        if (want) {
            if (!flyWifiHeld || !app.flightWifiLock.isHeld()) {
                runCatching { app.flightWifiLock.acquire() }
                val held = app.flightWifiLock.isHeld()
                if (held && !flyWifiHeld) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                        "wifi",
                        "info",
                        "WifiLock acquired ${nl.xiro.xplorerv.media.WifiLockPolicy.modeName(android.os.Build.VERSION.SDK_INT)}",
                    )
                } else if (!held) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                        "wifi",
                        "drop",
                        "WifiLock acquire mislukt ${app.flightWifiLock.lastError ?: "—"}",
                    )
                }
                flyWifiHeld = held
            }
        } else if (flyWifiHeld) {
            releaseFlyWifiLock(
                when {
                    !settings.wifiLowLatencyLock -> "toggle uit"
                    !_state.value.activityStarted -> "onStop"
                    else -> "drone-Wi-Fi weg"
                },
            )
        }
        app.networkManager.updateWifiLock(app.flightWifiLock.snapshot())
    }

    private fun releaseFlyWifiLock(reason: String) {
        if (!flyWifiHeld) {
            app.networkManager.updateWifiLock(app.flightWifiLock.snapshot())
            return
        }
        app.flightWifiLock.release()
        flyWifiHeld = false
        app.networkManager.updateWifiLock(app.flightWifiLock.snapshot())
        nl.xiro.xplorerv.telemetry.LinkEventLog.record("wifi", "info", "WifiLock released ($reason)")
    }

    fun setFlyTabVisible(visible: Boolean) {
        _state.value = _state.value.copy(
            flyTabVisible = visible,
            hitBoxPaused = nl.xiro.xplorerv.net.RtspRetainPolicy.shouldPauseHitBox(visible, _state.value.activityStarted),
        )
        syncRtsp()
    }

    fun setActivityStarted(started: Boolean) {
        _state.value = _state.value.copy(
            activityStarted = started,
            hitBoxPaused = nl.xiro.xplorerv.net.RtspRetainPolicy.shouldPauseHitBox(_state.value.flyTabVisible, started),
        )
        if (started) {
            syncFlyWifiLock()
            if (!app.udp6800Listener.isPaused()) {
                startUdp6800()
            }
        } else {
            runCatching { app.rtspSession.stopRelease(intentional = true) }
            stopUdp6800()
            releaseFlyWifiLock("onStop")
        }
        syncRtsp()
    }

    fun onDownloadActiveChanged(active: Boolean) {
        rtspHeldForDownload = active
        syncRtsp()
    }

    fun attachSurface(view: android.view.TextureView) {
        app.rtspSession.attach(view)
    }

    fun noteVideoFrame() {
        app.rtspSession.noteRenderedFrame()
    }

    fun detachSurface() {
        app.rtspSession.detach()
    }

    fun reconnectRtsp(settings: AppSettings) {
        viewModelScope.launch {
            app.rtspSession.stopRelease()
            delay(nl.xiro.xplorerv.telemetry.LinkHealth.backoffMs(app.rtspSession.ui.value.reconnectAttempt))
            if (shouldRunRtsp()) {
                app.rtspSession.start(settings)
            }
        }
    }

    fun startRtspWatch() {
        if (rtspWatchStarted) return
        rtspWatchStarted = true
        startStreamAlertWatch()
        viewModelScope.launch {
            while (isActive) {
                delay(500)
                try {
                    val ui = app.rtspSession.ui.value
                    if (!ui.running) continue
                    val now = Clocks.elapsedRealtime()
                    withContext(Dispatchers.IO) { app.networkManager.refresh() }
                    val epoch = app.networkManager.networkEpoch
                    if (lastNetworkEpoch >= 0L && epoch != lastNetworkEpoch && shouldRunRtsp()) {
                        sdpProbed = false
                        app.rtspSession.stopRelease()
                        app.rtspSession.start(cachedSettings ?: AppSettings.defaults())
                    }
                    lastNetworkEpoch = epoch
                    app.rtspSession.refreshMeasuredStats()
                    app.rtspSession.checkFreeze(_state.value.isRecordTransitioning)
                    maybeProbeSdp()
                    val latest = app.rtspSession.ui.value
                    val stalledReady = (latest.playerState == FpvHudFormat.PLAYER_DECODER_READY ||
                        latest.playerState == FpvHudFormat.PLAYER_LIVE) && latest.lastReadyAt > 0L &&
                        now - latest.lastReadyAt > nl.xiro.xplorerv.telemetry.LinkHealth.RTSP_STALL_MS &&
                        !latest.firstFrameRendered
                    val stalledBuffer = latest.playerState == FpvHudFormat.PLAYER_BUFFERING && latest.bufferingSince > 0L &&
                        now - latest.bufferingSince > nl.xiro.xplorerv.telemetry.LinkHealth.RTSP_BUFFER_STALL_MS
                    if (stalledReady || stalledBuffer) {
                        app.rtspSession.markStall(
                            if (stalledBuffer) "RTSP bleef bufferen > ${nl.xiro.xplorerv.telemetry.LinkHealth.RTSP_BUFFER_STALL_MS} ms"
                            else "RTSP decoder klaar zonder first frame > ${nl.xiro.xplorerv.telemetry.LinkHealth.RTSP_STALL_MS} ms",
                        )
                    }
                    if (latest.frozen && shouldRunRtsp() && !_state.value.isRecordTransitioning) {
                        if (nl.xiro.xplorerv.net.ServiceRecovery.restarts(
                                nl.xiro.xplorerv.net.RecoveryEvent.RTSP_FREEZE,
                                nl.xiro.xplorerv.net.LinkService.RTSP,
                            )
                        ) {
                            app.rtspSession.recoverFrozen(
                                "RTSP FROZEN > ${nl.xiro.xplorerv.telemetry.LinkHealth.RTSP_FREEZE_MS} ms",
                            )
                        }
                    }
                    if (app.rtspSession.shouldFallbackUdpToTcp(now) && shouldRunRtsp()) {
                        val next = if (latest.rtpTransport == "TCP") "UDP" else "TCP"
                        app.rtspSession.fallbackTransport(
                            "geen RTP/first frame op ${latest.rtpTransport} na ${nl.xiro.xplorerv.telemetry.LinkHealth.RTSP_UDP_FALLBACK_MS} ms, val terug op $next",
                        )
                    }
                    app.rtspSession.checkConnectTimeout(
                        recordTransitioning = _state.value.isRecordTransitioning,
                        shouldRun = shouldRunRtsp(),
                        now = now,
                    )
                    val failed = app.rtspSession.ui.value.playerError != null &&
                        app.rtspSession.ui.value.playerState == FpvHudFormat.PLAYER_ERROR
                    if (failed && shouldRunRtsp()) {
                        val wait = nl.xiro.xplorerv.telemetry.LinkHealth.backoffMs(app.rtspSession.ui.value.reconnectAttempt)
                        delay(wait)
                        if (shouldRunRtsp()) app.rtspSession.restartAfterError()
                    }
                } catch (t: Throwable) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                        "rtsp",
                        "drop",
                        "RTSP watch ${t.javaClass.simpleName}: ${t.message ?: "—"}",
                    )
                }
            }
        }
    }

    private fun startStreamAlertWatch() {
        viewModelScope.launch {
            while (isActive) {
                delay(200)
                try {
                    observeStreamAlerts()
                } catch (t: Throwable) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                        "rtsp",
                        "info",
                        "stream alert observe ${t.javaClass.simpleName}: ${t.message ?: "—"}",
                    )
                }
            }
        }
    }

    private fun observeStreamAlerts() {
        val settings = cachedSettings ?: AppSettings.defaults()
        val ui = app.rtspSession.ui.value
        val now = Clocks.elapsedRealtime()
        val output = nl.xiro.xplorerv.telemetry.StreamAlertObserver.observe(
            machine = streamAlerts,
            ui = ui,
            nowMs = now,
            settings = settings,
            heartbeatOk = _state.value.heartbeatOk,
            dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
            lastRenderedFrameAtMs = app.rtspSession.lastRenderedFrameAt(),
        )
        if (_state.value.streamBannerLevel != output.banner.name ||
            _state.value.streamBannerText != output.bannerText
        ) {
            _state.value = _state.value.copy(
                streamBannerLevel = output.banner.name,
                streamBannerText = output.bannerText,
            )
        }
        if (output.beep || output.vibrate) {
            app.streamAlertPlayer.play(output.beep, output.vibrate, settings.voiceVolumePct)
        }
        output.voicePhrase?.let { phrase ->
            app.voiceAlerts.speakPhrase(settings, phrase)
        }
    }

    fun syncRtsp(settings: AppSettings? = null) {
        applyRtspPolicy(settings ?: cachedSettings ?: AppSettings.defaults())
    }

    private fun applyRtspPolicy(settings: AppSettings) {
        val run = shouldRunRtsp()
        if (run) {
            viewModelScope.launch {
                val proven = app.settingsRepository.provenTransport(app.networkManager.currentFingerprint())
                app.rtspSession.updateProvenTransport(proven)
                if (!shouldRunRtsp()) return@launch
                val confirmed = nl.xiro.xplorerv.net.DroneConfirmWait.waitUntilAllowed(
                    app.networkManager,
                    nl.xiro.xplorerv.net.DroneConfirmWait.TIMEOUT_MS,
                )
                if (!confirmed) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                        "rtsp",
                        "info",
                        "RTSP start skipped: drone Wi-Fi not confirmed after ${nl.xiro.xplorerv.net.DroneConfirmWait.TIMEOUT_MS} ms",
                    )
                    return@launch
                }
                if (!shouldRunRtsp()) return@launch
                runCatching { app.rtspSession.start(settings) }
                    .onFailure { error ->
                        nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                            "rtsp",
                            "drop",
                            "RTSP start ${error.javaClass.simpleName}: ${error.message ?: "—"}",
                        )
                    }
            }
        } else if (!_state.value.isRecordTransitioning && !streamBusy.get()) {
            if (!_state.value.activityStarted || rtspHeldForDownload || app.sdDownloadActive.get()) {
                runCatching { app.rtspSession.stopRelease(intentional = true) }
            }
        }
    }

    private fun shouldRunRtsp(): Boolean {
        return nl.xiro.xplorerv.net.RtspRetainPolicy.shouldRunRtsp(
            activityStarted = _state.value.activityStarted,
            downloadActive = rtspHeldForDownload || app.sdDownloadActive.get(),
            recordTransitioning = _state.value.isRecordTransitioning || streamBusy.get(),
            flySessionWanted = true,
            networkConfirmed = app.networkManager.droneTrafficAllowed(),
        )
    }

    fun toggleRecord(settings: AppSettings, start: Boolean, rssiDbm: Int? = null, hitBoxOn: Boolean = false) {
        if (!recordBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            _state.value = _state.value.copy(isRecordTransitioning = true, recordHint = null)
            app.cameraHttpGate.beginRecordTransition()
            app.recordingActive.set(_state.value.recordingGuess)
            logRecord(
                "begin",
                "start=$start rssiDbm=${rssiDbm ?: "—"} heartbeatLatencyMs=${_state.value.heartbeatLatencyMs ?: "—"} " +
                    "hitBoxEnabled=$hitBoxOn hitBoxPaused=${_state.value.hitBoxPaused} status3014=${_state.value.statusChips}",
            )
            val ports = sessionPorts(settings)
            val outcome = try {
                val sequencer = nl.xiro.xplorerv.net.RecordTransitionSequencer(ports)
                if (start) sequencer.start(nl.xiro.xplorerv.data.UiLanguage.dutch) else sequencer.stop(nl.xiro.xplorerv.data.UiLanguage.dutch)
            } finally {
                app.cameraHttpGate.endRecordTransition()
                recordBusy.set(false)
            }
            lastRecordTransitionAtMs = Clocks.elapsedRealtime()
            quietUntilMs = lastRecordTransitionAtMs + nl.xiro.xplorerv.net.CameraPollPolicy.QUIET_AFTER_WRITE_MS
            if (outcome.recording) {
                lastRecordStartAtMs = lastRecordTransitionAtMs
                app.flightSafety.markUserRecordStart()
            } else if (!start && outcome.error == null) {
                app.flightSafety.markUserRecordStop()
            }
            app.recordingActive.set(outcome.recording)
            _state.value = _state.value.copy(
                isRecordTransitioning = false,
                recordingGuess = outcome.recording,
                lastXmlError = outcome.error,
                recordHint = outcome.error,
                lastCommand = if (start) "cmd=2001&par=1" else "cmd=2001&par=0",
                lastResponse = outcome.steps.joinToString(" → "),
            )
            syncRtsp(settings)
        }
    }

    fun changeStream(
        settings: AppSettings,
        liveSizePar: String?,
        liveBitrateKbps: String?,
        persistId: String? = null,
        fallbackLiveSizePar: String? = null,
    ) {
        if (_state.value.recordingGuess || _state.value.isRecordTransitioning) {
            val message = nl.xiro.xplorerv.net.StreamChangeSequencer.blockedMessage(nl.xiro.xplorerv.data.UiLanguage.dutch)
            _state.value = _state.value.copy(streamHint = message, lastXmlError = message)
            return
        }
        if (!streamBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            app.cameraHttpGate.pausePolls()
            val outcome = try {
                nl.xiro.xplorerv.net.StreamChangeSequencer(sessionPorts(settings)).apply(
                    liveSizePar = liveSizePar,
                    liveBitrateKbps = liveBitrateKbps,
                    recording = _state.value.recordingGuess,
                    transitioning = _state.value.isRecordTransitioning,
                    dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
                    fallbackLiveSizePar = fallbackLiveSizePar,
                )
            } finally {
                app.cameraHttpGate.resumePolls()
                streamBusy.set(false)
            }
            if (persistId != null && outcome.ok) {
                app.settingsRepository.update { it.copy(streamPreset = persistId) }
            }
            quietUntilMs = Clocks.elapsedRealtime() + nl.xiro.xplorerv.net.CameraPollPolicy.QUIET_AFTER_WRITE_MS
            sdpProbed = false
            val liveKb = if (outcome.ok) {
                readBitrate(queryCommand(settings, NovatekCommands.LIVE_BITRATE), NovatekCommands.LIVE_BITRATE)
            } else {
                null
            }
            if (!liveKb.isNullOrBlank()) {
                nl.xiro.xplorerv.net.LiveBitrateStore.lastReadbackKbps = liveKb
            }
            if (!outcome.ok && outcome.error?.contains("not confirmed") == true) {
                pendingStreamChange = PendingStreamChange(
                    settings,
                    liveSizePar,
                    liveBitrateKbps,
                    persistId,
                    fallbackLiveSizePar,
                )
            } else if (outcome.ok) {
                pendingStreamChange = null
            }
            _state.value = _state.value.copy(
                streamHint = outcome.error,
                lastXmlError = outcome.error,
                lastResponse = outcome.steps.joinToString(" → "),
                liveBitrateKb = liveKb ?: liveBitrateKbps ?: _state.value.liveBitrateKb,
            )
            syncRtsp(settings)
        }
    }

    fun takePhoto(settings: AppSettings) {
        if (_state.value.isRecordTransitioning) {
            val message = nl.xiro.xplorerv.net.CameraCommandGuard.blockedMessage(NovatekCommands.TAKE_PHOTO)
            _state.value = _state.value.copy(lastXmlError = message, photoHint = message)
            nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "drop", message)
            return
        }
        if (_state.value.recordingGuess) {
            photoDuringRecord(settings)
            return
        }
        if (!photoBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            val hint = nl.xiro.xplorerv.net.PhotoModeSwitch.switchingHint()
            try {
                val outcome = nl.xiro.xplorerv.net.PhotoModeSwitchSequencer(sessionPorts(settings)).capture(
                    photoModePar = settings.photoModePar,
                    autoEnabled = settings.photoAutoModeSwitch,
                    recording = _state.value.recordingGuess,
                    transitioning = _state.value.isRecordTransitioning,
                    supported = _state.value.supportedCommands,
                    timeoutMs = settings.requestTimeoutMs,
                    dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
                )
                quietUntilMs = Clocks.elapsedRealtime() + nl.xiro.xplorerv.net.CameraPollPolicy.QUIET_AFTER_WRITE_MS
                _state.value = _state.value.copy(
                    lastCommand = UiCopy.t("Foto cmd=1001", "Photo cmd=1001"),
                    lastResponse = outcome.steps.joinToString(" → "),
                    lastXmlError = outcome.error,
                    photoHint = outcome.hint,
                )
                if (outcome.switched) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                        "http",
                        if (outcome.ok) "info" else "drop",
                        outcome.hint ?: hint,
                    )
                }
            } finally {
                photoBusy.set(false)
                syncRtsp(settings)
            }
        }
    }

    fun photoDuringRecord(settings: AppSettings) {
        val supported = _state.value.supportedCommands
        if (supported != null && NovatekCommands.PHOTO_IN_MOVIE !in supported) {
            val message = nl.xiro.xplorerv.net.CameraCommandGuard.photoDuringRecordUnsupported()
            _state.value = _state.value.copy(lastXmlError = message, recordHint = message, photoHint = message)
            nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "drop", message)
            return
        }
        send(
            settings,
            NovatekCommands.PHOTO_IN_MOVIE,
            label = UiCopy.t("Foto tijdens opname cmd=2017", "Photo during recording cmd=2017"),
        )
    }

    private fun sessionPorts(settings: AppSettings): nl.xiro.xplorerv.net.RecordTransitionSequencer.Ports {
        return object : nl.xiro.xplorerv.net.RecordTransitionSequencer.Ports {
            override suspend fun waitInflight(timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
                app.cameraHttpGate.waitIdle(timeoutMs)
            }

            override fun pausePolls() {
                app.cameraHttpGate.pausePolls()
            }

            override fun resumePolls() {
                app.cameraHttpGate.resumePolls()
            }

            override suspend fun stopRtsp() {
                withContext(Dispatchers.Main) { app.rtspSession.stopRelease(intentional = true) }
            }

            override suspend fun waitUntilConfirmed(timeoutMs: Long): Boolean {
                return nl.xiro.xplorerv.net.DroneConfirmWait.waitUntilAllowed(app.networkManager, timeoutMs)
            }

            override suspend fun startRtspOnce() {
                val confirmed = nl.xiro.xplorerv.net.DroneConfirmWait.waitUntilAllowed(
                    app.networkManager,
                    nl.xiro.xplorerv.net.DroneConfirmWait.TIMEOUT_MS,
                )
                if (!confirmed) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                        "rtsp",
                        "info",
                        "RTSP start skipped: drone Wi-Fi not confirmed after ${nl.xiro.xplorerv.net.DroneConfirmWait.TIMEOUT_MS} ms",
                    )
                    return
                }
                withContext(Dispatchers.Main) {
                    if (_state.value.activityStarted && !app.sdDownloadActive.get()) {
                        app.rtspSession.start(settings)
                    }
                }
            }

            override suspend fun waitRtspLive(timeoutMs: Long) {
                val deadline = Clocks.elapsedRealtime() + timeoutMs
                while (Clocks.elapsedRealtime() < deadline) {
                    if (app.rtspSession.isLive()) return
                    delay(100)
                }
            }

            override suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String?): nl.xiro.xplorerv.net.HttpProbeResult {
                val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd, par, str)
                return withContext(Dispatchers.IO) { app.httpClient.get(url, timeoutMs) }
            }

            override fun log(step: String, detail: String) {
                logRecord(step, detail)
            }

            override suspend fun delayMs(ms: Long) {
                delay(ms)
            }

            override fun nowMs(): Long = Clocks.elapsedRealtime()
        }
    }

    private fun maybeProbeSdp() {
        if (sdpProbed) return
        val settings = cachedSettings ?: return
        if (!app.rtspSession.ui.value.firstFrameRendered) return
        sdpProbed = true
        viewModelScope.launch {
            val handshake = withContext(Dispatchers.IO) {
                nl.xiro.xplorerv.net.RtspHandshake.probe(app.networkManager, settings.rtspUrl, 2_000)
            }
            val asKbps = nl.xiro.xplorerv.net.SdpBandwidth.asKbps(handshake.describe?.body)
            app.rtspSession.noteSdpAsKbps(asKbps)
            nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                "rtsp",
                "info",
                "SDP b=AS=${asKbps ?: "—"} measuredKbps=${app.rtspSession.ui.value.measuredBytesPerSec?.let { (it * 8) / 1000 } ?: "—"} transport=${app.rtspSession.ui.value.rtpTransport}",
            )
        }
    }

    private fun logRecord(step: String, detail: String) {
        nl.xiro.xplorerv.telemetry.LinkEventLog.record(
            "http",
            "info",
            nl.xiro.xplorerv.net.RecordTransitionLog.line(
                step = step,
                detail = detail,
                rssiDbm = app.networkManager.snapshot.value.rssiDbm,
                heartbeatLatencyMs = _state.value.heartbeatLatencyMs,
                hitBoxEnabled = cachedSettings?.detectionEnabled ?: false,
                hitBoxPaused = _state.value.hitBoxPaused,
            ),
        )
    }
}
