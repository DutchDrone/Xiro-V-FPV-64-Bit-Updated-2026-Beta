package nl.xiro.xplorerv.ui.camera

import android.app.Application
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.util.UnstableApi
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.media.MediaStoreSaver
import nl.xiro.xplorerv.net.BitrateVerify
import nl.xiro.xplorerv.net.CameraExtraFormat
import nl.xiro.xplorerv.net.CameraSyncCompare
import nl.xiro.xplorerv.net.CameraSyncRow
import nl.xiro.xplorerv.net.CameraWriteLog
import nl.xiro.xplorerv.net.MovieResolutionVerify
import nl.xiro.xplorerv.net.RecordCapacity
import nl.xiro.xplorerv.net.StreamQuickPresets
import nl.xiro.xplorerv.media.ThumbnailCache
import nl.xiro.xplorerv.media.ThumbnailResult
import nl.xiro.xplorerv.net.CameraTimeSync
import nl.xiro.xplorerv.net.HttpProbeResult
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekFileEntry
import nl.xiro.xplorerv.net.NovatekInterpreter
import nl.xiro.xplorerv.net.NovatekTimeFormat
import nl.xiro.xplorerv.net.NovatekUrlBuilder
import nl.xiro.xplorerv.net.NovatekXmlParser
import nl.xiro.xplorerv.net.TimeSyncLog
import okhttp3.Call
import java.util.concurrent.atomic.AtomicBoolean

data class CameraUiState(
    val busy: Boolean = false,
    val lastUrl: String? = null,
    val lastResult: HttpProbeResult? = null,
    val files: List<NovatekFileEntry> = emptyList(),
    val rawXml: String? = null,
    val showRawXml: Boolean = false,
    val fileNote: String? = null,
    val downloadMessage: String? = null,
    val previewNote: String? = null,
    val supportedCommands: Set<Int>? = null,
    val capabilityNote: String? = null,
    val infoNotes: List<String> = emptyList(),
    val dateTimeNote: String? = null,
    val thumbnails: Map<String, ThumbnailResult> = emptyMap(),
    val previewBitmap: android.graphics.Bitmap? = null,
    val downloadProgress: Float? = null,
    val downloadReadBytes: Long = 0,
    val downloadTotalBytes: Long? = null,
    val downloadSpeedBps: Long = 0,
    val downloadActive: Boolean = false,
    val downloadPaused: Map<String, nl.xiro.xplorerv.media.SdPausedDownload> = emptyMap(),
    val downloadNote: String? = null,
    val cameraReachable: Boolean = false,
    val recording: Boolean = false,
    val formatActive: Boolean = false,
    val formatMessage: String? = null,
    val resolutionVerifyNote: String? = null,
    val bitrateVerifyNote: String? = null,
    val extraVerifyNote: String? = null,
    val maxRecordSeconds: Long? = null,
    val freeSdBytes: Long? = null,
    val capacityNote: String? = null,
    val statusChips: List<String> = emptyList(),
    val movieBitrateKb: String? = null,
    val liveBitrateKb: String? = null,
    val lastExpected: Map<Int, String> = emptyMap(),
    val syncRows: List<CameraSyncRow> = emptyList(),
    val syncNote: String? = null,
)

