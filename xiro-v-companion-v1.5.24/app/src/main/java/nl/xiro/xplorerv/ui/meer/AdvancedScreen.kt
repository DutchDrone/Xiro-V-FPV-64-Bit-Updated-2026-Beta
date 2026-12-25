package nl.xiro.xplorerv.ui.meer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.diag.CrashLogStore
import nl.xiro.xplorerv.net.BufferPreset
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.SettingValueFormat
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.ui.AppViewModel
import nl.xiro.xplorerv.ui.camera.CameraScreen
import nl.xiro.xplorerv.ui.camera.CameraViewModel
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.InfoIconButton
import nl.xiro.xplorerv.ui.components.OptionChipRow
import nl.xiro.xplorerv.ui.components.OptionNavRow
import nl.xiro.xplorerv.ui.components.OptionSectionHeader
import nl.xiro.xplorerv.ui.components.OptionSliderRow
import nl.xiro.xplorerv.ui.components.OptionValueRow
import nl.xiro.xplorerv.ui.components.SettingInfos
import nl.xiro.xplorerv.ui.components.SectionCard
import nl.xiro.xplorerv.ui.diagnose.DiagnoseScreen
import nl.xiro.xplorerv.ui.fpv.FpvViewModel
import nl.xiro.xplorerv.ui.settings.SettingsScreen
import nl.xiro.xplorerv.ui.telemetry.TelemetryScreen
import nl.xiro.xplorerv.ui.theme.TextMuted

private enum class AdvancedPane {
    Home,
    System,
    CameraTech,
    Settings,
    Diagnose,
    Telemetry,
}

