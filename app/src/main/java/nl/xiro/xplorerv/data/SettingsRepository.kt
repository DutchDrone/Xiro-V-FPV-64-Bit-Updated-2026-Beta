package nl.xiro.xplorerv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "xiro_v_settings",
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val cameraIp = stringPreferencesKey("camera_ip")
        val flightIp = stringPreferencesKey("flight_ip")
        val repeaterIp = stringPreferencesKey("repeater_ip")
        val rtspUrl = stringPreferencesKey("rtsp_url")
        val rtspTransport = stringPreferencesKey("rtsp_transport")
        val rtspTransportMode = stringPreferencesKey("rtsp_transport_mode")
        val timeoutMs = intPreferencesKey("timeout_ms")
        val autoBind = booleanPreferencesKey("auto_bind_wifi")
        val autoSyncDateTime = booleanPreferencesKey("auto_sync_datetime")
        val heartbeatEnabled = booleanPreferencesKey("heartbeat_enabled")
        val heartbeatIntervalMs = intPreferencesKey("heartbeat_interval_ms")
        val probeFourKRepeater = booleanPreferencesKey("probe_fourk_repeater")
        val probeTcp7088 = booleanPreferencesKey("probe_tcp_7088")
        val batteryVibrate = booleanPreferencesKey("battery_vibrate")
        val batterySound = booleanPreferencesKey("battery_sound")
        val language = stringPreferencesKey("app_language")
        val lastSeenCameraFirmware = stringPreferencesKey("last_seen_camera_firmware")
        val manualFcFirmware = stringPreferencesKey("manual_fc_firmware")
        val manualGimbalFirmware = stringPreferencesKey("manual_gimbal_firmware")
        val manualExtenderFirmware = stringPreferencesKey("manual_extender_firmware")
        val sharpening = stringPreferencesKey("preview_sharpening")
        val streamStatsVisible = booleanPreferencesKey("stream_stats_visible")
        val crosshairEnabled = booleanPreferencesKey("crosshair_enabled")
        val detectionEnabled = booleanPreferencesKey("detection_enabled")
        val gpsMasked = booleanPreferencesKey("gps_masked")
        val gpsRedacted = booleanPreferencesKey("gps_redacted")
        val liveRefreshEnabled = booleanPreferencesKey("live_refresh_enabled")
        val bufferPreset = stringPreferencesKey("rtsp_buffer_preset")
        val streamPreset = stringPreferencesKey("stream_quick_preset")
        val voiceAlertsEnabled = booleanPreferencesKey("voice_alerts_enabled")
        val voiceName = stringPreferencesKey("voice_name")
        val voiceVolumePct = intPreferencesKey("voice_volume_pct")
        val voiceSpeechRate = floatPreferencesKey("voice_speech_rate")
        val hitBoxColor = stringPreferencesKey("hitbox_color")
        val hitBoxBoxStyle = stringPreferencesKey("hitbox_box_style")
        val hitBoxStroke = stringPreferencesKey("hitbox_stroke")
        val hitBoxLabelMode = stringPreferencesKey("hitbox_label_mode")
        val hitBoxCenterDot = booleanPreferencesKey("hitbox_center_dot")
        val hitBoxConfidencePct = intPreferencesKey("hitbox_confidence_pct")
        val hitBoxCategory = stringPreferencesKey("hitbox_category")
        val hitBoxMaxBoxes = intPreferencesKey("hitbox_max_boxes")
        val hitBoxFps = stringPreferencesKey("hitbox_fps")
        val hitBoxPersonAlert = booleanPreferencesKey("hitbox_person_alert")
        val hitBoxTapHighlight = booleanPreferencesKey("hitbox_tap_highlight")
        val hitBoxSteerArrow = booleanPreferencesKey("hitbox_steer_arrow")
        val hitBoxModel = stringPreferencesKey("hitbox_model")
        val streamAlertBeep = booleanPreferencesKey("stream_alert_beep")
        val streamAlertVibrate = booleanPreferencesKey("stream_alert_vibrate")
        val appMode = stringPreferencesKey("app_mode")
        val hasChosenAppMode = booleanPreferencesKey("has_chosen_app_mode")
        val provenRtspTransport = stringPreferencesKey("proven_rtsp_transport")
        val streamPresetMigratedV1519 = booleanPreferencesKey("stream_preset_migrated_v1519")
        val photoAutoModeSwitch = booleanPreferencesKey("photo_auto_mode_switch")
        val photoModePar = stringPreferencesKey("photo_mode_par")
        val decoderLowLatency = booleanPreferencesKey("decoder_low_latency")
        val photoAutoModeSwitchMigratedV1521 = booleanPreferencesKey("photo_auto_mode_switch_migrated_v1521")
        val wifiLowLatencyLock = booleanPreferencesKey("wifi_low_latency_lock")
        val showWifiHudBadge = booleanPreferencesKey("show_wifi_hud_badge")
        val customLiveBitrateMbps = floatPreferencesKey("custom_live_bitrate_mbps")
        val liveEdgeCatchUpMs = intPreferencesKey("live_edge_catch_up_ms")
        val wifiTuningMigratedV1522 = booleanPreferencesKey("wifi_tuning_migrated_v1522")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        SettingsValidator.sanitize(
            AppSettings(
                cameraIp = prefs[Keys.cameraIp] ?: AppSettings.Defaults.CAMERA_IP,
                flightControllerIp = prefs[Keys.flightIp] ?: AppSettings.Defaults.FLIGHT_CONTROLLER_IP,
                repeaterIp = prefs[Keys.repeaterIp] ?: AppSettings.Defaults.REPEATER_IP,
                rtspUrl = prefs[Keys.rtspUrl] ?: AppSettings.Defaults.RTSP_URL,
                rtspTransport = RtspTransport.fromStorage(
                    prefs[Keys.rtspTransportMode] ?: prefs[Keys.rtspTransport],
                ),
                requestTimeoutMs = prefs[Keys.timeoutMs] ?: AppSettings.Defaults.REQUEST_TIMEOUT_MS,
                autoBindDroneWifi = prefs[Keys.autoBind] ?: true,
                autoSyncDateTime = prefs[Keys.autoSyncDateTime] ?: true,
                heartbeatEnabled = prefs[Keys.heartbeatEnabled] ?: false,
                batteryVibrateEnabled = prefs[Keys.batteryVibrate] ?: true,
                batterySoundEnabled = prefs[Keys.batterySound] ?: true,
                heartbeatIntervalMs = prefs[Keys.heartbeatIntervalMs]
                    ?: AppSettings.Defaults.HEARTBEAT_INTERVAL_MS,
                probeFourKRepeater = prefs[Keys.probeFourKRepeater] ?: false,
                probeTcp7088 = prefs[Keys.probeTcp7088] ?: false,
                language = AppLanguage.fromStorage(prefs[Keys.language]),
                lastSeenCameraFirmware = prefs[Keys.lastSeenCameraFirmware].orEmpty(),
                manualFcFirmware = prefs[Keys.manualFcFirmware].orEmpty(),
                manualGimbalFirmware = prefs[Keys.manualGimbalFirmware].orEmpty(),
                manualExtenderFirmware = prefs[Keys.manualExtenderFirmware].orEmpty(),
                sharpening = prefs[Keys.sharpening] ?: "off",
                streamStatsVisible = prefs[Keys.streamStatsVisible] ?: true,
                crosshairEnabled = prefs[Keys.crosshairEnabled] ?: false,
                detectionEnabled = prefs[Keys.detectionEnabled] ?: false,
                gpsMasked = prefs[Keys.gpsMasked] ?: true,
                gpsRedacted = prefs[Keys.gpsRedacted] ?: true,
                liveRefreshEnabled = prefs[Keys.liveRefreshEnabled] ?: true,
                bufferPreset = prefs[Keys.bufferPreset] ?: "balanced",
                streamPreset = prefs[Keys.streamPreset] ?: "sharp",
                voiceAlertsEnabled = prefs[Keys.voiceAlertsEnabled] ?: true,
                voiceName = prefs[Keys.voiceName].orEmpty(),
                voiceVolumePct = prefs[Keys.voiceVolumePct] ?: 80,
                voiceSpeechRate = prefs[Keys.voiceSpeechRate] ?: 0.90f,
                hitBoxColor = prefs[Keys.hitBoxColor] ?: "green",
                hitBoxBoxStyle = prefs[Keys.hitBoxBoxStyle] ?: "full",
                hitBoxStroke = prefs[Keys.hitBoxStroke] ?: "normal",
                hitBoxLabelMode = prefs[Keys.hitBoxLabelMode] ?: "name_pct",
                hitBoxCenterDot = prefs[Keys.hitBoxCenterDot] ?: false,
                hitBoxConfidencePct = prefs[Keys.hitBoxConfidencePct] ?: 50,
                hitBoxCategory = prefs[Keys.hitBoxCategory] ?: "all",
                hitBoxMaxBoxes = prefs[Keys.hitBoxMaxBoxes] ?: 5,
                hitBoxFps = prefs[Keys.hitBoxFps] ?: "normal",
                hitBoxPersonAlert = prefs[Keys.hitBoxPersonAlert] ?: false,
                hitBoxTapHighlight = prefs[Keys.hitBoxTapHighlight] ?: true,
                hitBoxSteerArrow = prefs[Keys.hitBoxSteerArrow] ?: true,
                hitBoxModel = prefs[Keys.hitBoxModel] ?: "lite0",
                streamAlertBeepEnabled = prefs[Keys.streamAlertBeep] ?: true,
                streamAlertVibrateEnabled = prefs[Keys.streamAlertVibrate] ?: true,
                appMode = AppMode.fromStorage(prefs[Keys.appMode]),
                hasChosenAppMode = prefs[Keys.hasChosenAppMode] ?: false,
                photoAutoModeSwitch = prefs[Keys.photoAutoModeSwitch] ?: false,
                photoModePar = prefs[Keys.photoModePar] ?: "0",
                decoderLowLatency = prefs[Keys.decoderLowLatency] ?: false,
                wifiLowLatencyLock = prefs[Keys.wifiLowLatencyLock] ?: true,
                showWifiHudBadge = prefs[Keys.showWifiHudBadge] ?: true,
                customLiveBitrateMbps = (prefs[Keys.customLiveBitrateMbps]
                    ?: nl.xiro.xplorerv.net.LiveStreamBitrate.DEFAULT_MBPS.toFloat()).toDouble(),
                liveEdgeCatchUpMs = prefs[Keys.liveEdgeCatchUpMs]
                    ?: nl.xiro.xplorerv.net.LiveEdgeThreshold.DEFAULT_MS,
            ),
        )
    }

    suspend fun save(settings: AppSettings) {
        val clean = SettingsValidator.sanitize(settings)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.cameraIp] = clean.cameraIp
            prefs[Keys.flightIp] = clean.flightControllerIp
            prefs[Keys.repeaterIp] = clean.repeaterIp
            prefs[Keys.rtspUrl] = clean.rtspUrl
            prefs[Keys.rtspTransport] = clean.rtspTransport.storageValue
            prefs[Keys.rtspTransportMode] = clean.rtspTransport.storageValue
            prefs[Keys.timeoutMs] = clean.requestTimeoutMs
            prefs[Keys.autoBind] = clean.autoBindDroneWifi
            prefs[Keys.autoSyncDateTime] = clean.autoSyncDateTime
            prefs[Keys.heartbeatEnabled] = clean.heartbeatEnabled
            prefs[Keys.heartbeatIntervalMs] = clean.heartbeatIntervalMs
            prefs[Keys.probeFourKRepeater] = clean.probeFourKRepeater
            prefs[Keys.probeTcp7088] = clean.probeTcp7088
            prefs[Keys.batteryVibrate] = clean.batteryVibrateEnabled
            prefs[Keys.batterySound] = clean.batterySoundEnabled
            prefs[Keys.language] = clean.language.storageValue
            prefs[Keys.lastSeenCameraFirmware] = clean.lastSeenCameraFirmware
            prefs[Keys.manualFcFirmware] = clean.manualFcFirmware
            prefs[Keys.manualGimbalFirmware] = clean.manualGimbalFirmware
            prefs[Keys.manualExtenderFirmware] = clean.manualExtenderFirmware
            prefs[Keys.sharpening] = clean.sharpening
            prefs[Keys.streamStatsVisible] = clean.streamStatsVisible
            prefs[Keys.crosshairEnabled] = clean.crosshairEnabled
            prefs[Keys.detectionEnabled] = clean.detectionEnabled
            prefs[Keys.gpsMasked] = clean.gpsMasked
            prefs[Keys.gpsRedacted] = clean.gpsRedacted
            prefs[Keys.liveRefreshEnabled] = clean.liveRefreshEnabled
            prefs[Keys.bufferPreset] = clean.bufferPreset
            prefs[Keys.streamPreset] = clean.streamPreset
            prefs[Keys.voiceAlertsEnabled] = clean.voiceAlertsEnabled
            prefs[Keys.voiceName] = clean.voiceName
            prefs[Keys.voiceVolumePct] = clean.voiceVolumePct
            prefs[Keys.voiceSpeechRate] = clean.voiceSpeechRate
            prefs[Keys.hitBoxColor] = clean.hitBoxColor
            prefs[Keys.hitBoxBoxStyle] = clean.hitBoxBoxStyle
            prefs[Keys.hitBoxStroke] = clean.hitBoxStroke
            prefs[Keys.hitBoxLabelMode] = clean.hitBoxLabelMode
            prefs[Keys.hitBoxCenterDot] = clean.hitBoxCenterDot
            prefs[Keys.hitBoxConfidencePct] = clean.hitBoxConfidencePct
            prefs[Keys.hitBoxCategory] = clean.hitBoxCategory
            prefs[Keys.hitBoxMaxBoxes] = clean.hitBoxMaxBoxes
            prefs[Keys.hitBoxFps] = clean.hitBoxFps
            prefs[Keys.hitBoxPersonAlert] = clean.hitBoxPersonAlert
            prefs[Keys.hitBoxTapHighlight] = clean.hitBoxTapHighlight
            prefs[Keys.hitBoxSteerArrow] = clean.hitBoxSteerArrow
            prefs[Keys.hitBoxModel] = clean.hitBoxModel
            prefs[Keys.streamAlertBeep] = clean.streamAlertBeepEnabled
            prefs[Keys.streamAlertVibrate] = clean.streamAlertVibrateEnabled
            prefs[Keys.appMode] = clean.appMode.storageValue
            prefs[Keys.hasChosenAppMode] = clean.hasChosenAppMode
            prefs[Keys.photoAutoModeSwitch] = clean.photoAutoModeSwitch
            prefs[Keys.photoModePar] = clean.photoModePar
            prefs[Keys.decoderLowLatency] = clean.decoderLowLatency
            prefs[Keys.wifiLowLatencyLock] = clean.wifiLowLatencyLock
            prefs[Keys.showWifiHudBadge] = clean.showWifiHudBadge
            prefs[Keys.customLiveBitrateMbps] = clean.customLiveBitrateMbps.toFloat()
            prefs[Keys.liveEdgeCatchUpMs] = clean.liveEdgeCatchUpMs
        }
    }

    suspend fun update(transform: (AppSettings) -> AppSettings): Result<AppSettings> {
        return runCatching {
            val current = settings.first()
            val next = SettingsValidator.sanitize(transform(current))
            save(next)
            next
        }
    }

    suspend fun resetImageDefaults(): Result<AppSettings> {
        return update { ImageDefaultsReset.apply(it) }
    }

    suspend fun migrateWifiTuningV1522() {
        context.settingsDataStore.edit { prefs ->
            if (prefs[Keys.wifiTuningMigratedV1522] == true) return@edit
            if (prefs[Keys.rtspTransportMode] == null) {
                prefs[Keys.rtspTransportMode] = prefs[Keys.rtspTransport] ?: RtspTransport.AUTO.storageValue
            }
            if (prefs[Keys.wifiLowLatencyLock] == null) prefs[Keys.wifiLowLatencyLock] = true
            if (prefs[Keys.showWifiHudBadge] == null) prefs[Keys.showWifiHudBadge] = true
            if (prefs[Keys.liveEdgeCatchUpMs] == null) {
                prefs[Keys.liveEdgeCatchUpMs] = nl.xiro.xplorerv.net.LiveEdgeThreshold.DEFAULT_MS
            }
            prefs[Keys.wifiTuningMigratedV1522] = true
        }
    }

    suspend fun migratePhotoAutoSwitchV1521() {
        context.settingsDataStore.edit { prefs ->
            if (prefs[Keys.photoAutoModeSwitchMigratedV1521] == true) return@edit
            prefs[Keys.photoAutoModeSwitch] = false
            prefs[Keys.photoAutoModeSwitchMigratedV1521] = true
        }
    }

    suspend fun migrateStreamPresetV1519() {
        context.settingsDataStore.edit { prefs ->
            if (prefs[Keys.streamPresetMigratedV1519] == true) return@edit
            val stored = prefs[Keys.streamPreset]
            if (stored == null || stored == "balanced") {
                prefs[Keys.streamPreset] = "sharp"
            }
            prefs[Keys.streamPresetMigratedV1519] = true
        }
    }

    suspend fun provenTransport(fingerprint: String): String? {
        val raw = context.settingsDataStore.data.first()[Keys.provenRtspTransport]
        return nl.xiro.xplorerv.net.ProvenRtspTransportStore.proven(raw, fingerprint)
    }

    suspend fun rememberProvenTransport(fingerprint: String, transport: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.provenRtspTransport]
            prefs[Keys.provenRtspTransport] = nl.xiro.xplorerv.net.ProvenRtspTransportStore.remember(
                current,
                fingerprint,
                transport,
            )
        }
    }

    suspend fun restoreDefaults() {
        val current = runCatching { settings.first() }.getOrNull()
        save(
            AppSettings.defaults().copy(
                language = current?.language ?: AppLanguage.SYSTEM,
                lastSeenCameraFirmware = current?.lastSeenCameraFirmware.orEmpty(),
                manualFcFirmware = current?.manualFcFirmware.orEmpty(),
                manualGimbalFirmware = current?.manualGimbalFirmware.orEmpty(),
                manualExtenderFirmware = current?.manualExtenderFirmware.orEmpty(),
                sharpening = "off",
                streamStatsVisible = true,
                crosshairEnabled = current?.crosshairEnabled ?: false,
                detectionEnabled = false,
                gpsMasked = true,
                gpsRedacted = true,
                liveRefreshEnabled = current?.liveRefreshEnabled ?: true,
                bufferPreset = "balanced",
                streamPreset = "sharp",
                voiceAlertsEnabled = current?.voiceAlertsEnabled ?: true,
                voiceName = current?.voiceName.orEmpty(),
                voiceVolumePct = current?.voiceVolumePct ?: 80,
                voiceSpeechRate = current?.voiceSpeechRate ?: 0.90f,
                hitBoxColor = "green",
                hitBoxBoxStyle = "full",
                hitBoxStroke = "normal",
                hitBoxLabelMode = "name_pct",
                hitBoxCenterDot = false,
                hitBoxConfidencePct = 50,
                hitBoxCategory = "all",
                hitBoxMaxBoxes = 5,
                hitBoxFps = "normal",
                hitBoxPersonAlert = false,
                hitBoxTapHighlight = true,
                hitBoxSteerArrow = true,
                hitBoxModel = "lite0",
                streamAlertBeepEnabled = true,
                streamAlertVibrateEnabled = true,
                appMode = current?.appMode ?: AppMode.SIMPLE,
                hasChosenAppMode = current?.hasChosenAppMode ?: false,
            ),
        )
    }
}
