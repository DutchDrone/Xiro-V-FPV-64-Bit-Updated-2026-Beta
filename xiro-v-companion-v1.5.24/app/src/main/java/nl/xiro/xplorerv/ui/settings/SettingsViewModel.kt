package nl.xiro.xplorerv.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.data.SettingsValidation
import nl.xiro.xplorerv.data.SettingsValidator

data class SettingsFormState(
    val cameraIp: String = AppSettings.Defaults.CAMERA_IP,
    val flightControllerIp: String = AppSettings.Defaults.FLIGHT_CONTROLLER_IP,
    val repeaterIp: String = AppSettings.Defaults.REPEATER_IP,
    val rtspUrl: String = AppSettings.Defaults.RTSP_URL,
    val rtspTransport: RtspTransport = RtspTransport.AUTO,
    val timeoutRaw: String = AppSettings.Defaults.REQUEST_TIMEOUT_MS.toString(),
    val autoBind: Boolean = true,
    val autoSyncDateTime: Boolean = true,
    val heartbeatEnabled: Boolean = false,
    val batteryVibrateEnabled: Boolean = true,
    val batterySoundEnabled: Boolean = true,
    val probeFourKRepeater: Boolean = false,
    val probeTcp7088: Boolean = false,
    val sharpening: String = "off",
    val validation: SettingsValidation = SettingsValidation(),
    val savedMessage: String? = null,
    val loaded: Boolean = false,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XiroApp
    private val _form = MutableStateFlow(SettingsFormState())
    val form: StateFlow<SettingsFormState> = _form.asStateFlow()
    private var latestSettings: AppSettings = AppSettings.defaults()

    init {
        viewModelScope.launch {
            app.settingsRepository.settings.collect { settings ->
                latestSettings = settings
                if (!_form.value.loaded) {
                    _form.value = settings.toForm()
                }
            }
        }
    }

    fun update(transform: (SettingsFormState) -> SettingsFormState) {
        _form.value = transform(_form.value).copy(savedMessage = null)
    }

    fun applyPreset(ip: String) {
        update {
            it.copy(
                cameraIp = ip,
                rtspUrl = "rtsp://$ip:554/xxx.mov",
            )
        }
    }

    fun save() {
        val current = _form.value
        val validation = SettingsValidator.validate(
            current.cameraIp,
            current.flightControllerIp,
            current.repeaterIp,
            current.rtspUrl,
            current.timeoutRaw,
            dutch = app.localeController.isDutch(),
        )
        if (!validation.isValid) {
            _form.value = current.copy(
                validation = validation,
                savedMessage = app.localeController.getString(nl.xiro.xplorerv.R.string.settings_check_fields),
            )
            return
        }
        viewModelScope.launch {
            val previous = runCatching { app.settingsRepository.settings.first() }.getOrDefault(latestSettings)
            val settings = previous.copy(
                cameraIp = current.cameraIp.trim(),
                flightControllerIp = current.flightControllerIp.trim(),
                repeaterIp = current.repeaterIp.trim(),
                rtspUrl = current.rtspUrl.trim(),
                rtspTransport = current.rtspTransport,
                requestTimeoutMs = SettingsValidator.parseTimeoutMs(current.timeoutRaw)!!,
                autoBindDroneWifi = current.autoBind,
                autoSyncDateTime = current.autoSyncDateTime,
                heartbeatEnabled = current.heartbeatEnabled,
                batteryVibrateEnabled = current.batteryVibrateEnabled,
                batterySoundEnabled = current.batterySoundEnabled,
                heartbeatIntervalMs = AppSettings.Defaults.HEARTBEAT_INTERVAL_MS,
                probeFourKRepeater = current.probeFourKRepeater,
                probeTcp7088 = current.probeTcp7088,
                sharpening = current.sharpening,
            )
            app.settingsRepository.save(settings)
            app.networkManager.updateAutoBind(settings.autoBindDroneWifi)
            _form.value = current.copy(
                validation = SettingsValidation(),
                savedMessage = app.localeController.getString(nl.xiro.xplorerv.R.string.settings_saved),
            )
        }
    }

    fun restoreDefaults() {
        viewModelScope.launch {
            app.settingsRepository.restoreDefaults()
            app.networkManager.updateAutoBind(true)
            _form.value = AppSettings.defaults().toForm().copy(
                savedMessage = app.localeController.getString(nl.xiro.xplorerv.R.string.settings_restored),
            )
        }
    }

    private fun AppSettings.toForm() = SettingsFormState(
        cameraIp = cameraIp,
        flightControllerIp = flightControllerIp,
        repeaterIp = repeaterIp,
        rtspUrl = rtspUrl,
        rtspTransport = rtspTransport,
        timeoutRaw = requestTimeoutMs.toString(),
        autoBind = autoBindDroneWifi,
        autoSyncDateTime = autoSyncDateTime,
        heartbeatEnabled = heartbeatEnabled,
        batteryVibrateEnabled = batteryVibrateEnabled,
        batterySoundEnabled = batterySoundEnabled,
        probeFourKRepeater = probeFourKRepeater,
        probeTcp7088 = probeTcp7088,
        sharpening = sharpening,
        loaded = true,
    )
}
