package nl.xiro.xplorerv.ui.camera

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.media.SdFileFilter
import nl.xiro.xplorerv.media.SdFiles
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.RecordCapacity
import nl.xiro.xplorerv.net.SdFormat
import nl.xiro.xplorerv.ui.components.BigButton
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.InfoIconButton
import nl.xiro.xplorerv.ui.components.SettingInfos
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import nl.xiro.xplorerv.ui.theme.Danger
import nl.xiro.xplorerv.ui.theme.TextMuted

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryScreen(
    settings: AppSettings,
    recordingGuess: Boolean = false,
    viewModel: CameraViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dutch = UiLanguage.dutch
    var filter by remember { mutableStateOf(SdFileFilter.ALL) }
    var formatOpen by remember { mutableStateOf(false) }
    var formatAck by remember { mutableStateOf(false) }
    val recording = recordingGuess || state.recording
    val canFormat = SdFormat.canStart(
        connected = state.cameraReachable,
        recording = recording,
        busy = state.busy || state.formatActive || state.downloadActive,
    )
    LaunchedEffect(settings.cameraIp) {
        viewModel.refreshPausedDownloads()
        viewModel.refreshFlightStatus(settings)
        viewModel.refreshCapacity(settings)
        viewModel.runCommand(settings, NovatekCommands.ALL_FILES)
        viewModel.runCommand(settings, NovatekCommands.RECORDING_TIME)
    }
    val view = LocalView.current
    DisposableEffect(state.downloadActive) {
        val window = (view.context as? Activity)?.window
        if (state.downloadActive) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (state.downloadActive) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    if (formatOpen) {
        BackHandler {
            formatOpen = false
            formatAck = false
        }
        FormatSdDialog(
            acknowledged = formatAck,
            onAcknowledged = { formatAck = it },
            onDismiss = {
                formatOpen = false
                formatAck = false
            },
            onConfirm = {
                formatOpen = false
                formatAck = false
                viewModel.formatSdCard(settings, recordingGuess)
            },
        )
    }
    val remaining = RecordCapacity.remainingEstimateLabel(state.freeSdBytes, state.movieBitrateKb)
    val counts = SdFiles.counts(state.files)
    val visible = state.files.filter { SdFiles.matches(it, filter) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("gallery-list"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Text(stringResource(R.string.tab_sd), style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.gallery_free, FpvHudFormat.compactSd(state.freeSdBytes)) +
                        " · " + stringResource(R.string.sd_remaining, remaining),
                    color = TextMuted,
                    modifier = Modifier.testTag("gallery-free-sd"),
                )
                InfoIconButton(SettingInfos.sdThumb(dutch), "gallery-thumb")
            }
            if (!settings.appMode.simple) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BigOutlinedButton(
                        stringResource(R.string.gallery_format_sd),
                        {
                            formatAck = false
                            formatOpen = true
                        },
                        enabled = canFormat,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gallery-format"),
                    )
                    InfoIconButton(SettingInfos.formatSd(dutch), "gallery-format")
                }
                if (!canFormat) {
                    Text(
                        when {
                            recording -> stringResource(R.string.gallery_format_blocked_recording)
                            !state.cameraReachable -> stringResource(R.string.gallery_format_blocked_offline)
                            else -> stringResource(R.string.gallery_format_blocked_busy)
                        },
                        color = TextMuted,
                        modifier = Modifier.testTag("gallery-format-blocked"),
                    )
                }
            }
            if (state.formatActive) {
                Text(
                    stringResource(R.string.gallery_format_progress),
                    modifier = Modifier.testTag("gallery-format-progress"),
                )
            }
            state.formatMessage?.let {
                Text(it, color = TextMuted, modifier = Modifier.testTag("gallery-format-message"))
            }
            BigButton(
                stringResource(R.string.gallery_refresh),
                {
                    viewModel.refreshPausedDownloads()
                    viewModel.refreshFlightStatus(settings)
                    viewModel.refreshCapacity(settings)
                    viewModel.runCommand(settings, NovatekCommands.ALL_FILES)
                    viewModel.runCommand(settings, NovatekCommands.RECORDING_TIME)
                },
                enabled = !state.busy,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    label = stringResource(R.string.gallery_filter_all, counts.first),
                    selected = filter == SdFileFilter.ALL,
                    tag = "gallery-filter-all",
                    onClick = { filter = SdFileFilter.ALL },
                )
                FilterChip(
                    label = stringResource(R.string.gallery_filter_videos, counts.second),
                    selected = filter == SdFileFilter.VIDEOS,
                    tag = "gallery-filter-videos",
                    onClick = { filter = SdFileFilter.VIDEOS },
                )
                FilterChip(
                    label = stringResource(R.string.gallery_filter_photos, counts.third),
                    selected = filter == SdFileFilter.PHOTOS,
                    tag = "gallery-filter-photos",
                    onClick = { filter = SdFileFilter.PHOTOS },
                )
                InfoIconButton(SettingInfos.sdDownload(dutch), "gallery-download")
            }
        }
        if (visible.isEmpty()) {
            item(key = "empty") {
                Text(stringResource(R.string.gallery_empty), color = TextMuted)
            }
        }
        items(visible, key = { it.fpath ?: it.name ?: it.hashCode().toString() }) { file ->
            val key = file.fpath ?: file.name ?: file.hashCode().toString()
            LaunchedEffect(settings.cameraIp, key, state.downloadActive) {
                if (!state.downloadActive) viewModel.loadThumbnail(settings, file)
            }
            val thumb = state.thumbnails[key]
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                    } else {
                        Text(thumb?.error ?: stringResource(R.string.camera_thumb_loading), color = TextMuted)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(file.name ?: stringResource(R.string.camera_unnamed), modifier = Modifier.testTag("gallery-file-name"))
                        Text(
                            listOfNotNull(file.time, SdFiles.sizeMbLabel(file.size, dutch)).joinToString(" · "),
                            color = TextMuted,
                            modifier = Modifier.testTag("gallery-file-meta"),
                        )
                    }
                }
                val fileUrl = nl.xiro.xplorerv.net.NovatekUrlBuilder.fileHttpUrl(settings.cameraIp, file.fpath, file.name)
                val paused = state.downloadPaused[fileUrl]
                if (paused != null && !state.downloadActive) {
                    Text(
                        SdFiles.pausedLabel(paused.partBytes, paused.sidecar.expectedSize, dutch),
                        color = TextMuted,
                        modifier = Modifier.testTag("gallery-download-paused"),
                    )
                    BigButton(
                        stringResource(R.string.gallery_resume),
                        { viewModel.download(settings, file) },
                        modifier = Modifier.testTag("gallery-download-resume"),
                    )
                    BigOutlinedButton(
                        stringResource(R.string.gallery_discard_partial),
                        { viewModel.discardPausedDownload(settings, file) },
                        modifier = Modifier.testTag("gallery-download-discard"),
                    )
                } else {
                    BigButton(
                        stringResource(R.string.gallery_download),
                        { viewModel.download(settings, file) },
                        enabled = !state.downloadActive,
                    )
                }
            }
        }
        if (state.previewBitmap != null) {
            item(key = "preview") {
                Image(
                    bitmap = state.previewBitmap!!.asImageBitmap(),
                    contentDescription = stringResource(R.string.gallery_preview),
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        if (state.downloadActive) {
            item(key = "download") {
                LinearProgressIndicator(
                    progress = { state.downloadProgress ?: 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gallery-download-progress"),
                )
                Text(
                    SdFiles.progressLabel(state.downloadReadBytes, state.downloadTotalBytes, state.downloadSpeedBps, dutch),
                    color = TextMuted,
                    modifier = Modifier.testTag("gallery-download-stats"),
                )
                BigOutlinedButton(
                    stringResource(R.string.camera_cancel_download),
                    { viewModel.cancelDownload() },
                    modifier = Modifier.testTag("gallery-download-cancel"),
                )
            }
        }
        if (state.downloadNote != null) {
            item(key = "download-note") {
                Text(state.downloadNote!!, color = TextMuted, modifier = Modifier.testTag("gallery-download-note"))
            }
        }
        if (state.downloadMessage != null) {
            item(key = "download-msg") {
                Text(state.downloadMessage!!, color = TextMuted, modifier = Modifier.testTag("gallery-download-message"))
            }
        }
    }
}

@Composable
fun FormatSdDialog(
    acknowledged: Boolean,
    onAcknowledged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_format_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.gallery_format_body))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = acknowledged,
                        onCheckedChange = onAcknowledged,
                        modifier = Modifier.testTag("gallery-format-check"),
                    )
                    Text(stringResource(R.string.gallery_format_ack))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = acknowledged,
                modifier = Modifier.testTag("gallery-format-confirm"),
            ) {
                Text(stringResource(R.string.gallery_format_sd), color = if (acknowledged) Danger else TextMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("gallery-format-cancel")) {
                Text(stringResource(R.string.gallery_format_cancel))
            }
        },
        modifier = Modifier.testTag("gallery-format-dialog"),
    )
}

@Composable
private fun FilterChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Text(
        text = if (selected) "✓ $label" else label,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
    )
}
