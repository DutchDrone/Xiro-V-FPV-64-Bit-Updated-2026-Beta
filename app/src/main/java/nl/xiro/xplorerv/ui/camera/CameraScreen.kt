package nl.xiro.xplorerv.ui.camera

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.net.BitrateMath
import nl.xiro.xplorerv.net.MovieBitratePresets
import nl.xiro.xplorerv.net.NovatekCameraWrites
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.NovatekInterpreter
import nl.xiro.xplorerv.net.NovatekUrlBuilder
import nl.xiro.xplorerv.net.ResolutionPreset
import nl.xiro.xplorerv.ui.components.BigButton
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.HonestNote
import nl.xiro.xplorerv.ui.components.SectionCard
import nl.xiro.xplorerv.ui.theme.TextMuted

@Composable
fun CameraScreen(
    settings: AppSettings,
    viewModel: CameraViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var modePar by remember { mutableStateOf("1") }
    var customCmd by remember { mutableStateOf("3014") }
    var customPar by remember { mutableStateOf("") }
    var customStr by remember { mutableStateOf("") }
    var videoResPar by remember { mutableStateOf("1") }
    var photoResPar by remember { mutableStateOf("0") }
    var hdrPar by remember { mutableStateOf("1") }
    var evPar by remember { mutableStateOf("6") }
    var liveSizePar by remember { mutableStateOf("3") }
    var liveBitrateStr by remember { mutableStateOf(nl.xiro.xplorerv.net.StreamQuickPresets.SHARP_KBPS) }
    var movieBitrateStr by remember { mutableStateOf("1500") }
    var zoomPar by remember { mutableStateOf("0") }
    var flickerPar by remember { mutableStateOf("1") }
    var sharpnessPar by remember { mutableStateOf("0") }
    var isoPar by remember { mutableStateOf("0") }
    var wbPar by remember { mutableStateOf("0") }
    var meteringPar by remember { mutableStateOf("1") }
    var burstPar by remember { mutableStateOf("0") }
    var photoFormatPar by remember { mutableStateOf("2") }
    var proOpen by remember { mutableStateOf(false) }
    val dutch = UiLanguage.dutch

    LaunchedEffect(settings.autoSyncDateTime, settings.cameraIp) {
        viewModel.refreshPausedDownloads()
        viewModel.maybeAutoSync(settings)
        viewModel.discoverCapabilities(settings)
        viewModel.refreshCapacity(settings, movieBitrateStr)
        viewModel.refreshFlightStatus(settings)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.camera_title), style = MaterialTheme.typography.headlineMedium)
        HonestNote(stringResource(R.string.camera_http_note, settings.cameraIp))

        SectionCard(stringResource(R.string.camera_supported)) {
            BigButton(stringResource(R.string.camera_fetch_caps), { viewModel.discoverCapabilities(settings) }, enabled = !state.busy)
            if (state.capabilityNote != null) HonestNote(state.capabilityNote!!)
            val supported = state.supportedCommands
            if (supported != null) {
                if (supported.isEmpty()) {
                    HonestNote(stringResource(R.string.camera_no_cmd_list))
                } else {
                    supported.sorted().forEach { cmd ->
                        Text("$cmd · ${NovatekCommands.label(cmd, dutch)}", color = TextMuted)
                    }
                }
            }
        }

        SectionCard(stringResource(R.string.camera_info)) {
            HonestNote(stringResource(R.string.camera_info_note))
            BigButton(stringResource(R.string.camera_info_fetch), { viewModel.refreshCameraInfo(settings) }, enabled = !state.busy)
            state.infoNotes.forEach { Text(it, color = TextMuted) }
        }

        SectionCard(stringResource(R.string.camera_datetime)) {
            HonestNote(stringResource(R.string.camera_datetime_note))
            BigButton(stringResource(R.string.camera_sync_phone_time), { viewModel.syncDateTime(settings) }, enabled = !state.busy)
            if (settings.autoSyncDateTime) {
                HonestNote(stringResource(R.string.camera_auto_sync_on))
            }
            if (state.dateTimeNote != null) Text(state.dateTimeNote!!, color = TextMuted)
        }

        SectionCard(stringResource(R.string.camera_actions)) {
            BigButton(stringResource(R.string.camera_status), { viewModel.runCommand(settings, NovatekCommands.CURRENT_STATUS) }, enabled = !state.busy)
            BigButton(stringResource(R.string.camera_version), { viewModel.runCommand(settings, NovatekCommands.VERSION) }, enabled = !state.busy)
            BigButton(stringResource(R.string.camera_live_start), { viewModel.runCommand(settings, NovatekCommands.LIVE_START, par = "1") }, enabled = !state.busy)
            BigButton(stringResource(R.string.camera_photo), { viewModel.takePhoto(settings) }, enabled = !state.busy)
            BigButton(
                stringResource(R.string.camera_photo_in_movie),
                { viewModel.runCommand(settings, NovatekCommands.PHOTO_IN_MOVIE) },
                enabled = !state.busy,
            )
            HonestNote(stringResource(R.string.camera_photo_in_movie_note))
            BigButton(stringResource(R.string.camera_video_start), { viewModel.runCommand(settings, NovatekCommands.START_MOVIE, par = "1") }, enabled = !state.busy)
            BigButton(stringResource(R.string.camera_video_stop), { viewModel.runCommand(settings, NovatekCommands.START_MOVIE, par = "0") }, enabled = !state.busy)
            OutlinedTextField(
                value = modePar,
                onValueChange = { modePar = it },
                label = { Text(stringResource(R.string.camera_mode_par)) },
                modifier = Modifier.padding(top = 4.dp),
                singleLine = true,
            )
            HonestNote(stringResource(R.string.camera_mode_note))
            BigButton(
                stringResource(R.string.camera_mode_switch),
                { viewModel.runCommand(settings, NovatekCommands.MODE_CHANGE, par = modePar) },
                enabled = !state.busy,
            )
        }

        SectionCard(stringResource(R.string.camera_extra)) {
            HonestNote(stringResource(R.string.camera_extra_note))
            ExtraControl(stringResource(R.string.camera_hdr), hdrPar, { hdrPar = it }, state, NovatekCommands.MOVIE_HDR) {
                viewModel.runCommand(settings, NovatekCommands.MOVIE_HDR, par = hdrPar)
            }
            ExtraControl(stringResource(R.string.camera_ev), evPar, { evPar = it }, state, NovatekCommands.MOVIE_EV) {
                viewModel.runCommand(settings, NovatekCommands.MOVIE_EV, par = evPar)
            }
            HonestNote(
                if (dutch) {
                    "EV-index 0..12, 6 = 0.0 EV in gangbare Novatek-tabellen. Polariteit is firmware-afhankelijk."
                } else {
                    "EV index 0..12, 6 = 0.0 EV in common Novatek tables. Polarity is firmware-dependent."
                },
            )
            ExtraControl(stringResource(R.string.camera_iso) + if (dutch) " (par onbevestigd op HW)" else " (par unconfirmed on HW)", isoPar, { isoPar = it }, state, NovatekCommands.ISO) {
                viewModel.runCommand(settings, NovatekCommands.ISO, par = isoPar)
            }
            ExtraControl(stringResource(R.string.camera_wb), wbPar, { wbPar = it }, state, NovatekCommands.WHITE_BALANCE) {
                viewModel.runCommand(settings, NovatekCommands.WHITE_BALANCE, par = wbPar)
            }
            ExtraControl(stringResource(R.string.camera_sharpness), sharpnessPar, { sharpnessPar = it }, state, NovatekCommands.SHARPNESS) {
                viewModel.runCommand(settings, NovatekCommands.SHARPNESS, par = sharpnessPar)
            }
            ExtraControl(stringResource(R.string.camera_metering), meteringPar, { meteringPar = it }, state, NovatekCommands.METERING) {
                viewModel.runCommand(settings, NovatekCommands.METERING, par = meteringPar)
            }
            MovieBitrateControl(
                value = movieBitrateStr,
                onValue = { movieBitrateStr = it },
                state = state,
                onSend = { kb ->
                    movieBitrateStr = kb
                    viewModel.runCommand(settings, NovatekCommands.MOVIE_BITRATE_2013, str = kb)
                },
            )
            ExtraStrControl(stringResource(R.string.camera_stream_bitrate), liveBitrateStr, { liveBitrateStr = it }, state, NovatekCommands.LIVE_BITRATE) {
                viewModel.runCommand(settings, NovatekCommands.LIVE_BITRATE, str = liveBitrateStr)
            }
            HonestNote(stringResource(R.string.camera_stream_bitrate_note))
            HonestNote(stringResource(R.string.camera_movie_res_note))
            ExtraControl(
                stringResource(R.string.camera_movie_res),
                videoResPar,
                { videoResPar = it },
                state,
                NovatekCommands.MOVIE_SIZE,
                presets = NovatekCameraWrites.MOVIE_SIZE_LABELED_PRESETS,
                dutch = dutch,
                onPreset = { par ->
                    videoResPar = par
                    viewModel.runCommand(settings, NovatekCommands.MOVIE_SIZE, par = par)
                },
            ) {
                viewModel.runCommand(settings, NovatekCommands.MOVIE_SIZE, par = videoResPar)
            }
            HonestNote(stringResource(R.string.camera_720p_note))
            HonestNote(stringResource(R.string.camera_nt96655_note))
            HonestNote(stringResource(R.string.camera_ug3300_strings_note))
            if (state.resolutionVerifyNote != null) {
                HonestNote(state.resolutionVerifyNote!!)
            }
            HonestNote(stringResource(R.string.camera_stream_res_note))
            ExtraControl(
                stringResource(R.string.camera_stream_res),
                liveSizePar,
                { liveSizePar = it },
                state,
                NovatekCommands.LIVE_SIZE,
                presets = NovatekCameraWrites.LIVE_SIZE_LABELED_PRESETS,
                dutch = dutch,
                onPreset = { par ->
                    liveSizePar = par
                    viewModel.runCommand(settings, NovatekCommands.LIVE_SIZE, par = par)
                },
            ) {
                viewModel.runCommand(settings, NovatekCommands.LIVE_SIZE, par = liveSizePar)
            }
            ExtraControl(stringResource(R.string.camera_photo_res), photoResPar, { photoResPar = it }, state, NovatekCommands.CAPTURE_SIZE) {
                viewModel.runCommand(settings, NovatekCommands.CAPTURE_SIZE, par = photoResPar)
            }
            HonestNote(stringResource(R.string.camera_fw_note))
            HonestNote(stringResource(R.string.camera_digital_zoom_note))
            ExtraControl(stringResource(R.string.camera_digital_zoom), zoomPar, { zoomPar = it }, state, NovatekCommands.DIGITAL_ZOOM) {
                viewModel.runCommand(settings, NovatekCommands.DIGITAL_ZOOM, par = zoomPar)
            }
            HonestNote(stringResource(R.string.camera_preview_zoom_note))
            HonestNote(stringResource(R.string.camera_anti_flicker_note))
            ExtraControl(
                stringResource(R.string.camera_anti_flicker),
                flickerPar,
                { flickerPar = it },
                state,
                NovatekCommands.ANTI_FLICKER,
                presets = listOf(
                    ResolutionPreset("0", "50 Hz? (par=0)", "50 Hz? (par=0)"),
                    ResolutionPreset("1", "60 Hz? (par=1, Log 3014=1)", "60 Hz? (par=1, Log 3014=1)"),
                ),
                dutch = dutch,
                onPreset = { par ->
                    flickerPar = par
                    viewModel.runCommand(settings, NovatekCommands.ANTI_FLICKER, par = par)
                },
            ) {
                viewModel.runCommand(settings, NovatekCommands.ANTI_FLICKER, par = flickerPar)
            }
            BigOutlinedButton(
                stringResource(R.string.camera_pro_image) + if (proOpen) " ▾" else " ▸",
                { proOpen = !proOpen },
            )
            if (proOpen) {
                HonestNote(stringResource(R.string.camera_pro_image_note))
                ExtraControl(stringResource(R.string.camera_burst), burstPar, { burstPar = it }, state, NovatekCommands.BURST) {
                    viewModel.runCommand(settings, NovatekCommands.BURST, par = burstPar)
                }
                ExtraControl(stringResource(R.string.camera_photo_format), photoFormatPar, { photoFormatPar = it }, state, NovatekCommands.PHOTO_FORMAT) {
                    viewModel.runCommand(settings, NovatekCommands.PHOTO_FORMAT, par = photoFormatPar)
                }
            }
            if (state.extraVerifyNote != null) {
                HonestNote(state.extraVerifyNote!!)
            }
        }

        SectionCard(stringResource(R.string.camera_sd_files)) {
            BigButton(stringResource(R.string.camera_fetch_files), { viewModel.runCommand(settings, NovatekCommands.ALL_FILES) }, enabled = !state.busy)
            BigOutlinedButton(
                if (state.showRawXml) stringResource(R.string.camera_hide_xml) else stringResource(R.string.camera_show_xml),
                onClick = { viewModel.toggleRawXml() },
            )
            if (state.fileNote != null) HonestNote(state.fileNote!!)
            if (state.showRawXml) {
                Text(state.rawXml ?: stringResource(R.string.camera_no_xml), color = TextMuted)
            }
            if (state.files.isEmpty() && state.rawXml != null && !state.showRawXml) {
                HonestNote(stringResource(R.string.camera_empty_list))
            }
            state.files.forEach { file ->
                val key = file.fpath ?: file.name ?: file.hashCode().toString()
                LaunchedEffect(settings.cameraIp, key, state.downloadActive) {
                    if (!state.downloadActive) viewModel.loadThumbnail(settings, file)
                }
                val thumb = state.thumbnails[key]
                SectionCard(file.name ?: stringResource(R.string.camera_unnamed)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (thumb?.bitmap != null) {
                            Image(
                                bitmap = thumb.bitmap.asImageBitmap(),
                                contentDescription = file.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clickable { viewModel.preview(settings, file, screenNail = true) },
                            )
                        } else if (thumb?.error != null) {
                            Text(thumb.error, color = TextMuted, modifier = Modifier.weight(1f))
                        } else {
                            Text(stringResource(R.string.camera_thumb_loading), color = TextMuted)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.camera_path, file.fpath ?: "-"), color = TextMuted)
                            Text(
                                stringResource(R.string.camera_size_time, file.size ?: "-", file.time ?: "-"),
                                color = TextMuted,
                            )
                        }
                    }
                    BigOutlinedButton(stringResource(R.string.camera_screennail), { viewModel.preview(settings, file, screenNail = true) })
                    val fileUrl = NovatekUrlBuilder.fileHttpUrl(settings.cameraIp, file.fpath, file.name)
                    val paused = state.downloadPaused[fileUrl]
                    if (paused != null && !state.downloadActive) {
                        Text(
                            nl.xiro.xplorerv.media.SdFiles.pausedLabel(paused.partBytes, paused.sidecar.expectedSize, dutch),
                            color = TextMuted,
                        )
                        BigButton(stringResource(R.string.gallery_resume), { viewModel.download(settings, file) })
                        BigOutlinedButton(
                            stringResource(R.string.gallery_discard_partial),
                            { viewModel.discardPausedDownload(settings, file) },
                        )
                    } else {
                        BigButton(
                            stringResource(R.string.camera_download),
                            { viewModel.download(settings, file) },
                            enabled = !state.downloadActive,
                        )
                    }
                }
            }
            if (state.previewBitmap != null) {
                Image(
                    bitmap = state.previewBitmap!!.asImageBitmap(),
                    contentDescription = stringResource(R.string.camera_screennail),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            if (state.previewNote != null) Text(state.previewNote!!, color = TextMuted)
            if (state.downloadActive) {
                LinearProgressIndicator(
                    progress = { state.downloadProgress ?: 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    nl.xiro.xplorerv.media.SdFiles.progressLabel(
                        state.downloadReadBytes,
                        state.downloadTotalBytes,
                        state.downloadSpeedBps,
                        dutch,
                    ),
                    color = TextMuted,
                )
                BigOutlinedButton(stringResource(R.string.camera_cancel_download), { viewModel.cancelDownload() })
            }
            if (state.downloadMessage != null) Text(state.downloadMessage!!, color = TextMuted)
        }

        SectionCard(stringResource(R.string.camera_custom)) {
            OutlinedTextField(customCmd, { customCmd = it }, label = { Text("cmd") }, singleLine = true)
            OutlinedTextField(customPar, { customPar = it }, label = { Text(stringResource(R.string.camera_par_optional)) }, singleLine = true)
            OutlinedTextField(customStr, { customStr = it }, label = { Text(stringResource(R.string.camera_str_optional)) }, singleLine = true)
            val previewCmd = customCmd.toIntOrNull()
            if (previewCmd != null &&
                !nl.xiro.xplorerv.net.CameraCommandGuard.forbiddenWifiCredential(previewCmd) &&
                previewCmd != NovatekCommands.FORMAT_SD
            ) {
                HonestNote(
                    stringResource(
                        R.string.camera_url,
                        NovatekUrlBuilder.commandUrl(
                            settings.cameraIp,
                            previewCmd,
                            customPar.ifBlank { null },
                            customStr.ifBlank { null },
                        ),
                    ),
                )
            } else if (previewCmd == null) {
                HonestNote(stringResource(R.string.camera_cmd_int))
            }
            val blockedWifiWrite = customCmd.toIntOrNull()?.let {
                nl.xiro.xplorerv.net.CameraCommandGuard.forbiddenWifiCredential(it)
            } == true
            if (blockedWifiWrite) {
                HonestNote(nl.xiro.xplorerv.net.CameraCommandGuard.wifiCredentialBlockedMessage())
            }
            BigButton(
                stringResource(R.string.camera_send),
                {
                    val cmd = customCmd.toIntOrNull() ?: return@BigButton
                    if (cmd == NovatekCommands.FORMAT_SD) return@BigButton
                    if (nl.xiro.xplorerv.net.CameraCommandGuard.forbiddenWifiCredential(cmd)) {
                        viewModel.runCommand(settings, cmd, customPar.ifBlank { null }, customStr.ifBlank { null })
                        return@BigButton
                    }
                    viewModel.runCommand(
                        settings,
                        cmd,
                        customPar.ifBlank { null },
                        customStr.ifBlank { null },
                    )
                },
                enabled = !state.busy &&
                    customCmd.toIntOrNull() != null &&
                    customCmd.toIntOrNull() != NovatekCommands.FORMAT_SD &&
                    !blockedWifiWrite,
            )
        }

        if (state.lastUrl != null) {
            SectionCard(stringResource(R.string.camera_last_response)) {
                Text(stringResource(R.string.camera_url, state.lastUrl!!), color = TextMuted)
                val result = state.lastResult
                if (result != null) {
                    Text(
                        stringResource(
                            R.string.camera_http_latency,
                            result.code?.toString() ?: stringResource(R.string.camera_none),
                            result.latencyMs,
                        ),
                        color = TextMuted,
                    )
                    if (result.error != null) {
                        Text(stringResource(R.string.camera_error, result.error), color = MaterialTheme.colorScheme.error)
                    }
                    Text(result.body ?: stringResource(R.string.camera_empty_body), color = TextMuted)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MovieBitrateControl(
    value: String,
    onValue: (String) -> Unit,
    state: CameraUiState,
    onSend: (String) -> Unit,
) {
    val writeEnabled = nl.xiro.xplorerv.net.VerifiedXplorerV.writeControlEnabled(
        NovatekCommands.MOVIE_BITRATE_2013,
        state.supportedCommands,
    )
    val gate = NovatekInterpreter.unsupportedWriteNote(NovatekCommands.MOVIE_BITRATE_2013, state.supportedCommands)
        ?: NovatekInterpreter.gateNote(NovatekCommands.MOVIE_BITRATE_2013, state.supportedCommands)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.camera_movie_bitrate), style = MaterialTheme.typography.titleLarge)
        HonestNote(stringResource(R.string.camera_movie_bitrate_note))
        HonestNote(stringResource(R.string.camera_bitrate_ground_tip))
        if (gate != null) HonestNote(gate)
        MovieBitratePresets.ALL.forEach { preset ->
            BigOutlinedButton(
                stringResource(R.string.bitrate_preset, preset.mbpsLabel, preset.kbPerSec),
                { onSend(preset.kbPerSec) },
                enabled = !state.busy && writeEnabled,
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            label = { Text("str KB/s") },
            singleLine = true,
            enabled = writeEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
        val mbps = BitrateMath.formatMbps(value)
        if (mbps != null) {
            HonestNote(stringResource(R.string.bitrate_mbps_live, mbps))
        }
        BigOutlinedButton(
            stringResource(R.string.camera_set_movie_bitrate, value),
            { onSend(value) },
            enabled = !state.busy && writeEnabled && value.isNotBlank(),
        )
        if (state.capacityNote != null) {
            HonestNote(state.capacityNote!!)
        }
        if (state.bitrateVerifyNote != null) {
            HonestNote(state.bitrateVerifyNote!!)
        }
    }
}

@Composable
private fun ExtraControl(
    title: String,
    par: String,
    onPar: (String) -> Unit,
    state: CameraUiState,
    cmd: Int,
    presets: List<ResolutionPreset> = emptyList(),
    dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    onPreset: (String) -> Unit = {},
    onSend: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        val current = nl.xiro.xplorerv.ui.fpv.FpvHudFormat.statusPar(state.statusChips, cmd)?.toString()
        HonestNote(
            if (dutch) "Actief volgens cmd=3014: ${current ?: "—"}" else "Active from cmd=3014: ${current ?: "—"}",
        )
        val writeEnabled = nl.xiro.xplorerv.net.VerifiedXplorerV.writeControlEnabled(cmd, state.supportedCommands)
        val gate = NovatekInterpreter.unsupportedWriteNote(cmd, state.supportedCommands)
            ?: NovatekInterpreter.gateNote(cmd, state.supportedCommands)
        if (gate != null) HonestNote(gate)
        presets.forEach { preset ->
            BigOutlinedButton(
                preset.label(dutch),
                { onPreset(preset.par) },
                enabled = !state.busy && writeEnabled,
            )
        }
        OutlinedTextField(
            value = par,
            onValueChange = onPar,
            label = { Text("par") },
            singleLine = true,
            enabled = writeEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
        BigOutlinedButton(stringResource(R.string.camera_send_title, title), onSend, enabled = !state.busy && writeEnabled)
    }
}

@Composable
private fun ExtraStrControl(
    title: String,
    value: String,
    onValue: (String) -> Unit,
    state: CameraUiState,
    cmd: Int,
    onSend: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        val writeEnabled = nl.xiro.xplorerv.net.VerifiedXplorerV.writeControlEnabled(cmd, state.supportedCommands)
        val gate = NovatekInterpreter.unsupportedWriteNote(cmd, state.supportedCommands)
            ?: NovatekInterpreter.gateNote(cmd, state.supportedCommands)
        if (gate != null) HonestNote(gate)
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            label = { Text("str") },
            singleLine = true,
            enabled = writeEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
        BigOutlinedButton(stringResource(R.string.camera_send_title, title), onSend, enabled = !state.busy && writeEnabled)
    }
}
