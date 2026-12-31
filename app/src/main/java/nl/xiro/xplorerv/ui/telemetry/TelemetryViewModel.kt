package nl.xiro.xplorerv.ui.telemetry

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.telemetry.ConfirmedCaptureTargets
import nl.xiro.xplorerv.telemetry.EndpointStats
import nl.xiro.xplorerv.telemetry.FlightConstants
import nl.xiro.xplorerv.telemetry.GpsRedactor
import nl.xiro.xplorerv.telemetry.HjAnalyzer
import nl.xiro.xplorerv.telemetry.HjHint
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.ZDDroneState

data class TelemetryUiState(
    val listening: Boolean = false,
    val udpListening: Boolean = false,
    val endpoints: List<EndpointStats> = emptyList(),
    val jsonl: String = "",
    val bytesSent: Int = 0,
    val droneState: ZDDroneState = ZDDroneState.unconfirmed(),
    val hjReport: String? = null,
    val hjError: String? = null,
    val hintLat: String = "",
    val hintLon: String = "",
    val hintAlt: String = "",
    val hintVoltage: String = "",
    val hintBattery: String = "",
    val udp6800: Udp6800LiveSnapshot = Udp6800LiveSnapshot(),
    val gpsFixSafe: Boolean = false,
    val privacyMaskGps: Boolean = true,
    val gpsRedactedExport: Boolean = true,
)

class TelemetryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XiroApp
    private val listener = app.telemetryListener
    private val _state = MutableStateFlow(TelemetryUiState())
    val state: StateFlow<TelemetryUiState> = _state.asStateFlow()
    private var pollJob: Job? = null
    private var lastHjBytes: ByteArray? = null
    private var lastHjName: String = ""
    private var udpEnabled = false

    fun start(settings: AppSettings) {
        startInternal(settings, includeUdp = udpEnabled)
    }

    fun startTcp(settings: AppSettings) {
        startInternal(settings, includeUdp = false)
    }

    fun startUdp(settings: AppSettings) {
        udpEnabled = true
        startInternal(settings, includeUdp = true)
    }

    fun stop() {
        listener.stop()
        pollJob?.cancel()
        udpEnabled = false
        publish(listening = false)
    }

    fun updateHint(field: String, value: String) {
        _state.value = when (field) {
            "lat" -> _state.value.copy(hintLat = value)
            "lon" -> _state.value.copy(hintLon = value)
            "alt" -> _state.value.copy(hintAlt = value)
            "voltage" -> _state.value.copy(hintVoltage = value)
            "battery" -> _state.value.copy(hintBattery = value)
            else -> _state.value
        }
        lastHjBytes?.let { analyzeBytes(lastHjName, it) }
    }

    fun importHj(uri: Uri) {
        viewModelScope.launch {
            try {
                val (name, bytes) = withContext(Dispatchers.IO) {
                    val resolver = app.contentResolver
                    val fileName = uri.lastPathSegment ?: UiCopy.t("onbekend.hj", "unknown.hj")
                    val data = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException(UiCopy.t("Bestand kon niet worden gelezen.", "File could not be read."))
                    fileName to data
                }
                lastHjName = name
                lastHjBytes = bytes
                analyzeBytes(name, bytes)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    hjError = e.message ?: UiCopy.t("Importeren mislukt", "Import failed"),
                    hjReport = null,
                )
            }
        }
    }

    fun exportText(): String {
        val tcp = listener.jsonlText()
        val udp = app.udp6800Listener.snapshot().jsonl
        val combined = listOf(tcp, udp).filter { it.isNotBlank() }.joinToString("\n")
        if (combined.isBlank()) return UiCopy.t("Nog geen capture.", "No capture yet.")
        return if (_state.value.gpsRedactedExport || _state.value.privacyMaskGps) {
            GpsRedactor.redactCaptureJsonl(combined)
        } else {
            combined
        }
    }

    fun exportHexText(): String {
        val hex = listener.hexLogText()
        if (hex.isBlank()) return UiCopy.t("Nog geen capture.", "No capture yet.")
        return if (_state.value.gpsRedactedExport || _state.value.privacyMaskGps) {
            GpsRedactor.redactHexLog(hex)
        } else {
            hex
        }
    }

    fun toggleGpsRedactedExport() {
        val next = !_state.value.gpsRedactedExport
        _state.value = _state.value.copy(gpsRedactedExport = next)
        viewModelScope.launch {
            app.settingsRepository.update { it.copy(gpsRedacted = next) }
        }
    }

    fun refresh() {
        publish(listener.isRunning())
    }

    fun startUdp6800() {
        viewModelScope.launch(Dispatchers.IO) { app.networkManager.refresh() }
        app.udp6800Listener.start()
        publish(listener.isRunning())
    }

    fun toggleUdp6800() {
        val live = app.udp6800Listener
        if (live.isRunning()) live.pause() else live.resume()
        publish(listener.isRunning())
    }

    fun stopUdp6800() {
        app.udp6800Listener.stop()
        publish(listener.isRunning())
    }

    fun togglePrivacy() {
        val next = !_state.value.privacyMaskGps
        _state.value = _state.value.copy(privacyMaskGps = next)
        viewModelScope.launch {
            app.settingsRepository.update { it.copy(gpsMasked = next) }
        }
    }

    fun syncPrivacyFromSettings(settings: AppSettings) {
        _state.value = _state.value.copy(
            privacyMaskGps = settings.gpsMasked,
            gpsRedactedExport = settings.gpsRedacted,
        )
    }

    override fun onCleared() {
        pollJob?.cancel()
        super.onCleared()
    }

    private fun startInternal(settings: AppSettings, includeUdp: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { app.networkManager.refresh() }
        if (listener.isRunning()) {
            listener.stop()
        }
        val tcp = ConfirmedCaptureTargets.tcp(settings)
        val udp = if (includeUdp) ConfirmedCaptureTargets.udp(settings) else emptyList()
        listener.start(tcp, udp)
        udpEnabled = includeUdp
        _state.value = _state.value.copy(listening = true, udpListening = includeUdp)
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive && listener.isRunning()) {
                publish()
                delay(400)
            }
            publish()
        }
    }

    private fun analyzeBytes(name: String, bytes: ByteArray) {
        val hints = mutableListOf<HjHint>()
        val s = _state.value
        HjAnalyzer.parseHint("lat", s.hintLat)?.let { hints += it }
        HjAnalyzer.parseHint("lon", s.hintLon)?.let { hints += it }
        HjAnalyzer.parseHint("alt", s.hintAlt)?.let { hints += it }
        HjAnalyzer.parseHint("voltage", s.hintVoltage)?.let { hints += it }
        HjAnalyzer.parseHint("battery", s.hintBattery)?.let { hints += it }
        val analysis = HjAnalyzer.analyze(name, bytes, hints)
        _state.value = _state.value.copy(hjReport = analysis.report, hjError = null)
    }

    private fun publish(listening: Boolean = listener.isRunning()) {
        val udp = app.udp6800Listener.snapshot()
        _state.value = _state.value.copy(
            listening = listening,
            udpListening = listening && udpEnabled,
            endpoints = listener.snapshot(),
            jsonl = listener.jsonlText(),
            bytesSent = listener.applicationBytesSent.get(),
            droneState = ZDDroneState.unconfirmed(),
            udp6800 = udp,
            gpsFixSafe = app.gpsFixSafety.evaluate(udp),
        )
    }

    fun notice(): String = FlightConstants.offsetsNotice()
}
