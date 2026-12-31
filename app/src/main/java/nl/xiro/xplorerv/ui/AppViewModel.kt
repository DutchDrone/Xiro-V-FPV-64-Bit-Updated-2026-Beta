package nl.xiro.xplorerv.ui

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppLanguage
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.diag.DiagnosticBundle
import nl.xiro.xplorerv.firmware.FirmwareDevice
import nl.xiro.xplorerv.net.CameraTimeSync
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekUrlBuilder
import nl.xiro.xplorerv.net.TimeSyncLog
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.telemetry.LinkEventLog

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XiroApp

    val settings: StateFlow<AppSettings> = app.settingsRepository.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings.defaults(),
    )

    private val _settingsReady = MutableStateFlow(false)
    val settingsReady: StateFlow<Boolean> = _settingsReady.asStateFlow()

    val wifi: StateFlow<WifiSnapshot> = app.networkManager.snapshot

    private val _bundleText = MutableStateFlow<String?>(null)
    val bundleText: StateFlow<String?> = _bundleText.asStateFlow()
    private val _bundleBusy = MutableStateFlow(false)
    val bundleBusy: StateFlow<Boolean> = _bundleBusy.asStateFlow()
    private val _saveError = MutableStateFlow<String?>(null)
    val saveError: StateFlow<String?> = _saveError.asStateFlow()

    fun exportUnifiedLog(gpsRedacted: Boolean = true, onReady: (String) -> Unit = {}) {
        if (_bundleBusy.value) return
        viewModelScope.launch {
            _bundleBusy.value = true
            val current = app.settingsRepository.settings.let {
                runCatching { it.first() }.getOrDefault(settings.value)
            }
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    nl.xiro.xplorerv.diag.UnifiedLogExport.collect(
                        app,
                        current,
                        gpsRedacted = current.gpsRedacted,
                    )
                }.getOrElse { error ->
                    "=== Crashlog ===\n" +
                        (nl.xiro.xplorerv.diag.CrashLogStore.readSanitized(app) ?: UiCopy.t("Geen crashlog.", "No crash log.")) +
                        "\n\nbundleError=${error.javaClass.name}: ${error.message ?: "—"}"
                }
            }
            _bundleText.value = text
            _bundleBusy.value = false
            onReady(text)
        }
    }

    fun exportDiagnosticBundle(gpsRedacted: Boolean = true) {
        if (_bundleBusy.value) return
        viewModelScope.launch {
            _bundleBusy.value = true
            val current = app.settingsRepository.settings.let {
                runCatching { it.first() }.getOrDefault(settings.value)
            }
            _bundleText.value = withContext(Dispatchers.IO) {
                runCatching { DiagnosticBundle.collect(app, current, gpsRedacted = gpsRedacted) }
                    .getOrElse { error ->
                        "=== Crashlog ===\n" +
                            (nl.xiro.xplorerv.diag.CrashLogStore.readSanitized(app) ?: UiCopy.t("Geen crashlog.", "No crash log.")) +
                            "\n\nbundleError=${error.javaClass.name}: ${error.message ?: "—"}"
                    }
            }
            _bundleBusy.value = false
        }
    }

    init {
        viewModelScope.launch {
            app.settingsRepository.settings.collect { current ->
                app.localeController.update(current.language)
                withContext(Dispatchers.IO) {
                    app.networkManager.start(current.autoBindDroneWifi)
                    app.networkManager.updateAutoBind(current.autoBindDroneWifi)
                    app.networkManager.updateTargets(current.cameraIp, current.flightControllerIp, current.repeaterIp)
                    app.udp6800Listener.updateAllowedSenders(current.cameraIp, current.flightControllerIp, current.repeaterIp)
                    app.networkManager.updateWifiLock(app.flightWifiLock.snapshot())
                }
                _settingsReady.value = true
            }
        }
        viewModelScope.launch {
            watchCameraAndSyncTime()
        }
        viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                withContext(Dispatchers.IO) {
                    runCatching { app.networkManager.refresh() }
                }
            }
        }
    }

    fun refreshWifi() {
        viewModelScope.launch(Dispatchers.IO) {
            app.networkManager.refresh()
        }
    }

    fun resetImageDefaults() {
        viewModelScope.launch {
            val result = app.settingsRepository.resetImageDefaults()
            if (result.isFailure) {
                val message = UiCopy.t(
                    "Beeldstandaard herstellen mislukt: ${result.exceptionOrNull()?.message ?: "onbekend"}",
                    "Resetting image defaults failed: ${result.exceptionOrNull()?.message ?: "unknown"}",
                )
                _saveError.value = message
                LinkEventLog.record("settings", "drop", message)
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
                }
            } else {
                _saveError.value = null
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val result = app.settingsRepository.update(transform)
            if (result.isFailure) {
                val message = UiCopy.t(
                    "Instelling opslaan mislukt: ${result.exceptionOrNull()?.message ?: "onbekend"}",
                    "Saving the setting failed: ${result.exceptionOrNull()?.message ?: "unknown"}",
                )
                _saveError.value = message
                LinkEventLog.record("settings", "drop", message)
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
                }
            } else {
                _saveError.value = null
            }
        }
    }

    fun updateAlertSettings(
        autoSyncDateTime: Boolean? = null,
        batteryVibrateEnabled: Boolean? = null,
        batterySoundEnabled: Boolean? = null,
    ) {
        updateSettings { current ->
            current.copy(
                autoSyncDateTime = autoSyncDateTime ?: current.autoSyncDateTime,
                batteryVibrateEnabled = batteryVibrateEnabled ?: current.batteryVibrateEnabled,
                batterySoundEnabled = batterySoundEnabled ?: current.batterySoundEnabled,
            )
        }
    }

    fun setLanguage(language: AppLanguage) {
        app.localeController.update(language)
        updateSettings { it.copy(language = language) }
    }

    fun chooseAppMode(mode: nl.xiro.xplorerv.data.AppMode) {
        updateSettings { it.copy(appMode = mode, hasChosenAppMode = true) }
    }

    fun setAppMode(mode: nl.xiro.xplorerv.data.AppMode) {
        updateSettings { current ->
            current.copy(appMode = mode, hasChosenAppMode = true)
        }
    }

    fun rememberCameraFirmware(version: String) {
        val trimmed = version.trim()
        if (trimmed.isEmpty()) return
        updateSettings { current ->
            if (current.lastSeenCameraFirmware == trimmed) current
            else current.copy(lastSeenCameraFirmware = trimmed)
        }
    }

    fun saveManualFirmware(device: FirmwareDevice, version: String) {
        val trimmed = version.trim()
        updateSettings { current ->
            when (device) {
                FirmwareDevice.FLIGHT_CONTROLLER -> current.copy(manualFcFirmware = trimmed)
                FirmwareDevice.GIMBAL -> current.copy(manualGimbalFirmware = trimmed)
                FirmwareDevice.RANGE_EXTENDER -> current.copy(manualExtenderFirmware = trimmed)
                FirmwareDevice.CAMERA -> current
            }
        }
    }

    fun refreshCameraFirmware() {
        viewModelScope.launch {
            val current = runCatching { app.settingsRepository.settings.first() }
                .getOrDefault(settings.value)
            val url = NovatekUrlBuilder.commandUrl(current.cameraIp, NovatekCommands.VERSION)
            val result = withContext(Dispatchers.IO) {
                app.httpClient.get(url, current.requestTimeoutMs)
            }
            val parsed = result.body?.let { nl.xiro.xplorerv.net.NovatekXmlParser.parse(it) }
            val firmware = parsed?.commands?.firstOrNull { it.cmd == "3012" }?.stringValue
                ?: parsed?.commands?.firstOrNull()?.stringValue
            if (!firmware.isNullOrBlank()) {
                rememberCameraFirmware(firmware)
            }
        }
    }

    private suspend fun watchCameraAndSyncTime() {
        while (viewModelScope.isActive) {
            if (app.sdDownloadActive.get() || app.cameraHttpGate.arePollsPaused || app.recordingActive.get()) {
                delay(nl.xiro.xplorerv.net.CameraPollPolicy.APP_CAMERA_WATCH_MS)
                continue
            }
            val current = runCatching { app.settingsRepository.settings.first() }
                .getOrDefault(settings.value)
            val url = NovatekUrlBuilder.commandUrl(current.cameraIp, NovatekCommands.VERSION)
            val result = withContext(Dispatchers.IO) {
                app.httpClient.get(url, current.requestTimeoutMs)
            }
            val reachable = result.error == null && result.code != null
            if (!reachable) {
                app.timeSyncGate.onCameraUnreachable()
            } else if (app.timeSyncGate.onCameraReachable(current.autoSyncDateTime)) {
                val sync = withContext(Dispatchers.IO) {
                    CameraTimeSync.sync(app.httpClient, current)
                }
                TimeSyncLog.last = sync
                LinkEventLog.record(
                    "http",
                    if (sync.ok) "reconnect" else "drop",
                    "tijd-sync: ${sync.message}",
                )
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, sync.message, Toast.LENGTH_SHORT).show()
                }
            }
            delay(nl.xiro.xplorerv.net.CameraPollPolicy.APP_CAMERA_WATCH_MS)
        }
    }
}