@OptIn(UnstableApi::class)
class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XiroApp
    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state.asStateFlow()
    private var downloadJob: Job? = null
    private var downloadCall: Call? = null
    private val downloadCancelled = AtomicBoolean(false)
    private val downloadInterrupted = AtomicBoolean(false)
    private val downloadStore = nl.xiro.xplorerv.media.SdDownloadStore(java.io.File(app.filesDir, "downloads"))
    private val downloadEngine = nl.xiro.xplorerv.media.SdDownloadEngine(
        store = downloadStore,
        http = app.httpClient,
        sink = MediaStoreSaver,
    )
    private val wifiLock = nl.xiro.xplorerv.media.DownloadWifiLock(app)
    @Volatile private var pendingLiveStream: PendingLiveStream? = null

    private data class PendingLiveStream(
        val settings: AppSettings,
        val liveSizePar: String?,
        val liveBitrateKbps: String?,
        val fallbackLiveSizePar: String?,
    )

    init {
        viewModelScope.launch {
            app.networkManager.snapshot.collect {
                val pending = pendingLiveStream ?: return@collect
                if (!app.networkManager.droneTrafficAllowed()) return@collect
                pendingLiveStream = null
                changeLiveStream(
                    pending.settings,
                    pending.liveSizePar,
                    pending.liveBitrateKbps,
                    pending.fallbackLiveSizePar,
                )
            }
        }
    }

    fun takePhoto(settings: AppSettings) {
        val recording = _state.value.recording || app.recordingActive.get()
        val transitioning = app.cameraHttpGate.isRecordTransitioning
        if (transitioning) {
            val message = nl.xiro.xplorerv.net.CameraCommandGuard.blockedMessage(NovatekCommands.TAKE_PHOTO)
            _state.value = _state.value.copy(capabilityNote = message)
            nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "drop", message)
            return
        }
        if (recording) {
            val supported = _state.value.supportedCommands
            if (supported != null && NovatekCommands.PHOTO_IN_MOVIE !in supported) {
                val message = nl.xiro.xplorerv.net.CameraCommandGuard.photoDuringRecordUnsupported()
                _state.value = _state.value.copy(capabilityNote = message)
                nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "drop", message)
                return
            }
            runCommand(settings, NovatekCommands.PHOTO_IN_MOVIE)
            return
        }
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            try {
                val outcome = nl.xiro.xplorerv.net.PhotoModeSwitchSequencer(photoPorts(settings)).capture(
                    photoModePar = settings.photoModePar,
                    autoEnabled = settings.photoAutoModeSwitch,
                    recording = false,
                    transitioning = false,
                    supported = _state.value.supportedCommands,
                    timeoutMs = settings.requestTimeoutMs,
                    dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
                )
                _state.value = _state.value.copy(
                    capabilityNote = outcome.error ?: outcome.hint,
                    extraVerifyNote = if (outcome.lastStatus == "-5") {
                        nl.xiro.xplorerv.net.NovatekStatusNames.photoHint("-5")
                    } else {
                        _state.value.extraVerifyNote
                    },
                )
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    private fun photoPorts(settings: AppSettings): nl.xiro.xplorerv.net.RecordTransitionSequencer.Ports {
        return object : nl.xiro.xplorerv.net.RecordTransitionSequencer.Ports {
            override suspend fun waitInflight(timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
                app.cameraHttpGate.waitIdle(timeoutMs)
            }
            override fun pausePolls() { app.cameraHttpGate.pausePolls() }
            override fun resumePolls() { app.cameraHttpGate.resumePolls() }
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
                    if (!app.sdDownloadActive.get()) app.rtspSession.start(settings)
                }
            }
            override suspend fun waitRtspLive(timeoutMs: Long) {
                val deadline = nl.xiro.xplorerv.time.Clocks.elapsedRealtime() + timeoutMs
                while (nl.xiro.xplorerv.time.Clocks.elapsedRealtime() < deadline) {
                    if (app.rtspSession.isLive()) return
                    kotlinx.coroutines.delay(100)
                }
            }
            override suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String?): HttpProbeResult {
                val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd, par, str)
                return withContext(Dispatchers.IO) { app.httpClient.get(url, timeoutMs) }
            }
            override fun log(step: String, detail: String) {
                nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "info", "PHOTO $step $detail")
            }
            override suspend fun delayMs(ms: Long) { kotlinx.coroutines.delay(ms) }
            override fun nowMs(): Long = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
        }
    }

    fun changeLiveStream(
        settings: AppSettings,
        liveSizePar: String?,
        liveBitrateKbps: String?,
        fallbackLiveSizePar: String? = null,
    ) {
        if (_state.value.recording || app.recordingActive.get() || app.cameraHttpGate.isRecordTransitioning) {
            _state.value = _state.value.copy(
                capabilityNote = nl.xiro.xplorerv.net.StreamChangeSequencer.blockedMessage(nl.xiro.xplorerv.data.UiLanguage.dutch),
            )
            return
        }
        viewModelScope.launch {
            app.cameraHttpGate.pausePolls()
            val ports = object : nl.xiro.xplorerv.net.RecordTransitionSequencer.Ports {
                override suspend fun waitInflight(timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
                    app.cameraHttpGate.waitIdle(timeoutMs)
                }
                override fun pausePolls() { app.cameraHttpGate.pausePolls() }
                override fun resumePolls() { app.cameraHttpGate.resumePolls() }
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
                        if (!app.sdDownloadActive.get()) app.rtspSession.start(settings)
                    }
                }
                override suspend fun waitRtspLive(timeoutMs: Long) {
                    val deadline = nl.xiro.xplorerv.time.Clocks.elapsedRealtime() + timeoutMs
                    while (nl.xiro.xplorerv.time.Clocks.elapsedRealtime() < deadline) {
                        if (app.rtspSession.isLive()) return
                        kotlinx.coroutines.delay(100)
                    }
                }
                override suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String?): HttpProbeResult {
                    val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd, par, str)
                    return withContext(Dispatchers.IO) { app.httpClient.get(url, timeoutMs) }
                }
                override fun log(step: String, detail: String) {
                    nl.xiro.xplorerv.telemetry.LinkEventLog.record("http", "info", "STREAM $step $detail")
                }
                override suspend fun delayMs(ms: Long) { kotlinx.coroutines.delay(ms) }
                override fun nowMs(): Long = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
            }
            val outcome = try {
                nl.xiro.xplorerv.net.StreamChangeSequencer(ports).apply(
                    liveSizePar = liveSizePar,
                    liveBitrateKbps = liveBitrateKbps,
                    recording = _state.value.recording,
                    transitioning = app.cameraHttpGate.isRecordTransitioning,
                    dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
                    fallbackLiveSizePar = fallbackLiveSizePar,
                )
            } finally {
                app.cameraHttpGate.resumePolls()
            }
            if (!outcome.ok && outcome.error?.contains("not confirmed") == true) {
                pendingLiveStream = PendingLiveStream(settings, liveSizePar, liveBitrateKbps, fallbackLiveSizePar)
            } else if (outcome.ok) {
                pendingLiveStream = null
            }
            _state.value = _state.value.copy(
                capabilityNote = outcome.error ?: UiCopy.t(
                    "Stream gewijzigd: 2010=${liveSizePar ?: "—"} 2014=${liveBitrateKbps ?: "—"}",
                    "Stream changed: 2010=${liveSizePar ?: "—"} 2014=${liveBitrateKbps ?: "—"}",
                ),
            )
            refreshFlightStatus(settings)
        }
    }

    fun runCommand(settings: AppSettings, cmd: Int, par: String? = null, str: String? = null) {
        if (nl.xiro.xplorerv.net.CameraCommandGuard.forbiddenWifiCredential(cmd)) {
            _state.value = _state.value.copy(
                capabilityNote = nl.xiro.xplorerv.net.CameraCommandGuard.wifiCredentialBlockedMessage(),
            )
            return
        }
        if (nl.xiro.xplorerv.net.CameraCommandGuard.blocked(cmd, _state.value.recording || app.recordingActive.get(), app.cameraHttpGate.isRecordTransitioning)) {
            _state.value = _state.value.copy(
                capabilityNote = nl.xiro.xplorerv.net.CameraCommandGuard.blockedMessage(cmd),
            )
            return
        }
        if (cmd == NovatekCommands.FORMAT_SD) {
            _state.value = _state.value.copy(
                formatMessage = UiCopy.t(
                    "SD-formatteren kan alleen via SD → Formatteer SD (cmd=3010&par=1).",
                    "SD format is only available via SD → Format SD (cmd=3010&par=1).",
                ),
            )
            return
        }
        if (cmd == NovatekCommands.START_MOVIE) {
            _state.value = _state.value.copy(
                capabilityNote = UiCopy.t(
                    "Opname start/stop alleen via Vliegen, zodat RTSP eerst netjes stopt (cmd=2001).",
                    "Start/stop recording only from Fly so RTSP stops cleanly first (cmd=2001).",
                ),
            )
            return
        }
        if (cmd == NovatekCommands.LIVE_SIZE || cmd == NovatekCommands.LIVE_BITRATE) {
            changeLiveStream(
                settings,
                liveSizePar = if (cmd == NovatekCommands.LIVE_SIZE) par else null,
                liveBitrateKbps = if (cmd == NovatekCommands.LIVE_BITRATE) str else null,
            )
            return
        }
        val expected = par ?: str
        if (!expected.isNullOrBlank()) {
            _state.value = _state.value.copy(lastExpected = _state.value.lastExpected + (cmd to expected))
        }
        viewModelScope.launch {
            execute(settings, cmd, par, str)
        }
    }

    fun discoverCapabilities(settings: AppSettings) {
        viewModelScope.launch {
            execute(settings, NovatekCommands.QUERY_COMMANDS)
        }
    }

    fun refreshCapacity(settings: AppSettings, bitrateKbPerSec: String? = null) {
        if (_state.value.downloadActive) return
        viewModelScope.launch {
            val rec = queryCommand(settings, NovatekCommands.MOVIE_MAX_RECORD_TIME)
            val sd = queryCommand(settings, NovatekCommands.DISK_FREE)
            val seconds = readSeconds(rec)
            val free = if (sd.error == null) {
                MovieResolutionVerify.cmdValuePreferValue(NovatekXmlParser.parse(sd.body), NovatekCommands.DISK_FREE)?.toLongOrNull()
            } else {
                null
            }
            _state.value = _state.value.copy(
                maxRecordSeconds = seconds,
                freeSdBytes = free,
                cameraReachable = sd.error == null && sd.code != null,
                capacityNote = RecordCapacity.cardNote(seconds, free, bitrateKbPerSec),
            )
        }
    }

    fun refreshFlightStatus(settings: AppSettings) {
        if (_state.value.downloadActive) return
        viewModelScope.launch {
            val status = queryCommand(settings, NovatekCommands.CURRENT_STATUS)
            val bitrate = queryCommand(settings, NovatekCommands.MOVIE_BITRATE_2013)
            val parsed = NovatekXmlParser.parse(status.body)
            val chips = parsed.commands.mapNotNull { entry ->
                val cmd = entry.cmd ?: return@mapNotNull null
                val value = entry.status ?: entry.value ?: return@mapNotNull null
                "$cmd=$value"
            }
            val live = queryCommand(settings, NovatekCommands.LIVE_BITRATE)
            val movieKb = readBitrate(bitrate)
            _state.value = _state.value.copy(
                statusChips = chips,
                movieBitrateKb = movieKb,
                liveBitrateKb = readBitrate(live, NovatekCommands.LIVE_BITRATE),
                cameraReachable = status.error == null && status.code != null,
                recording = nl.xiro.xplorerv.net.SdFormat.recordingFromStatus(chips),
            )
            refreshCapacity(settings, movieKb)
        }
    }

    fun syncCameraSettings(settings: AppSettings) {
        viewModelScope.launch {
            val status = queryCommand(settings, NovatekCommands.CURRENT_STATUS)
            val bitrate = queryCommand(settings, NovatekCommands.MOVIE_BITRATE_2013)
            val live = queryCommand(settings, NovatekCommands.LIVE_BITRATE)
            val parsed = NovatekXmlParser.parse(status.body)
            val chips = parsed.commands.mapNotNull { entry ->
                val cmd = entry.cmd ?: return@mapNotNull null
                val value = entry.status ?: entry.value ?: return@mapNotNull null
                "$cmd=$value"
            }
            val movieKb = readBitrate(bitrate)
            val liveKb = readBitrate(live, NovatekCommands.LIVE_BITRATE)
            val reported3014 = CameraSyncCompare.chipsToMap(chips)
            val extra = buildMap {
                movieKb?.let { put(NovatekCommands.MOVIE_BITRATE_2013, it) }
                liveKb?.let { put(NovatekCommands.LIVE_BITRATE, it) }
            }
            val expected = expectedReadback(settings, chips, movieKb, liveKb)
            val rows = CameraSyncCompare.compare(expected, reported3014, extra)
            _state.value = _state.value.copy(
                statusChips = chips.ifEmpty { _state.value.statusChips },
                movieBitrateKb = movieKb ?: _state.value.movieBitrateKb,
                liveBitrateKb = liveKb ?: _state.value.liveBitrateKb,
                syncRows = rows,
                syncNote = if (status.error != null) {
                    UiCopy.t("Sync cmd=3014 mislukt: ${status.error}", "Sync cmd=3014 failed: ${status.error}")
                } else {
                    UiCopy.t("Sync cmd=3014 gelezen. ? = niet in 3014/readback.", "Sync read cmd=3014. ? = missing from 3014/readback.")
                },
            )
        }
    }

    fun syncBadge(cmd: Int): String? = _state.value.syncRows.firstOrNull { it.cmd == cmd }?.badge()

    private fun expectedReadback(
        settings: AppSettings,
        chips: List<String>,
        movieKb: String?,
        liveKb: String?,
    ): Map<Int, String?> {
        val fromChips = CameraSyncCompare.chipsToMap(chips.ifEmpty { _state.value.statusChips })
        val expected = mutableMapOf<Int, String?>()
        CameraSyncCompare.CAMERA_CMDS.forEach { cmd ->
            expected[cmd] = _state.value.lastExpected[cmd] ?: fromChips[cmd]
        }
        expected[NovatekCommands.MOVIE_BITRATE_2013] =
            _state.value.lastExpected[NovatekCommands.MOVIE_BITRATE_2013] ?: movieKb ?: _state.value.movieBitrateKb
        val stream = StreamQuickPresets.ALL.firstOrNull { it.id == settings.streamPreset }
        if (stream != null) {
            expected[NovatekCommands.LIVE_SIZE] = _state.value.lastExpected[NovatekCommands.LIVE_SIZE] ?: stream.liveSizePar
            expected[NovatekCommands.LIVE_BITRATE] =
                _state.value.lastExpected[NovatekCommands.LIVE_BITRATE] ?: stream.liveBitrateKbps
        } else {
            expected[NovatekCommands.LIVE_BITRATE] =
                _state.value.lastExpected[NovatekCommands.LIVE_BITRATE] ?: liveKb ?: _state.value.liveBitrateKb
        }
        return expected
    }

    fun refreshCameraInfo(settings: AppSettings) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, infoNotes = emptyList())
            val notes = mutableListOf<String>()
            for (cmd in listOf(
                NovatekCommands.DISK_FREE,
                NovatekCommands.FREE_PIC_NUM,
                NovatekCommands.CAMERA_BATTERY,
                NovatekCommands.MOVIE_MAX_RECORD_TIME,
            )) {
                val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd)
                val result = withContext(Dispatchers.IO) {
                    app.httpClient.get(url, settings.requestTimeoutMs)
                }
                val parsed = NovatekXmlParser.parse(result.body)
                val reading = NovatekInterpreter.interpretNumeric(cmd, parsed, result.error)
                notes += "$url\nHTTP ${result.code ?: UiCopy.t("geen", "none")} · ${result.latencyMs} ms\n${reading.dutchSummary}"
                _state.value = _state.value.copy(lastUrl = url, lastResult = result)
            }
            _state.value = _state.value.copy(busy = false, infoNotes = notes)
        }
    }

    fun syncDateTime(settings: AppSettings) {
        if (_state.value.recording || app.recordingActive.get() || app.cameraHttpGate.isRecordTransitioning) {
            _state.value = _state.value.copy(
                dateTimeNote = nl.xiro.xplorerv.net.CameraCommandGuard.blockedMessage(NovatekCommands.SET_DATE),
            )
            return
        }
        viewModelScope.launch {
            val date = NovatekTimeFormat.date()
            val time = NovatekTimeFormat.time()
            _state.value = _state.value.copy(
                busy = true,
                dateTimeNote = UiCopy.t("Synchroniseren: $date $time", "Synchronizing: $date $time"),
            )
            val sync = withContext(Dispatchers.IO) { CameraTimeSync.sync(app.httpClient, settings) }
            TimeSyncLog.last = sync
            _state.value = _state.value.copy(
                busy = false,
                dateTimeNote = sync.message + "\n" + (sync.dateXml ?: "") + "\n" + (sync.timeXml ?: ""),
            )
        }
    }

    fun maybeAutoSync(settings: AppSettings) {
        if (_state.value.downloadActive || app.sdDownloadActive.get()) return
        if (_state.value.recording || app.recordingActive.get() || app.cameraHttpGate.isRecordTransitioning) return
        viewModelScope.launch {
            val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.VERSION)
            val probe = withContext(Dispatchers.IO) { app.httpClient.get(url, settings.requestTimeoutMs) }
            val reachable = probe.error == null && probe.code != null
            if (!reachable) {
                app.timeSyncGate.onCameraUnreachable()
                return@launch
            }
            if (app.timeSyncGate.onCameraReachable(settings.autoSyncDateTime)) {
                syncDateTime(settings)
            }
        }
    }

    fun toggleRawXml() {
        _state.value = _state.value.copy(showRawXml = !_state.value.showRawXml)
    }

    fun loadThumbnail(settings: AppSettings, file: NovatekFileEntry) {
        if (_state.value.downloadActive) return
        val key = file.fpath ?: file.name ?: return
        if (_state.value.thumbnails.containsKey(key)) return
        val cached = ThumbnailCache.get(NovatekUrlBuilder.thumbnailUrl(settings.cameraIp, file.fpath, file.name, NovatekCommands.THUMBNAIL))
        if (cached != null) {
            _state.value = _state.value.copy(thumbnails = _state.value.thumbnails + (key to cached))
            return
        }
        viewModelScope.launch {
            val result = fetchImage(settings, file, NovatekCommands.THUMBNAIL)
            _state.value = _state.value.copy(thumbnails = _state.value.thumbnails + (key to result))
        }
    }

    fun preview(settings: AppSettings, file: NovatekFileEntry, screenNail: Boolean) {
        if (_state.value.downloadActive) return
        viewModelScope.launch {
            val cmd = if (screenNail) NovatekCommands.SCREENNAIL else NovatekCommands.THUMBNAIL
            val url = NovatekUrlBuilder.thumbnailUrl(settings.cameraIp, file.fpath, file.name, cmd)
            _state.value = _state.value.copy(
                busy = true,
                previewNote = UiCopy.t("Ophalen: $url", "Fetching: $url"),
                previewBitmap = null,
            )
            val image = fetchImage(settings, file, cmd)
            val note = when {
                image.bitmap != null -> UiCopy.t("Preview geladen via cmd=$cmd\n$url", "Preview loaded via cmd=$cmd\n$url")
                else -> image.error ?: UiCopy.t("Preview mislukt\n$url", "Preview failed\n$url")
            }
            _state.value = _state.value.copy(
                busy = false,
                previewNote = note,
                previewBitmap = image.bitmap,
                lastUrl = url,
            )
        }
    }

    fun refreshPausedDownloads() {
        val paused = downloadStore.listPaused().associateBy { it.sidecar.url }
        _state.value = _state.value.copy(downloadPaused = paused)
    }

    fun cancelDownload() {
        downloadCancelled.set(true)
        downloadCall?.cancel()
    }

    fun discardPausedDownload(settings: AppSettings, file: NovatekFileEntry) {
        val url = NovatekUrlBuilder.fileHttpUrl(settings.cameraIp, file.fpath, file.name)
        val name = file.name ?: url.substringAfterLast('/').ifBlank { "xiro-file.bin" }
        downloadEngine.discard(url, name)
        refreshPausedDownloads()
        _state.value = _state.value.copy(
            downloadMessage = UiCopy.t("Onvolledige download gewist", "Incomplete download deleted"),
        )
    }

    fun download(settings: AppSettings, file: NovatekFileEntry) {
        if (_state.value.downloadActive) return
        downloadCancelled.set(false)
        downloadInterrupted.set(false)
        downloadJob = viewModelScope.launch {
            val url = NovatekUrlBuilder.fileHttpUrl(settings.cameraIp, file.fpath, file.name)
            if (url.isBlank()) {
                _state.value = _state.value.copy(
                    downloadMessage = UiCopy.t("Ongeldig camerapad geweigerd.", "Rejected unsafe camera path."),
                )
                return@launch
            }
            val name = file.name ?: url.substringAfterLast('/').ifBlank { "xiro-file.bin" }
            val expected = file.size?.toLongOrNull()
            _state.value = _state.value.copy(
                busy = true,
                downloadActive = true,
                downloadProgress = 0f,
                downloadReadBytes = downloadStore.partSize(downloadStore.keyFor(url, name)),
                downloadTotalBytes = expected,
                downloadSpeedBps = 0,
                downloadNote = null,
                downloadMessage = UiCopy.t("Downloaden: $url", "Downloading: $url"),
            )
            val started = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
            var lastEmit = 0L
            var lastPct = -1
            app.sdDownloadActive.set(true)
            val outcome = try {
                withContext(Dispatchers.IO) {
                app.networkManager.refresh()
                MediaStoreSaver.bind(app)
                wifiLock.acquire()
                try {
                    downloadEngine.download(
                        request = nl.xiro.xplorerv.media.SdDownloadRequest(
                            url = url,
                            remoteFilename = name,
                            expectedSize = expected,
                            mimeType = MediaStoreSaver.mimeType(name),
                        ),
                        timeoutMs = settings.requestTimeoutMs.coerceAtLeast(30_000),
                        userCancelled = { downloadCancelled.get() },
                        interrupted = { downloadInterrupted.get() },
                        onCall = { downloadCall = it },
                        onProgress = { read, total ->
                            val now = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
                            val denom = total ?: expected
                            val pct = if (denom != null && denom > 0) ((read * 100) / denom).toInt() else -1
                            val emit = now - lastEmit >= 200 || pct != lastPct || read == denom
                            if (emit) {
                                lastEmit = now
                                lastPct = pct
                                val elapsed = (now - started).coerceAtLeast(1)
                                val speed = read * 1000 / elapsed
                                val frac = if (denom != null && denom > 0) (read.toFloat() / denom.toFloat()).coerceIn(0f, 1f) else null
                                _state.value = _state.value.copy(
                                    downloadReadBytes = read,
                                    downloadTotalBytes = denom,
                                    downloadSpeedBps = speed,
                                    downloadProgress = frac,
                                )
                            }
                        },
                        dutchNotes = nl.xiro.xplorerv.data.UiLanguage.dutch,
                    )
                } finally {
                    wifiLock.release()
                }
                }
            } catch (e: Exception) {
                nl.xiro.xplorerv.media.SdDownloadOutcome(
                    success = false,
                    cancelled = downloadCancelled.get(),
                    interrupted = !downloadCancelled.get(),
                    restartedWithoutRange = false,
                    bytes = downloadStore.partSize(downloadStore.keyFor(url, name)),
                    expectedSize = expected,
                    savedPath = null,
                    error = e.javaClass.simpleName + ": " + (e.message ?: UiCopy.t("downloadfout", "download error")),
                    note = null,
                    key = downloadStore.keyFor(url, name),
                )
            } finally {
                app.sdDownloadActive.set(false)
                app.flyWifiLockSync?.invoke()
            }
            refreshPausedDownloads()
            val message = when {
                outcome.success -> UiCopy.t(
                    "Opgeslagen (${outcome.bytes} bytes) naar ${outcome.savedPath}",
                    "Saved (${outcome.bytes} bytes) to ${outcome.savedPath}",
                )
                outcome.cancelled -> UiCopy.t("Download geannuleerd", "Download cancelled")
                outcome.interrupted -> UiCopy.t(
                    "Download onderbroken · ${outcome.bytes} bytes bewaard. Tik Hervat.",
                    "Download interrupted · ${outcome.bytes} bytes kept. Tap Resume.",
                )
                else -> UiCopy.t(
                    "Download mislukt: ${outcome.error ?: "onbekend"}\n$url",
                    "Download failed: ${outcome.error ?: "unknown"}\n$url",
                )
            }
            _state.value = _state.value.copy(
                busy = false,
                downloadActive = false,
                downloadMessage = message,
                downloadNote = outcome.note,
            )
        }
    }

    override fun onCleared() {
        downloadInterrupted.set(true)
        downloadCall?.cancel()
        wifiLock.releaseIfHeld()
        super.onCleared()
    }

    fun formatSdCard(settings: AppSettings, recordingGuess: Boolean = false) {
        val recording = recordingGuess || _state.value.recording || app.recordingActive.get() || app.cameraHttpGate.isRecordTransitioning
        if (!nl.xiro.xplorerv.net.SdFormat.canStart(_state.value.cameraReachable, recording, _state.value.busy || _state.value.formatActive)) {
            _state.value = _state.value.copy(
                formatMessage = when {
                    recording -> UiCopy.t("Stop eerst de opname voordat je de SD-kaart formatteert.", "Stop recording before formatting the SD card.")
                    !_state.value.cameraReachable -> UiCopy.t("Camera niet verbonden. Formatteer SD is uitgeschakeld.", "Camera disconnected. Format SD is disabled.")
                    else -> UiCopy.t("Wacht tot de huidige actie klaar is.", "Wait until the current action finishes.")
                },
            )
            return
        }
        viewModelScope.launch {
            val url = NovatekUrlBuilder.buildFormatSdUrl(settings.cameraIp)
            _state.value = _state.value.copy(
                busy = true,
                formatActive = true,
                formatMessage = UiCopy.t("Bezig met formatteren…", "Formatting…"),
                lastUrl = url,
            )
            val result = withContext(Dispatchers.IO) {
                app.networkManager.refresh()
                app.httpClient.get(url, nl.xiro.xplorerv.net.SdFormat.TIMEOUT_MS, maxBodyChars = 8000)
            }
            val status = nl.xiro.xplorerv.net.SdFormat.parseStatus(result.body)
            val ok = result.error == null && result.code == 200 && nl.xiro.xplorerv.net.SdFormat.succeeded(status)
            val message = when {
                result.error != null -> UiCopy.t(
                    "Formatteren mislukt: ${result.error}",
                    "Format failed: ${result.error}",
                )
                result.code != 200 -> UiCopy.t(
                    "Formatteren mislukt: HTTP ${result.code ?: "—"}",
                    "Format failed: HTTP ${result.code ?: "—"}",
                )
                status == null -> UiCopy.t(
                    "Formatteren mislukt: geen XML-Status in het antwoord.",
                    "Format failed: no XML Status in the response.",
                )
                status != 0 -> UiCopy.t(
                    "Formatteren mislukt: Status=$status",
                    "Format failed: Status=$status",
                )
                else -> UiCopy.t("SD-kaart geformatteerd (Status=0).", "SD card formatted (Status=0).")
            }
            _state.value = _state.value.copy(
                lastResult = result,
                formatMessage = message,
                formatActive = false,
                busy = false,
                files = if (ok) emptyList() else _state.value.files,
            )
            if (ok) {
                refreshCapacity(settings)
                runCommand(settings, NovatekCommands.ALL_FILES)
            } else {
                refreshCapacity(settings)
            }
        }
    }

    private suspend fun fetchImage(settings: AppSettings, file: NovatekFileEntry, cmd: Int): ThumbnailResult {
        val url = NovatekUrlBuilder.thumbnailUrl(settings.cameraIp, file.fpath, file.name, cmd)
        ThumbnailCache.get(url)?.let { return it }
        val (bytes, error) = withContext(Dispatchers.IO) {
            app.networkManager.refresh()
            app.httpClient.downloadBytes(url, settings.requestTimeoutMs.coerceAtLeast(4000), maxBytes = 800_000)
        }
        val result = when {
            error != null -> ThumbnailResult(error = UiCopy.t("cmd=$cmd mislukt: $error\n$url", "cmd=$cmd failed: $error\n$url"))
            bytes == null || bytes.isEmpty() -> ThumbnailResult(error = UiCopy.t("cmd=$cmd gaf geen data\n$url", "cmd=$cmd returned no data\n$url"))
            ThumbnailCache.looksLikeXml(bytes) ->
                ThumbnailResult(
                    error = UiCopy.t(
                        "Camera gaf XML terug in plaats van een JPEG.\n$url\n${bytes.decodeToString().take(400)}",
                        "Camera returned XML instead of a JPEG.\n$url\n${bytes.decodeToString().take(400)}",
                    ),
                )
            else -> {
                val bitmap = ThumbnailCache.decodeJpeg(bytes)
                if (bitmap == null) ThumbnailResult(error = UiCopy.t("cmd=$cmd was geen JPEG\n$url", "cmd=$cmd was not a JPEG\n$url"))
                else ThumbnailResult(bitmap = bitmap)
            }
        }
        ThumbnailCache.put(url, result)
        return result
    }

    private suspend fun execute(
        settings: AppSettings,
        cmd: Int,
        par: String? = null,
        str: String? = null,
        keepBusy: Boolean = false,
    ): HttpProbeResult {
        if (nl.xiro.xplorerv.net.CameraCommandGuard.forbiddenWifiCredential(cmd)) {
            val message = nl.xiro.xplorerv.net.CameraCommandGuard.wifiCredentialBlockedMessage()
            _state.value = _state.value.copy(busy = false, capabilityNote = message)
            return HttpProbeResult(
                url = "",
                success = false,
                code = null,
                body = null,
                contentType = null,
                latencyMs = 0,
                error = message,
            )
        }
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd, par, str)
        _state.value = _state.value.copy(busy = true, lastUrl = url, downloadMessage = null)
        var before2009: HttpProbeResult? = null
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
        val streamed = if (cmd == NovatekCommands.ALL_FILES) {
            withContext(Dispatchers.IO) { app.httpClient.getFileList(url, timeoutMs.coerceAtLeast(8_000)) }
        } else {
            null
        }
        val result = streamed?.first ?: withContext(Dispatchers.IO) {
            app.httpClient.get(url, timeoutMs, maxBodyChars = 200_000)
        }
        val parsed = if (streamed?.second != null) {
            val list = streamed.second!!
            nl.xiro.xplorerv.net.NovatekParseResult(
                wellFormedXml = list.wellFormed,
                rootTag = "LIST",
                commands = listOf(
                    nl.xiro.xplorerv.net.NovatekCmdStatus(
                        cmd = "3015",
                        status = list.status,
                    ),
                ),
                files = list.files,
                leftoverText = null,
                parseNote = list.error,
                raw = result.body.orEmpty(),
            )
        } else {
            NovatekXmlParser.parse(result.body)
        }
        val files = if (cmd == NovatekCommands.ALL_FILES) parsed.files else _state.value.files
        val note = when {
            cmd != NovatekCommands.ALL_FILES -> _state.value.fileNote
            result.error != null -> UiCopy.t("Bestandenlijst mislukt: ${result.error}", "File list failed: ${result.error}")
            nl.xiro.xplorerv.net.NovatekRecordFeedback.fileListBusyWhileRecording(
                parsed.commands.firstOrNull { it.cmd == "3015" }?.status?.toIntOrNull()
                    ?: parsed.commands.firstOrNull()?.status?.toIntOrNull(),
                _state.value.recording || app.recordingActive.get(),
            ) != null ->
                nl.xiro.xplorerv.net.NovatekRecordFeedback.fileListBusyWhileRecording(
                    -3,
                    true,
                )!!
            parsed.files.isEmpty() ->
                UiCopy.t(
                    "Geen bestanden herkend. De camera kan leeg zijn, in de verkeerde modus staan, of een ander XML-formaat gebruiken. Ruwe XML blijft beschikbaar.",
                    "No files recognized. The camera may be empty, in the wrong mode, or using another XML format. Raw XML stays available.",
                )
            else -> UiCopy.t("${parsed.files.size} bestand(en) gelezen.", "${parsed.files.size} file(s) read.")
        }
        var supported = _state.value.supportedCommands
        var capabilityNote = _state.value.capabilityNote
        if (cmd == NovatekCommands.QUERY_COMMANDS) {
            if (result.error != null) {
                supported = emptySet()
                capabilityNote = UiCopy.t(
                    "cmd=3002 mislukt: ${result.error}. Extra functies blijven optioneel.",
                    "cmd=3002 failed: ${result.error}. Extra functions stay optional.",
                )
            } else {
                val ids = NovatekInterpreter.supportedCommandIds(parsed)
                supported = ids.toSet()
                capabilityNote = NovatekInterpreter.capabilitySummary(ids)
            }
        }
        val status = parsed.commands.firstOrNull { it.cmd == cmd.toString() }?.status?.toIntOrNull()
        val gate = NovatekInterpreter.gateNote(cmd, supported)
        val recordingBusyNote = if (cmd == NovatekCommands.ALL_FILES) {
            nl.xiro.xplorerv.net.NovatekRecordFeedback.fileListBusyWhileRecording(
                status,
                _state.value.recording || app.recordingActive.get(),
            )
        } else {
            null
        }
        val photoNote = if (cmd == NovatekCommands.TAKE_PHOTO || cmd == NovatekCommands.PHOTO_IN_MOVIE) {
            nl.xiro.xplorerv.net.PhotoCapture.resultMessage(cmd, result, status?.toString())
        } else {
            null
        }
        if (photoNote != null) {
            nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                "http",
                if (nl.xiro.xplorerv.net.PhotoCapture.succeeded(result, status?.toString())) "info" else "drop",
                photoNote,
            )
        }
        val failNote = when {
            recordingBusyNote != null -> recordingBusyNote
            photoNote != null && !nl.xiro.xplorerv.net.PhotoCapture.succeeded(result, status?.toString()) -> photoNote
            status != null && status < 0 -> UiCopy.t(
                "Camera gaf Status=$status voor cmd=$cmd. Dit wordt niet als succes getoond.",
                "Camera returned Status=$status for cmd=$cmd. This is not shown as success.",
            )
            photoNote != null -> photoNote
            else -> null
        }
        var verifyNote = _state.value.resolutionVerifyNote
        if ((cmd == NovatekCommands.MOVIE_SIZE || cmd == NovatekCommands.LIVE_SIZE) && !par.isNullOrBlank()) {
            verifyNote = verifyResolution(settings, cmd, par, result, supported)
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
            extraNote = verifyResolution(settings, cmd, par, result, supported)
            CameraWriteLog.record(cmd, par, extraNote)
        }
        if (cmd == NovatekCommands.PHOTO_IN_MOVIE) {
            extraNote = CameraExtraFormat.photoInMovie(status?.toString())
            CameraWriteLog.record(cmd, par ?: "", extraNote)
        }
        val recordingNow = _state.value.recording || app.recordingActive.get()
        if (nl.xiro.xplorerv.net.PhotoCapture.shouldFallbackTo2017(
                attemptedCmd = cmd,
                recording = recordingNow,
                supported = supported,
                failed = (cmd == NovatekCommands.TAKE_PHOTO) &&
                    !nl.xiro.xplorerv.net.PhotoCapture.succeeded(result, status?.toString()),
            )
        ) {
            val fallbackUrl = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.PHOTO_IN_MOVIE)
            val fallback = withContext(Dispatchers.IO) {
                app.httpClient.get(fallbackUrl, timeoutMs, maxBodyChars = 200_000)
            }
            val fallbackParsed = NovatekXmlParser.parse(fallback.body)
            val fallbackStatus = fallbackParsed.commands.firstOrNull { it.cmd == "2017" }?.status
                ?: fallbackParsed.commands.firstOrNull()?.status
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
                busy = keepBusy,
                lastUrl = fallbackUrl,
                lastResult = fallback,
                capabilityNote = fallbackMessage,
                extraVerifyNote = CameraExtraFormat.photoInMovie(fallbackStatus),
            )
            return fallback
        }
        val needsCapacity = cmd == NovatekCommands.MOVIE_BITRATE_2013 ||
            cmd == NovatekCommands.MOVIE_SIZE ||
            cmd == NovatekCommands.MOVIE_MAX_RECORD_TIME ||
            cmd == NovatekCommands.DISK_FREE
        val recAfter = if (needsCapacity) queryCommand(settings, NovatekCommands.MOVIE_MAX_RECORD_TIME) else null
        val sdAfter = if (needsCapacity) queryCommand(settings, NovatekCommands.DISK_FREE) else null
        val seconds = readSeconds(recAfter) ?: _state.value.maxRecordSeconds
        val free = if (sdAfter != null && sdAfter.error == null) {
            MovieResolutionVerify.cmdValuePreferValue(NovatekXmlParser.parse(sdAfter.body), NovatekCommands.DISK_FREE)?.toLongOrNull()
        } else {
            _state.value.freeSdBytes
        }
        if (cmd == NovatekCommands.CURRENT_STATUS && result.error == null) {
            val chips = parsed.commands.mapNotNull { entry ->
                val id = entry.cmd ?: return@mapNotNull null
                val value = entry.status ?: entry.value ?: return@mapNotNull null
                "$id=$value"
            }
            _state.value = _state.value.copy(
                statusChips = chips,
                cameraReachable = true,
                recording = nl.xiro.xplorerv.net.SdFormat.recordingFromStatus(chips),
            )
        }
        if (cmd == NovatekCommands.ALL_FILES) {
            _state.value = _state.value.copy(cameraReachable = result.error == null && result.code != null)
        }
        if (cmd == NovatekCommands.RECORDING_TIME && result.error == null) {
            val rec = parsed.commands.firstOrNull { it.cmd == "2016" }?.status?.toLongOrNull()
                ?: parsed.commands.firstOrNull()?.status?.toLongOrNull()
            _state.value = _state.value.copy(recording = rec != null && rec != 0L)
        }
        _state.value = _state.value.copy(
            busy = keepBusy,
            lastResult = result,
            files = files,
            rawXml = if (cmd == NovatekCommands.ALL_FILES) result.body else _state.value.rawXml,
            fileNote = note,
            supportedCommands = supported,
            capabilityNote = listOfNotNull(capabilityNote, gate, failNote).distinct().joinToString("\n")
                .ifBlank { capabilityNote },
            resolutionVerifyNote = verifyNote,
            bitrateVerifyNote = bitrateNote,
            extraVerifyNote = extraNote,
            maxRecordSeconds = seconds,
            freeSdBytes = free,
            capacityNote = RecordCapacity.cardNote(seconds, free, str ?: previousBitrate),
        )
        return result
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

    private suspend fun queryCommand(settings: AppSettings, cmd: Int): HttpProbeResult {
        val url = NovatekUrlBuilder.commandUrl(settings.cameraIp, cmd)
        return withContext(Dispatchers.IO) {
            app.httpClient.get(url, settings.requestTimeoutMs, maxBodyChars = 8000)
        }
    }

    private fun readBitrate(result: HttpProbeResult, cmd: Int = NovatekCommands.MOVIE_BITRATE_2013): String? {
        return nl.xiro.xplorerv.net.BitrateReadback.kbPerSec(result, cmd)
    }

    private fun readSeconds(result: HttpProbeResult?): Long? {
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
        writeResult: HttpProbeResult,
        before2009: HttpProbeResult?,
        previousBitrate: String?,
    ): String {
        val after2009 = queryCommand(settings, NovatekCommands.MOVIE_MAX_RECORD_TIME)
        val after2013 = queryCommand(settings, NovatekCommands.MOVIE_BITRATE_2013)
        val writeParsed = NovatekXmlParser.parse(writeResult.body)
        val delta = BitrateVerify.delta(
            beforeSeconds = readSeconds(before2009),
            afterSeconds = readSeconds(after2009),
            requestedKbPerSec = requested,
            previousKbPerSec = previousBitrate,
        )
        return BitrateVerify.note(
            requestedKbPerSec = requested,
            writeError = writeResult.error,
            writeStatus = MovieResolutionVerify.writeStatus(writeParsed, NovatekCommands.MOVIE_BITRATE_2013),
            previousKbPerSec = previousBitrate,
            reportedKbPerSec = readBitrate(after2013),
            beforeError = before2009?.error,
            afterError = after2009.error,
            delta = delta,
        )
    }

    private suspend fun verifyResolution(
        settings: AppSettings,
        cmd: Int,
        requestedPar: String,
        writeResult: HttpProbeResult,
        supported: Set<Int>?,
    ): String {
        val writeParsed = NovatekXmlParser.parse(writeResult.body)
        val writeStatus = MovieResolutionVerify.writeStatus(writeParsed, cmd)
        val url3014 = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.CURRENT_STATUS)
        val status3014 = withContext(Dispatchers.IO) {
            app.httpClient.get(url3014, settings.requestTimeoutMs, maxBodyChars = 200_000)
        }
        val parsed3014 = NovatekXmlParser.parse(status3014.body)
        val actual = if (status3014.error == null) MovieResolutionVerify.cmdValue(parsed3014, cmd) else null
        val query2009 = cmd == NovatekCommands.MOVIE_SIZE &&
            (supported == null || NovatekCommands.MOVIE_MAX_RECORD_TIME in supported)
        var error2009: String? = null
        var actual2009: String? = null
        if (query2009) {
            val url2009 = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.MOVIE_MAX_RECORD_TIME)
            val result2009 = withContext(Dispatchers.IO) {
                app.httpClient.get(url2009, settings.requestTimeoutMs, maxBodyChars = 8000)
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

    private fun summarize(label: String, result: HttpProbeResult): String {
        val parsed = NovatekXmlParser.parse(result.body)
        val status = parsed.commands.firstOrNull()?.status
        return when {
            result.error != null -> UiCopy.t("$label mislukt: ${result.error}", "$label failed: ${result.error}")
            status != null && status.toIntOrNull() != null && status.toInt() < 0 ->
                UiCopy.t("$label geweigerd door camera (Status=$status)", "$label rejected by camera (Status=$status)")
            result.code != null -> "$label HTTP ${result.code}, Status=${status ?: UiCopy.t("onbekend", "unknown")}"
            else -> UiCopy.t("$label gaf geen HTTP-response", "$label returned no HTTP response")
        }
    }
}