@Composable
fun AdvancedScreen(
    settings: AppSettings,
    wifi: WifiSnapshot,
    onRefreshWifi: () -> Unit,
    onOpenFpv: () -> Unit,
    onBack: () -> Unit,
    appViewModel: AppViewModel = viewModel(),
    cameraViewModel: CameraViewModel = viewModel(),
    fpvViewModel: FpvViewModel = viewModel(),
) {
    var pane by remember { mutableStateOf(AdvancedPane.Home) }
    var resetOpen by remember { mutableStateOf(false) }
    var crashOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val cameraState by cameraViewModel.state.collectAsStateWithLifecycle()
    val fpvState by fpvViewModel.state.collectAsStateWithLifecycle()
    val bundleBusy by appViewModel.bundleBusy.collectAsStateWithLifecycle()
    val dutch = UiLanguage.dutch
    LaunchedEffect(settings.cameraIp) {
        cameraViewModel.refreshFlightStatus(settings)
    }
    when (pane) {
        AdvancedPane.System -> {
            BackHandler { pane = AdvancedPane.Home }
            SystemInfoScreen(
                settings = settings,
                liveCameraFirmware = settings.lastSeenCameraFirmware.takeIf { it.isNotBlank() },
                onBack = { pane = AdvancedPane.Home },
                appViewModel = appViewModel,
            )
            return
        }
        AdvancedPane.CameraTech -> {
            BackHandler { pane = AdvancedPane.Home }
            Column(Modifier.fillMaxSize()) {
                BigOutlinedButton(stringResource(R.string.system_info_back), { pane = AdvancedPane.Home }, modifier = Modifier.padding(16.dp))
                CameraScreen(settings, cameraViewModel)
            }
            return
        }
        AdvancedPane.Settings -> {
            BackHandler { pane = AdvancedPane.Home }
            Column(Modifier.fillMaxSize()) {
                BigOutlinedButton(stringResource(R.string.system_info_back), { pane = AdvancedPane.Home }, modifier = Modifier.padding(16.dp))
                SettingsScreen()
            }
            return
        }
        AdvancedPane.Diagnose -> {
            BackHandler { pane = AdvancedPane.Home }
            Column(Modifier.fillMaxSize()) {
                BigOutlinedButton(stringResource(R.string.system_info_back), { pane = AdvancedPane.Home }, modifier = Modifier.padding(16.dp))
                DiagnoseScreen(settings, wifi, onRefreshWifi, onOpenFpv)
            }
            return
        }
        AdvancedPane.Telemetry -> {
            BackHandler { pane = AdvancedPane.Home }
            Column(Modifier.fillMaxSize()) {
                BigOutlinedButton(stringResource(R.string.system_info_back), { pane = AdvancedPane.Home }, modifier = Modifier.padding(16.dp))
                TelemetryScreen(settings)
            }
            return
        }
        AdvancedPane.Home -> Unit
    }

    var crash by remember { mutableStateOf<String?>(null) }
    val bundle by appViewModel.bundleText.collectAsStateWithLifecycle()
    val buffer = BufferPreset.fromStorage(settings.bufferPreset)
    fun badge(cmd: Int): String? = cameraState.syncRows.firstOrNull { it.cmd == cmd }?.badge()
    val app = context.applicationContext as XiroApp
    var voices by remember { mutableStateOf(emptyList<nl.xiro.xplorerv.voice.VoiceCandidate>()) }
    var volumePct by remember(settings.voiceVolumePct) { mutableIntStateOf(settings.voiceVolumePct) }
    var speechRate by remember(settings.voiceSpeechRate) { mutableFloatStateOf(settings.voiceSpeechRate) }
    var positionRevealed by remember { mutableStateOf(false) }
    var revealedFix by remember { mutableStateOf<nl.xiro.xplorerv.gps.LastKnownFix?>(null) }
    var flightEntries by remember { mutableStateOf(emptyList<nl.xiro.xplorerv.gps.FlightLogEntry>()) }
    var liveBitrateSlider by remember(settings.customLiveBitrateMbps) {
        mutableFloatStateOf(settings.customLiveBitrateMbps.toFloat())
    }
    var liveEdgeSlider by remember(settings.liveEdgeCatchUpMs) {
        mutableFloatStateOf(settings.liveEdgeCatchUpMs.toFloat())
    }
    LaunchedEffect(Unit) {
        crash = withContext(Dispatchers.IO) { CrashLogStore.read(context) }
        flightEntries = withContext(Dispatchers.IO) { app.flightLog.readAll() }
    }
    DisposableEffect(Unit) {
        onDispose {
            app.gpsStore.hide()
            positionRevealed = false
            revealedFix = null
        }
    }
    val scope = rememberCoroutineScope()
    fun loadVoices() {
        scope.launch {
            voices = withContext(Dispatchers.IO) {
                runCatching { app.voiceAlerts.availableVoices(dutch) }.getOrDefault(emptyList())
            }
        }
    }

    if (resetOpen) {
        BackHandler { resetOpen = false }
        AlertDialog(
            onDismissRequest = { resetOpen = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        appViewModel.resetImageDefaults()
                        resetOpen = false
                    },
                    modifier = Modifier.testTag("advanced-reset-confirm"),
                ) { Text(stringResource(R.string.reset_image_defaults_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { resetOpen = false }, modifier = Modifier.testTag("advanced-reset-cancel")) {
                    Text(stringResource(R.string.reset_image_defaults_no))
                }
            },
            title = { Text(stringResource(R.string.reset_image_defaults)) },
            text = { Text(stringResource(R.string.reset_image_defaults_confirm)) },
            modifier = Modifier.testTag("advanced-reset-dialog"),
        )
    }
    val crashText = crash
    if (crashOpen && crashText != null) {
        BackHandler { crashOpen = false }
        AlertDialog(
            onDismissRequest = { crashOpen = false },
            confirmButton = {
                TextButton(onClick = { crashOpen = false }) { Text(stringResource(R.string.info_close)) }
            },
            title = { Text(stringResource(R.string.advanced_crash_log)) },
            text = { Text(crashText, modifier = Modifier.testTag("advanced-crash-viewer")) },
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(16.dp)
            .testTag("advanced-home"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "back") { BigOutlinedButton(stringResource(R.string.system_info_back), onBack) }
        item(key = "title") { Text(stringResource(R.string.options_advanced), style = MaterialTheme.typography.headlineMedium) }
        item(key = "unified-export") {
            val shareTitle = stringResource(R.string.export_unified_share_title)
            val shareChooser = stringResource(R.string.export_unified_share_chooser)
            SectionCard(
                title = stringResource(R.string.export_unified_title),
                modifier = Modifier.testTag("advanced-unified-export"),
            ) {
                Text(
                    stringResource(R.string.export_unified_note),
                    color = TextMuted,
                    modifier = Modifier.testTag("advanced-unified-export-note"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BigOutlinedButton(
                        stringResource(R.string.export_copy_all),
                        onClick = {
                            appViewModel.exportUnifiedLog(gpsRedacted = settings.gpsRedacted) { text ->
                                nl.xiro.xplorerv.diag.UnifiedLogShare.copyToClipboard(context, text, shareTitle)
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("advanced-copy-all"),
                        enabled = !bundleBusy,
                    )
                    BigOutlinedButton(
                        stringResource(R.string.export_share_all),
                        onClick = {
                            appViewModel.exportUnifiedLog(gpsRedacted = settings.gpsRedacted) { text ->
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        nl.xiro.xplorerv.diag.UnifiedLogShare.writeExportFile(context, text)
                                    }
                                    nl.xiro.xplorerv.diag.UnifiedLogShare.shareFile(context, file, shareTitle, shareChooser)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("advanced-share-all"),
                        enabled = !bundleBusy,
                    )
                }
                BigOutlinedButton(
                    text = if (fpvState.captureListening) {
                        stringResource(R.string.fpv_capture_stop)
                    } else {
                        stringResource(R.string.fpv_capture_start)
                    },
                    onClick = { fpvViewModel.toggleCapture(settings) },
                    modifier = Modifier.testTag("advanced-passive-capture"),
                )
                if (bundleBusy) {
                    Text(
                        stringResource(R.string.export_unified_busy),
                        color = TextMuted,
                        modifier = Modifier.testTag("advanced-unified-export-busy"),
                    )
                }
            }
        }
        item(key = "sync") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BigOutlinedButton(
                    stringResource(R.string.camera_sync),
                    { cameraViewModel.syncCameraSettings(settings) },
                    modifier = Modifier.testTag("advanced-sync"),
                )
                InfoIconButton(SettingInfos.sync(dutch), "advanced-sync")
            }
            cameraState.syncNote?.let { Text(it, color = TextMuted) }
        }
        item(key = "nav-header") {
            OptionSectionHeader(if (dutch) "Diagnose en systeem" else "Diagnostics and system", "advanced-section-nav")
        }
        item(key = "system") {
            OptionNavRow(
                stringResource(R.string.system_info_row),
                "system-info-row",
                subtitle = if (dutch) "Firmware, opslag en app-versie." else "Firmware, storage, and app version.",
                onClick = { pane = AdvancedPane.System },
            )
        }
        item(key = "camera-tech") {
            OptionNavRow(
                stringResource(R.string.advanced_camera_tech),
                "advanced-camera-tech",
                subtitle = if (dutch) "Ruwe camera-commando’s en XML." else "Raw camera commands and XML.",
                onClick = { pane = AdvancedPane.CameraTech },
            )
        }
        item(key = "settings") {
            OptionNavRow(
                stringResource(R.string.more_settings),
                "advanced-settings",
                subtitle = if (dutch) "IP-adressen, RTSP-URL en time-outs." else "IP addresses, RTSP URL, and timeouts.",
                onClick = { pane = AdvancedPane.Settings },
            )
        }
        item(key = "diagnose") {
            OptionNavRow(
                stringResource(R.string.more_diagnose),
                "advanced-diagnose",
                subtitle = if (dutch) "Wifi, poorten, bundel en live streamcijfers." else "Wi-Fi, ports, bundle, and live stream numbers.",
                onClick = { pane = AdvancedPane.Diagnose },
            )
        }
        item(key = "telemetry") {
            OptionNavRow(
                stringResource(R.string.tab_telemetry),
                "advanced-telemetry",
                subtitle = if (dutch) "Passieve FC-frames. Geen schrijfacties." else "Passive FC frames. No writes.",
                onClick = { pane = AdvancedPane.Telemetry },
            )
        }
        item(key = "calibration") { CalibrationCard() }
        item(key = "wifi-tuning-header") {
            OptionSectionHeader(if (dutch) "Wi-Fi Tuning" else "Wi-Fi Tuning", "advanced-section-wifi-tuning")
        }
        item(key = "wifi-tuning-transport") {
            OptionChipRow(
                label = stringResource(R.string.settings_rtsp_transport),
                value = settings.rtspTransportMode.label(dutch),
                options = listOf(
                    RtspTransport.AUTO.storageValue to "Auto",
                    RtspTransport.UDP.storageValue to "UDP",
                    RtspTransport.TCP.storageValue to "TCP",
                ),
                selectedId = settings.rtspTransportMode.storageValue,
                tag = "wifi-tuning-transport",
                info = SettingInfos.transport(dutch),
                subtitle = if (dutch) {
                    "Auto start UDP en valt na ~2,5 s terug op TCP. UDP blijft puur UDP; TCP is de stabiele keuze."
                } else {
                    "Auto starts on UDP and falls back to TCP after ~2.5 s. UDP stays pure UDP; TCP is the steadier choice."
                },
                onSelect = { value ->
                    appViewModel.updateSettings { it.copy(rtspTransport = RtspTransport.fromStorage(value)) }
                },
            )
        }
        item(key = "wifi-tuning-lock") {
            OptionChipRow(
                label = if (dutch) "Low-latency Wi-Fi-lock" else "Low-latency Wi-Fi lock",
                value = nl.xiro.xplorerv.net.WifiRadarFormat.lockPill(
                    wifi.wifiLockAcquired,
                    settings.wifiLowLatencyLock,
                    dutch,
                ) + " · " + nl.xiro.xplorerv.net.WifiRadarFormat.bindPill(wifi.wifiBound || wifi.processBound, dutch),
                options = listOf("on" to stringResource(R.string.value_on), "off" to stringResource(R.string.value_off)),
                selectedId = if (settings.wifiLowLatencyLock) "on" else "off",
                tag = "wifi-tuning-lock",
                subtitle = if (dutch) {
                    "Houdt de Wi-Fi-radio wakker tijdens FPV en zet droneverkeer vast op dit Wi-Fi-netwerk."
                } else {
                    "Keeps the Wi-Fi radio awake during FPV and pins drone traffic to this Wi-Fi network."
                },
                onSelect = { appViewModel.updateSettings { current -> current.copy(wifiLowLatencyLock = it == "on") } },
            )
        }
        item(key = "wifi-tuning-radar") {
            OptionValueRow(
                label = if (dutch) "Live Wi-Fi-radar" else "Live Wi-Fi radar",
                value = nl.xiro.xplorerv.net.WifiRadarFormat.hudBadge(wifi.rssiDbm, wifi.channel) +
                    " · " + nl.xiro.xplorerv.net.WifiRadarFormat.mbps(wifi.linkSpeedMbps) +
                    " · " + nl.xiro.xplorerv.net.WifiRadarFormat.quality(wifi.rssiDbm, dutch),
                tag = "wifi-tuning-radar",
                subtitle = if (dutch) {
                    "Toont RSSI, linksnelheid en kanaal. Ontbrekende meting blijft — dBm."
                } else {
                    "Shows RSSI, link speed, and channel. A missing sample stays — dBm."
                },
            )
        }
        item(key = "wifi-tuning-hud-badge") {
            OptionChipRow(
                label = if (dutch) "Wi-Fi-badge in Fly-HUD" else "Wi-Fi badge in Fly HUD",
                value = SettingValueFormat.onOff(settings.showWifiHudBadge, dutch),
                options = listOf("on" to stringResource(R.string.value_on), "off" to stringResource(R.string.value_off)),
                selectedId = if (settings.showWifiHudBadge) "on" else "off",
                tag = "wifi-tuning-hud-badge",
                subtitle = if (dutch) {
                    "Compact −58 dBm · ch 6 in de Fly-HUD. Standaard aan in Geavanceerd, uit in Simpel."
                } else {
                    "Compact −58 dBm · ch 6 in the Fly HUD. Default on in Advanced, off in Simple."
                },
                onSelect = { appViewModel.updateSettings { current -> current.copy(showWifiHudBadge = it == "on") } },
            )
        }
        item(key = "wifi-tuning-bitrate") {
            OptionSliderRow(
                label = if (dutch) "Live-streambitrate" else "Live-stream bitrate",
                value = nl.xiro.xplorerv.net.LiveStreamBitrate.label(liveBitrateSlider.toDouble(), dutch),
                sliderValue = liveBitrateSlider,
                valueRange = nl.xiro.xplorerv.net.LiveStreamBitrate.MIN_MBPS.toFloat()..
                    nl.xiro.xplorerv.net.LiveStreamBitrate.MAX_MBPS.toFloat(),
                steps = 21,
                tag = "wifi-tuning-bitrate",
                subtitle = if (dutch) {
                    "Alleen live FPV-stream (cmd=2014). Wijzigt nooit de SD-opnamekwaliteit."
                } else {
                    "Live FPV stream only (cmd=2014). Never changes SD recording quality."
                },
                onValueChange = { liveBitrateSlider = it },
            )
        }
        item(key = "wifi-tuning-bitrate-apply") {
            BigOutlinedButton(
                text = if (dutch) {
                    "Bitrate toepassen · cmd=2014 ${nl.xiro.xplorerv.net.LiveStreamBitrate.kbps(liveBitrateSlider.toDouble())} KB/s"
                } else {
                    "Apply bitrate · cmd=2014 ${nl.xiro.xplorerv.net.LiveStreamBitrate.kbps(liveBitrateSlider.toDouble())} KB/s"
                },
                onClick = {
                    val mbps = nl.xiro.xplorerv.net.LiveStreamBitrate.sanitizeMbps(liveBitrateSlider.toDouble())
                    val kbps = nl.xiro.xplorerv.net.LiveStreamBitrate.kbpsString(mbps)
                    appViewModel.updateSettings { it.copy(customLiveBitrateMbps = mbps) }
                    cameraViewModel.changeLiveStream(settings, liveSizePar = null, liveBitrateKbps = kbps)
                },
                modifier = Modifier.testTag("wifi-tuning-bitrate-apply"),
            )
        }
        item(key = "wifi-tuning-live-edge") {
            OptionSliderRow(
                label = if (dutch) "Live-edge drempel" else "Live-edge threshold",
                value = "${nl.xiro.xplorerv.net.LiveEdgeThreshold.sanitize(liveEdgeSlider.toInt())} ms",
                sliderValue = liveEdgeSlider,
                valueRange = nl.xiro.xplorerv.net.LiveEdgeThreshold.MIN_MS.toFloat()..
                    nl.xiro.xplorerv.net.LiveEdgeThreshold.MAX_MS.toFloat(),
                steps = 12,
                tag = "wifi-tuning-live-edge",
                subtitle = if (dutch) {
                    "Lager is dichter bij live, hoger is vloeiender. Standaard 800 ms."
                } else {
                    "Lower stays closer to live, higher is smoother. Default 800 ms."
                },
                onValueChange = { liveEdgeSlider = it },
                onValueChangeFinished = {
                    val ms = nl.xiro.xplorerv.net.LiveEdgeThreshold.sanitize(liveEdgeSlider.toInt())
                    liveEdgeSlider = ms.toFloat()
                    appViewModel.updateSettings { it.copy(liveEdgeCatchUpMs = ms) }
                },
            )
        }
        item(key = "stream-header") {
            OptionSectionHeader(if (dutch) "Live stream" else "Live stream", "advanced-section-stream")
        }
        item(key = "buffer") {
            OptionChipRow(
                label = stringResource(R.string.opt_buffer),
                value = SettingValueFormat.buffer(buffer),
                options = BufferPreset.entries.map {
                    it.storageValue to "${it.storageValue.replaceFirstChar(Char::uppercase)} · ${SettingValueFormat.buffer(it)}"
                },
                selectedId = buffer.storageValue,
                tag = "advanced-buffer",
                info = SettingInfos.buffer(dutch),
                onSelect = { value -> appViewModel.updateSettings { it.copy(bufferPreset = value) } },
            )
        }
        item(key = "low-latency") {
            OptionChipRow(
                label = if (dutch) "Low-latency decoder" else "Low-latency decoder",
                value = SettingValueFormat.onOff(settings.decoderLowLatency, dutch),
                options = listOf("on" to stringResource(R.string.value_on), "off" to stringResource(R.string.value_off)),
                selectedId = if (settings.decoderLowLatency) "on" else "off",
                tag = "advanced-low-latency",
                info = SettingInfos.lowLatencyDecoder(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(decoderLowLatency = it == "on") } },
            )
        }
        item(key = "adaptive-stream") {
            OptionValueRow(
                label = if (dutch) "Adaptieve stream" else "Adaptive stream",
                value = if (settings.streamPreset == "auto") {
                    if (dutch) "Auto aan" else "Auto on"
                } else {
                    if (dutch) "Alleen bij Auto" else "Auto only"
                },
                tag = "advanced-adaptive-stream",
                info = SettingInfos.adaptiveStream(dutch),
            )
        }
        item(key = "photo-header") {
            OptionSectionHeader(if (dutch) "Foto" else "Photo", "advanced-section-photo")
        }
        item(key = "photo-auto") {
            OptionChipRow(
                label = if (dutch) "Experimentele 3001-wissel" else "Experimental 3001 switch",
                value = SettingValueFormat.onOff(settings.photoAutoModeSwitch, dutch),
                options = listOf("on" to stringResource(R.string.value_on), "off" to stringResource(R.string.value_off)),
                selectedId = if (settings.photoAutoModeSwitch) "on" else "off",
                tag = "advanced-photo-auto",
                info = SettingInfos.photoAutoModeSwitch(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(photoAutoModeSwitch = it == "on") } },
            )
        }
        item(key = "photo-polarity") {
            OptionChipRow(
                label = if (dutch) "3001-polariteit (0/1)" else "3001 polarity (0/1)",
                value = if (dutch) "foto-par=${settings.photoModePar}" else "photo par=${settings.photoModePar}",
                options = listOf(
                    "0" to if (dutch) "0 = foto" else "0 = photo",
                    "1" to if (dutch) "1 = foto" else "1 = photo",
                ),
                selectedId = settings.photoModePar,
                tag = "advanced-photo-polarity",
                info = SettingInfos.photoModePolarity(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(photoModePar = it) } },
            )
        }
        item(key = "camera-header") {
            OptionSectionHeader(if (dutch) "Camera" else "Camera", "advanced-section-camera")
        }
        item(key = "time-sync") {
            OptionChipRow(
                label = stringResource(R.string.more_auto_time_sync),
                value = SettingValueFormat.timeSync(settings.autoSyncDateTime, dutch),
                options = listOf("on" to stringResource(R.string.value_on), "off" to stringResource(R.string.value_off)),
                selectedId = if (settings.autoSyncDateTime) "on" else "off",
                tag = "advanced-time-sync",
                info = SettingInfos.timeSync(dutch),
                onSelect = { appViewModel.updateAlertSettings(autoSyncDateTime = it == "on") },
            )
        }
        item(key = "gps-redacted") {
            OptionChipRow(
                label = stringResource(R.string.export_redacted),
                value = SettingValueFormat.onOff(settings.gpsRedacted, dutch),
                options = listOf("on" to stringResource(R.string.value_on), "off" to stringResource(R.string.value_off)),
                selectedId = if (settings.gpsRedacted) "on" else "off",
                tag = "advanced-gps-redacted",
                info = SettingInfos.gpsRedact(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(gpsRedacted = it == "on") } },
            )
        }
        item(key = "keep-alive") {
            OptionValueRow(
                label = stringResource(R.string.opt_keep_alive),
                value = SettingValueFormat.keepAlive(dutch),
                tag = "advanced-keep-alive",
                info = SettingInfos.keepAlive(dutch),
            )
        }
        item(key = "voice-title") {
            OptionSectionHeader(stringResource(R.string.advanced_voice), "advanced-section-voice")
        }
        item(key = "voice-pick") {
            OptionChipRow(
                label = stringResource(R.string.advanced_voice_pick),
                value = settings.voiceName.ifBlank { if (dutch) "Automatisch" else "Automatic" },
                options = (listOf("" to if (dutch) "Automatisch" else "Automatic") + voices.take(8).map { it.name to it.name }),
                selectedId = settings.voiceName,
                tag = "advanced-voice-pick",
                info = SettingInfos.voiceAlerts(dutch),
                onSelect = { name ->
                    loadVoices()
                    appViewModel.updateSettings { current -> current.copy(voiceName = name) }
                },
            )
        }
        item(key = "voice-load") {
            BigOutlinedButton(
                if (dutch) "Stemmen laden" else "Load voices",
                { loadVoices() },
                modifier = Modifier.testTag("advanced-voice-load"),
            )
        }
        item(key = "voice-volume") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.advanced_voice_volume), modifier = Modifier.weight(1f))
                InfoIconButton(SettingInfos.voiceVolume(dutch), "advanced-voice-volume")
                nl.xiro.xplorerv.ui.components.OptionValuePill("$volumePct%", "advanced-voice-volume-value")
            }
            Text(SettingInfos.voiceVolume(dutch).line(), color = TextMuted)
            Slider(
                value = volumePct.toFloat(),
                onValueChange = { volumePct = it.toInt().coerceIn(0, 100) },
                onValueChangeFinished = {
                    appViewModel.updateSettings { it.copy(voiceVolumePct = volumePct) }
                },
                valueRange = 0f..100f,
                modifier = Modifier.testTag("advanced-voice-volume"),
            )
        }
        item(key = "voice-rate") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.advanced_voice_rate), modifier = Modifier.weight(1f))
                InfoIconButton(SettingInfos.voiceRate(dutch), "advanced-voice-rate")
                nl.xiro.xplorerv.ui.components.OptionValuePill(
                    String.format(java.util.Locale.US, "%.2f", speechRate),
                    "advanced-voice-rate-value",
                )
            }
            Text(SettingInfos.voiceRate(dutch).line(), color = TextMuted)
            Slider(
                value = speechRate,
                onValueChange = { speechRate = it.coerceIn(0.60f, 1.30f) },
                onValueChangeFinished = {
                    appViewModel.updateSettings { it.copy(voiceSpeechRate = speechRate) }
                },
                valueRange = 0.60f..1.30f,
                modifier = Modifier.testTag("advanced-voice-rate"),
            )
        }
        item(key = "voice-test") {
            BigOutlinedButton(
                stringResource(R.string.advanced_voice_test),
                {
                    loadVoices()
                    app.voiceAlerts.test(settings, dutch)
                },
                modifier = Modifier.testTag("advanced-voice-test"),
            )
        }
        item(key = "flight-log-title") {
            OptionSectionHeader(stringResource(R.string.advanced_flight_log), "advanced-section-flight-log")
        }
        if (flightEntries.isEmpty()) {
            item(key = "flight-log-empty") {
                Text(stringResource(R.string.advanced_flight_log_empty), color = TextMuted, modifier = Modifier.testTag("advanced-flight-log-empty"))
            }
        } else {
            flightEntries.take(8).forEachIndexed { index, entry ->
                item(key = "flight-log-$index") {
                    val minutes = (entry.durationMs / 60000L).coerceAtLeast(0L)
                    val speed = entry.maxSpeedKmh?.let { String.format(java.util.Locale.US, "%.1f km/h", it) } ?: "—"
                    val battery = entry.lowestBatteryPct?.let { "$it%" } ?: "—"
                    Text(
                        "${minutes} min · SPD $speed · accu $battery · ${entry.peakAlert} · GPS ${entry.gpsLostCount} · link ${entry.linkLostCount}",
                        color = TextMuted,
                        modifier = Modifier.testTag("advanced-flight-log-$index"),
                    )
                }
            }
        }
        item(key = "last-position") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.advanced_last_position), modifier = Modifier.weight(1f))
                InfoIconButton(SettingInfos.lastPosition(dutch), "advanced-last-position")
                nl.xiro.xplorerv.ui.components.OptionValuePill(
                    if (positionRevealed) {
                        if (dutch) "Zichtbaar" else "Visible"
                    } else {
                        if (dutch) "Verborgen" else "Hidden"
                    },
                    "advanced-last-position-pill",
                )
            }
            Text(SettingInfos.lastPosition(dutch).line(), color = TextMuted)
            if (!positionRevealed) {
                Text(
                    stringResource(R.string.advanced_last_position_masked),
                    color = TextMuted,
                    modifier = Modifier
                        .clickable {
                            scope.launch {
                                revealedFix = withContext(Dispatchers.IO) { app.gpsStore.reveal() }
                                positionRevealed = revealedFix != null
                            }
                        }
                        .padding(vertical = 8.dp)
                        .testTag("advanced-reveal-position"),
                )
                TextButton(
                    onClick = {
                        scope.launch {
                            revealedFix = withContext(Dispatchers.IO) { app.gpsStore.reveal() }
                            positionRevealed = revealedFix != null
                        }
                    },
                    modifier = Modifier.testTag("advanced-reveal-position-button"),
                ) { Text(stringResource(R.string.advanced_reveal_position)) }
            } else {
                val fix = revealedFix
                val line = if (fix == null) {
                    "—"
                } else {
                    String.format(java.util.Locale.US, "%.5f, %.5f", fix.latitude, fix.longitude)
                }
                Text(line, modifier = Modifier.testTag("advanced-last-position-value"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("gps", line))
                        },
                        modifier = Modifier.testTag("advanced-copy-position"),
                    ) { Text(stringResource(R.string.advanced_copy_position)) }
                    TextButton(
                        onClick = {
                            if (fix != null) {
                                val uri = Uri.parse("geo:${fix.latitude},${fix.longitude}?q=${fix.latitude},${fix.longitude}")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            }
                        },
                        modifier = Modifier.testTag("advanced-open-maps"),
                    ) { Text(stringResource(R.string.advanced_open_maps)) }
                    TextButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { app.gpsStore.hide() }
                                revealedFix = null
                                positionRevealed = false
                            }
                        },
                        modifier = Modifier.testTag("advanced-hide-position"),
                    ) { Text(stringResource(R.string.advanced_hide_position)) }
                }
            }
        }
        item(key = "pro-title") { OptionSectionHeader(stringResource(R.string.advanced_pro_image), "advanced-section-pro") }
        listOf(
            NovatekCommands.MOVIE_EV to R.string.camera_ev,
            NovatekCommands.MOVIE_HDR to R.string.camera_hdr,
            NovatekCommands.SHARPNESS to R.string.camera_sharpness,
            NovatekCommands.ISO to R.string.camera_iso,
            NovatekCommands.WHITE_BALANCE to R.string.camera_wb,
            NovatekCommands.METERING to R.string.camera_metering,
            NovatekCommands.BURST to R.string.camera_burst,
            NovatekCommands.PHOTO_FORMAT to R.string.camera_photo_format,
        ).forEach { (cmd, title) ->
            item(key = "pro-$cmd") {
                val par = cameraState.statusChips.firstOrNull { it.startsWith("$cmd=") }?.substringAfter("=")
                val options = if (cmd == NovatekCommands.MOVIE_EV) {
                    (0..12).map { it.toString() to "par=$it" }
                } else {
                    listOf("0" to "par=0", "1" to "par=1", "2" to "par=2")
                }
                OptionChipRow(
                    label = stringResource(title),
                    value = SettingValueFormat.proImage(par),
                    options = options,
                    selectedId = par,
                    tag = "advanced-pro-$cmd",
                    info = SettingInfos.pro(cmd, dutch),
                    syncBadge = badge(cmd),
                    onSelect = { next -> cameraViewModel.runCommand(settings, cmd, par = next) },
                )
            }
        }
        item(key = "reset") {
            BigOutlinedButton(
                stringResource(R.string.reset_image_defaults),
                { resetOpen = true },
                modifier = Modifier.testTag("advanced-reset-defaults"),
            )
        }
        if (cameraState.bitrateVerifyNote != null) {
            item(key = "bitrate-note") { Text(cameraState.bitrateVerifyNote!!, color = TextMuted) }
        }
        if (cameraState.extraVerifyNote != null) {
            item(key = "extra-note") { Text(cameraState.extraVerifyNote!!, color = TextMuted) }
        }
        item(key = "adaptive-debug") {
            Text(
                nl.xiro.xplorerv.net.AdaptiveStreamStore.debugLine,
                color = TextMuted,
                modifier = Modifier.testTag("advanced-adaptive-debug"),
            )
        }
        item(key = "crash-title") { OptionSectionHeader(stringResource(R.string.advanced_crash_log), "advanced-section-crash") }
        item(key = "crash-body") {
            Text(crash ?: stringResource(R.string.advanced_crash_none), color = TextMuted, modifier = Modifier.testTag("advanced-crash-log"))
        }
        if (crashText != null) {
            item(key = "crash-view") {
                BigOutlinedButton(stringResource(R.string.crash_view), { crashOpen = true }, modifier = Modifier.testTag("advanced-crash-view"))
            }
            item(key = "crash-copy") {
                BigOutlinedButton(stringResource(R.string.copy), {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("crash", crashText))
                })
            }
        }
        item(key = "bundle") {
            BigOutlinedButton(stringResource(R.string.diagnose_bundle), {
                appViewModel.exportDiagnosticBundle(gpsRedacted = settings.gpsRedacted)
            })
        }
        if (bundle != null) {
            item(key = "bundle-text") {
                Text(bundle!!, color = TextMuted, modifier = Modifier.fillMaxWidth().testTag("advanced-bundle-text"))
            }
        }
    }
}
