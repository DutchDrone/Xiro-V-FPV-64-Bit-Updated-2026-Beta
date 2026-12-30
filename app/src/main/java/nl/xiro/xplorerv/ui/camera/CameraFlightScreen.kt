package nl.xiro.xplorerv.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import nl.xiro.xplorerv.net.AdaptiveStreamStore
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.AppMode
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.ui.AppModeCopy
import nl.xiro.xplorerv.net.MovieBitratePresets
import nl.xiro.xplorerv.net.NovatekCameraWrites
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.RecordCapacity
import nl.xiro.xplorerv.net.SettingValueFormat
import nl.xiro.xplorerv.net.StreamQuickPresets
import nl.xiro.xplorerv.ui.AppViewModel
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.InfoIconButton
import nl.xiro.xplorerv.ui.components.OptionChipRow
import nl.xiro.xplorerv.ui.components.SettingInfos
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import nl.xiro.xplorerv.ui.fpv.SharpeningLevel
import nl.xiro.xplorerv.ui.theme.TextMuted

@Composable
fun CameraFlightScreen(
    settings: AppSettings,
    viewModel: CameraViewModel = viewModel(),
    appViewModel: AppViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(settings.cameraIp) {
        viewModel.refreshFlightStatus(settings)
    }
    val dutch = UiLanguage.dutch
    val videoPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.MOVIE_SIZE)?.toString()
    val photoPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.CAPTURE_SIZE)?.toString()
    val flickerPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.ANTI_FLICKER)?.toString()
    val zoomPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.DIGITAL_ZOOM)?.toString()
    val evPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.MOVIE_EV)?.toString()
    val hdrPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.MOVIE_HDR)?.toString()
    val isoPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.ISO)?.toString()
    val wbPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.WHITE_BALANCE)?.toString()
    val sharpnessPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.SHARPNESS)?.toString()
    val meteringPar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.METERING)?.toString()
    val liveSizePar = FpvHudFormat.statusPar(state.statusChips, NovatekCommands.LIVE_SIZE)?.toString()
    val bitrate = state.movieBitrateKb
    val videoLabel = SettingValueFormat.video(videoPar)
    val photoLabel = SettingValueFormat.photoSize(photoPar)
    val bitrateLabel = SettingValueFormat.bitrateWithRate(bitrate)
    val flickerLabel = SettingValueFormat.flicker(flickerPar, dutch)
    val zoomLabel = SettingValueFormat.cameraZoom(zoomPar)
    val sharpening = SharpeningLevel.fromStorage(settings.sharpening)
    val sharpenLabel = SettingValueFormat.sharpening(sharpening, dutch)
    val adaptive by AdaptiveStreamStore.snapshot.collectAsStateWithLifecycle()
    val streamLabel = buildString {
        append(SettingValueFormat.streamPreset(settings.streamPreset, adaptive.rung, dutch))
        liveSizePar?.let { append(" · 2010=$it") }
        val declaredKb = state.liveBitrateKb
            ?: StreamQuickPresets.byId(settings.streamPreset)?.liveBitrateKbps
            ?: adaptive.rung.bitrateKbps.takeIf { settings.streamPreset == "auto" }
        declaredKb?.let { append(" · 2014=$it") }
    }
    val remaining = RecordCapacity.remainingEstimateLabel(state.freeSdBytes, bitrate)
    fun badge(cmd: Int): String? = state.syncRows.firstOrNull { it.cmd == cmd }?.badge()
    val simple = settings.appMode.simple
    fun parLabel(par: String?): String = par?.let { "par=$it" } ?: "—"
    fun evLabel(par: String?): String {
        val rgov = when (par) {
            "0" -> "+2.0?"
            "1" -> "+1.7?"
            "2" -> "+1.3?"
            "3" -> "+1.0?"
            "4" -> "+0.7?"
            "5" -> "+0.3?"
            "6" -> "0.0"
            "7" -> "-0.3?"
            "8" -> "-0.7?"
            "9" -> "-1.0?"
            "10" -> "-1.3?"
            "11" -> "-1.7?"
            "12" -> "-2.0?"
            else -> null
        }
        return if (par == null) "—" else if (rgov != null) "par=$par · $rgov EV" else "par=$par"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("camera-flight-list"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            Text(stringResource(R.string.tab_camera), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(R.string.gallery_free, FpvHudFormat.compactSd(state.freeSdBytes)) +
                    " · " + stringResource(R.string.sd_remaining, remaining),
                color = TextMuted,
                modifier = Modifier.testTag("camera-sd-remaining"),
            )
        }
        if (simple) {
            item(key = "simple-hint") {
                Text(AppModeCopy.cameraSimpleHint(dutch), color = TextMuted, modifier = Modifier.testTag("camera-simple-hint"))
            }
        } else {
            item(key = "sync") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BigOutlinedButton(
                        stringResource(R.string.camera_sync),
                        { viewModel.syncCameraSettings(settings) },
                        modifier = Modifier.testTag("camera-sync"),
                    )
                    InfoIconButton(SettingInfos.sync(dutch), "camera-sync")
                }
                state.syncNote?.let { note ->
                    Text(note, color = TextMuted, modifier = Modifier.testTag("camera-sync-note"))
                }
            }
        }
        item(key = "note") {
            val note = listOfNotNull(state.capabilityNote, state.extraVerifyNote).distinct().joinToString("\n")
            if (note.isNotBlank()) {
                Text(note, color = TextMuted, modifier = Modifier.testTag("camera-capability-note"))
            }
        }
        item(key = "ev") {
            OptionChipRow(
                label = UiCopy.t("Belichting (EV)", "Exposure (EV)", dutch),
                value = evLabel(evPar),
                options = (0..12).map { it.toString() to evLabel(it.toString()) },
                selectedId = evPar,
                tag = "camera-ev",
                info = SettingInfos.ev(dutch),
                syncBadge = badge(NovatekCommands.MOVIE_EV),
                onSelect = { par ->
                    viewModel.runCommand(settings, NovatekCommands.MOVIE_EV, par = par)
                    viewModel.refreshFlightStatus(settings)
                },
            )
        }
        item(key = "hdr") {
            OptionChipRow(
                label = "HDR/WDR",
                value = when (hdrPar) {
                    "0" -> UiCopy.t("uit · par=0", "off · par=0", dutch)
                    "1" -> UiCopy.t("aan · par=1", "on · par=1", dutch)
                    else -> parLabel(hdrPar)
                },
                options = listOf(
                    "0" to UiCopy.t("Uit", "Off", dutch),
                    "1" to UiCopy.t("Aan", "On", dutch),
                ),
                selectedId = hdrPar,
                tag = "camera-hdr",
                info = SettingInfos.hdr(dutch),
                syncBadge = badge(NovatekCommands.MOVIE_HDR),
                onSelect = { par ->
                    viewModel.runCommand(settings, NovatekCommands.MOVIE_HDR, par = par)
                    viewModel.refreshFlightStatus(settings)
                },
            )
        }
        item(key = "stream") {
            OptionChipRow(
                label = stringResource(R.string.opt_stream_preset),
                value = streamLabel,
                options = listOf("auto" to stringResource(R.string.fpv_quick_auto)) + StreamQuickPresets.ALL.map { preset ->
                    preset.id to when (preset.id) {
                        "range" -> stringResource(R.string.fpv_quick_range)
                        "sharp" -> stringResource(R.string.fpv_quick_sharp)
                        else -> stringResource(R.string.fpv_quick_balanced)
                    }
                },
                selectedId = settings.streamPreset,
                tag = "camera-stream",
                info = SettingInfos.stream(dutch),
                syncBadge = badge(NovatekCommands.LIVE_SIZE),
                onSelect = { id ->
                    appViewModel.updateSettings { it.copy(streamPreset = id) }
                    if (id != "auto") {
                        val preset = StreamQuickPresets.ALL.first { it.id == id }
                        viewModel.changeLiveStream(
                            settings,
                            preset.liveSizePar,
                            preset.liveBitrateKbps,
                            preset.fallbackLiveSizePar,
                        )
                    }
                },
            )
        }
        item(key = "photo-shutter") {
            BigOutlinedButton(
                UiCopy.t("Foto maken", "Take photo", dutch),
                { viewModel.takePhoto(settings) },
                modifier = Modifier.testTag("camera-photo-shutter"),
            )
        }
        if (!simple) {
            item(key = "photo-auto") {
                OptionChipRow(
                    label = UiCopy.t("Experimentele 3001-wissel", "Experimental 3001 switch", dutch),
                    value = SettingValueFormat.onOff(settings.photoAutoModeSwitch, dutch),
                    options = listOf(
                        "on" to stringResource(R.string.value_on),
                        "off" to stringResource(R.string.value_off),
                    ),
                    selectedId = if (settings.photoAutoModeSwitch) "on" else "off",
                    tag = "camera-photo-auto",
                    info = SettingInfos.photoAutoModeSwitch(dutch),
                    onSelect = { appViewModel.updateSettings { current -> current.copy(photoAutoModeSwitch = it == "on") } },
                )
            }
            item(key = "photo-polarity") {
                OptionChipRow(
                    label = UiCopy.t("3001-polariteit (0/1)", "3001 polarity (0/1)", dutch),
                    value = UiCopy.t("foto-par=${settings.photoModePar}", "photo par=${settings.photoModePar}", dutch),
                    options = listOf(
                        "0" to UiCopy.t("0 = foto", "0 = photo", dutch),
                        "1" to UiCopy.t("1 = foto", "1 = photo", dutch),
                    ),
                    selectedId = settings.photoModePar,
                    tag = "camera-photo-polarity",
                    info = SettingInfos.photoModePolarity(dutch),
                    onSelect = { appViewModel.updateSettings { current -> current.copy(photoModePar = it) } },
                )
            }
        }
        item(key = "photo") {
            OptionChipRow(
                label = stringResource(R.string.opt_photo_size),
                value = photoLabel,
                options = NovatekCameraWrites.PHOTO_SIZE_PRESETS.map { it to "par=$it" },
                selectedId = photoPar,
                tag = "camera-photo-size",
                info = SettingInfos.photo(dutch),
                syncBadge = badge(NovatekCommands.CAPTURE_SIZE),
                onSelect = { par ->
                    viewModel.runCommand(settings, NovatekCommands.CAPTURE_SIZE, par = par)
                    viewModel.refreshFlightStatus(settings)
                },
            )
        }
        item(key = "video") {
            OptionChipRow(
                label = stringResource(R.string.opt_video),
                value = videoLabel,
                options = listOf(
                    "0" to stringResource(R.string.video_1080p30),
                    "1" to stringResource(R.string.video_720p60),
                    "2" to stringResource(R.string.video_720p30),
                    "3" to stringResource(R.string.video_480p120),
                ),
                selectedId = videoPar,
                tag = "camera-video",
                info = SettingInfos.video(dutch),
                syncBadge = badge(NovatekCommands.MOVIE_SIZE),
                onSelect = { par ->
                    viewModel.runCommand(settings, NovatekCommands.MOVIE_SIZE, par = par)
                    viewModel.refreshFlightStatus(settings)
                },
            )
        }
        if (!simple) {
            item(key = "iso") {
                OptionChipRow(
                    label = UiCopy.t("ISO (par onbevestigd op HW)", "ISO (par unconfirmed on HW)", dutch),
                    value = parLabel(isoPar),
                    options = (0..4).map { it.toString() to "par=$it" },
                    selectedId = isoPar,
                    tag = "camera-iso",
                    info = SettingInfos.iso(dutch),
                    syncBadge = badge(NovatekCommands.ISO),
                    onSelect = { par ->
                        viewModel.runCommand(settings, NovatekCommands.ISO, par = par)
                        viewModel.refreshFlightStatus(settings)
                    },
                )
            }
            item(key = "wb") {
                OptionChipRow(
                    label = UiCopy.t("Witbalans", "White balance", dutch),
                    value = parLabel(wbPar),
                    options = (0..4).map { it.toString() to "par=$it" },
                    selectedId = wbPar,
                    tag = "camera-wb",
                    info = SettingInfos.pro(NovatekCommands.WHITE_BALANCE, dutch),
                    syncBadge = badge(NovatekCommands.WHITE_BALANCE),
                    onSelect = { par ->
                        viewModel.runCommand(settings, NovatekCommands.WHITE_BALANCE, par = par)
                        viewModel.refreshFlightStatus(settings)
                    },
                )
            }
            item(key = "hw-sharpness") {
                OptionChipRow(
                    label = UiCopy.t("Camerascherpte (2033)", "Camera sharpness (2033)", dutch),
                    value = parLabel(sharpnessPar),
                    options = (0..2).map { it.toString() to "par=$it" },
                    selectedId = sharpnessPar,
                    tag = "camera-hw-sharpness",
                    info = SettingInfos.pro(NovatekCommands.SHARPNESS, dutch),
                    syncBadge = badge(NovatekCommands.SHARPNESS),
                    onSelect = { par ->
                        viewModel.runCommand(settings, NovatekCommands.SHARPNESS, par = par)
                        viewModel.refreshFlightStatus(settings)
                    },
                )
            }
            item(key = "metering") {
                OptionChipRow(
                    label = UiCopy.t("Lichtmeting", "Metering", dutch),
                    value = parLabel(meteringPar),
                    options = (0..2).map { it.toString() to "par=$it" },
                    selectedId = meteringPar,
                    tag = "camera-metering",
                    info = SettingInfos.pro(NovatekCommands.METERING, dutch),
                    syncBadge = badge(NovatekCommands.METERING),
                    onSelect = { par ->
                        viewModel.runCommand(settings, NovatekCommands.METERING, par = par)
                        viewModel.refreshFlightStatus(settings)
                    },
                )
            }
            item(key = "bitrate") {
                OptionChipRow(
                    label = stringResource(R.string.opt_bitrate),
                    value = bitrateLabel,
                    options = MovieBitratePresets.ALL.map { it.kbPerSec to SettingValueFormat.bitrate(it.kbPerSec) },
                    selectedId = bitrate,
                    tag = "camera-bitrate",
                    info = SettingInfos.bitrate(dutch),
                    syncBadge = badge(NovatekCommands.MOVIE_BITRATE_2013),
                    onSelect = { kb ->
                        viewModel.runCommand(settings, NovatekCommands.MOVIE_BITRATE_2013, str = kb)
                        viewModel.refreshFlightStatus(settings)
                    },
                )
            }
            item(key = "flicker") {
                OptionChipRow(
                    label = stringResource(R.string.opt_flicker),
                    value = flickerLabel,
                    options = listOf(
                        "0" to SettingValueFormat.flicker("0", dutch),
                        "1" to SettingValueFormat.flicker("1", dutch),
                    ),
                    selectedId = flickerPar,
                    tag = "camera-flicker",
                    info = SettingInfos.flicker(dutch),
                    syncBadge = badge(NovatekCommands.ANTI_FLICKER),
                    onSelect = { par ->
                        viewModel.runCommand(settings, NovatekCommands.ANTI_FLICKER, par = par)
                        viewModel.refreshFlightStatus(settings)
                    },
                )
            }
            item(key = "sharpen") {
                OptionChipRow(
                    label = stringResource(R.string.opt_sharpening),
                    value = sharpenLabel,
                    options = listOf(
                        "off" to SettingValueFormat.sharpening(SharpeningLevel.OFF, dutch),
                        "low" to SettingValueFormat.sharpening(SharpeningLevel.LOW, dutch),
                        "medium" to SettingValueFormat.sharpening(SharpeningLevel.MEDIUM, dutch),
                    ),
                    selectedId = sharpening.storageValue,
                    tag = "camera-sharpening",
                    info = SettingInfos.sharpening(dutch),
                    onSelect = { value -> appViewModel.updateSettings { it.copy(sharpening = value) } },
                )
            }
        }
        if (simple) {
            item(key = "simple-time-sync") {
                OptionChipRow(
                    label = stringResource(R.string.more_auto_time_sync),
                    value = SettingValueFormat.timeSync(settings.autoSyncDateTime, dutch),
                    options = listOf("on" to stringResource(R.string.value_on), "off" to stringResource(R.string.value_off)),
                    selectedId = if (settings.autoSyncDateTime) "on" else "off",
                    tag = "camera-time-sync",
                    info = SettingInfos.timeSync(dutch),
                    onSelect = { appViewModel.updateAlertSettings(autoSyncDateTime = it == "on") },
                )
            }
            item(key = "switch-advanced") {
                Text(
                    AppModeCopy.switchToAdvanced(dutch),
                    color = TextMuted,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .testTag("camera-switch-advanced"),
                )
                BigOutlinedButton(
                    AppModeCopy.advancedTitle(dutch),
                    { appViewModel.setAppMode(AppMode.ADVANCED) },
                    modifier = Modifier.testTag("camera-switch-advanced-button"),
                )
            }
        } else {
            item(key = "zoom") {
                OptionChipRow(
                    label = stringResource(R.string.opt_camera_zoom),
                    value = zoomLabel,
                    options = listOf("0" to "1.0×", "1" to "2.0×", "2" to "3.0×", "3" to "4.0×"),
                    selectedId = zoomPar,
                    tag = "camera-zoom",
                    info = SettingInfos.cameraZoom(dutch),
                    syncBadge = badge(NovatekCommands.DIGITAL_ZOOM),
                    onSelect = { par ->
                        viewModel.runCommand(settings, NovatekCommands.DIGITAL_ZOOM, par = par)
                        viewModel.refreshFlightStatus(settings)
                    },
                )
            }
        }
    }
}
