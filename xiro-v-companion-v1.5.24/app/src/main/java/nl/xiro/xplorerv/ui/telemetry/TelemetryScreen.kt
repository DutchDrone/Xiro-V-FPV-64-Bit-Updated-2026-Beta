package nl.xiro.xplorerv.ui.telemetry

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.StatusCopy
import nl.xiro.xplorerv.telemetry.GpsFixSafetyTracker
import nl.xiro.xplorerv.ui.components.GpsFixSafetyIcon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.FlightConstants
import nl.xiro.xplorerv.telemetry.GpsRedactor
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import nl.xiro.xplorerv.ui.components.BigButton
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.HonestNote
import nl.xiro.xplorerv.ui.components.KeyValueRow
import nl.xiro.xplorerv.ui.components.SectionCard
import nl.xiro.xplorerv.ui.theme.Cyan
import nl.xiro.xplorerv.ui.theme.PanelAlt
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary

@Composable
fun TelemetryScreen(
    settings: AppSettings,
    previewState: TelemetryUiState? = null,
) {
    val noCapture = stringResource(R.string.no_capture)
    if (previewState != null) {
        var previewPrivacy by remember(previewState) { mutableStateOf(previewState.privacyMaskGps) }
        TelemetryScreenBody(
            settings = settings,
            state = previewState.copy(privacyMaskGps = previewPrivacy),
            rawOpenInitially = true,
            onTogglePrivacy = { previewPrivacy = !previewPrivacy },
            onToggleUdp6800 = {},
            onStartTcp = {},
            onStopTcp = {},
            onStartUdp = {},
            onToggleGpsRedactedExport = {},
            onImportHj = {},
            onUpdateHint = { _, _ -> },
            exportText = {
                val raw = previewState.jsonl
                when {
                    raw.isBlank() -> noCapture
                    previewPrivacy || previewState.gpsRedactedExport -> GpsRedactor.redactCaptureJsonl(raw)
                    else -> raw
                }
            },
            exportHexText = { noCapture },
        )
        return
    }
    val viewModel: TelemetryViewModel = viewModel()
    val liveState by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importHj(uri)
    }

    DisposableEffect(Unit) {
        viewModel.startUdp6800()
        onDispose { }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh()
                delay(400)
            }
        }
    }

    TelemetryScreenBody(
        settings = settings,
        state = liveState,
        rawOpenInitially = false,
        onTogglePrivacy = { viewModel.togglePrivacy() },
        onToggleUdp6800 = { viewModel.toggleUdp6800() },
        onStartTcp = { viewModel.startTcp(settings) },
        onStopTcp = { viewModel.stop() },
        onStartUdp = { viewModel.startUdp(settings) },
        onToggleGpsRedactedExport = { viewModel.toggleGpsRedactedExport() },
        onImportHj = { picker.launch(arrayOf("*/*")) },
        onUpdateHint = { field, value -> viewModel.updateHint(field, value) },
        exportText = { viewModel.exportText() },
        exportHexText = { viewModel.exportHexText() },
    )
}

@Composable
private fun TelemetryScreenBody(
    settings: AppSettings,
    state: TelemetryUiState,
    rawOpenInitially: Boolean,
    onTogglePrivacy: () -> Unit,
    onToggleUdp6800: () -> Unit,
    onStartTcp: () -> Unit,
    onStopTcp: () -> Unit,
    onStartUdp: () -> Unit,
    onToggleGpsRedactedExport: () -> Unit,
    onImportHj: () -> Unit,
    onUpdateHint: (String, String) -> Unit,
    exportText: () -> String,
    exportHexText: () -> String,
) {
    val context = LocalContext.current
    var udpOpen by remember { mutableStateOf(false) }
    var rawOpen by remember { mutableStateOf(rawOpenInitially) }
    val gpsFixTracker = remember { GpsFixSafetyTracker() }
    val gpsFixSafe = gpsFixTracker.evaluate(state.udp6800)
    val yes = stringResource(R.string.yes)
    val no = stringResource(R.string.no)
    val dash = stringResource(R.string.unknown_dash)
    val clipLabel = stringResource(R.string.telemetry_clip)
    val shareSubject = stringResource(R.string.fpv_share_jsonl)
    val shareChooser = stringResource(R.string.share_telemetry)
    val hidden = stringResource(R.string.hidden)

    val tcpEndpoints = state.endpoints.filter { it.proto == "tcp" }
    val udpEndpoints = state.endpoints.filter { it.proto == "udp" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.telemetry_title), style = MaterialTheme.typography.headlineMedium)
        HonestNote(stringResource(R.string.telemetry_note))

        SectionCard(stringResource(R.string.telemetry_udp_live)) {
            val live = state.udp6800
            val frame = live.lastFrame
            HonestNote(stringResource(R.string.telemetry_udp_passive))
            KeyValueRow(stringResource(R.string.telemetry_status), FpvHudFormat.udp6800Pill(live))
            KeyValueRow(stringResource(R.string.telemetry_packets), "${live.packets} / ${live.validPackets}")
            KeyValueRow(stringResource(R.string.telemetry_bad_checksum), live.badChecksum.toString())
            KeyValueRow(stringResource(R.string.telemetry_hz), String.format(java.util.Locale.US, "%.1f", live.hz))
            KeyValueRow(stringResource(R.string.telemetry_stale), if (live.stale) yes else no)
            KeyValueRow(stringResource(R.string.telemetry_bytes_sent), live.bytesSent.toString())
            if (live.listening) {
                BigOutlinedButton(stringResource(R.string.telemetry_udp_pause), onClick = onToggleUdp6800)
            } else {
                BigButton(stringResource(R.string.telemetry_udp_start), onClick = onToggleUdp6800)
            }
            BigOutlinedButton(
                if (state.privacyMaskGps) stringResource(R.string.privacy_show) else stringResource(R.string.privacy_mask),
                onClick = onTogglePrivacy,
            )
            KeyValueRow(stringResource(R.string.telemetry_heading), if (frame != null && !live.stale) XiroTelemetryDecoder.headingLabel(frame) else dash)
            KeyValueRow(
                stringResource(R.string.telemetry_gps_lat),
                locationValue(frame?.latitude, frame != null && !live.stale, state.privacyMaskGps),
            )
            KeyValueRow(
                stringResource(R.string.telemetry_gps_lon),
                locationValue(frame?.longitude, frame != null && !live.stale, state.privacyMaskGps),
            )
            KeyValueRow(
                stringResource(R.string.telemetry_home_lat),
                locationValue(frame?.homeLatitude, frame != null && !live.stale, state.privacyMaskGps),
            )
            KeyValueRow(
                stringResource(R.string.telemetry_home_lon),
                locationValue(frame?.homeLongitude, frame != null && !live.stale, state.privacyMaskGps),
            )
            if (live.lastHex.isNotBlank()) {
                Text(
                    stringResource(R.string.telemetry_hex, GpsRedactor.previewHex(live.lastHex, state.privacyMaskGps, max = 98)),
                    color = TextMuted,
                    modifier = Modifier.testTag("telemetry-udp-hex"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    KeyValueRow(
                        stringResource(R.string.telemetry_gps_distance),
                        if (frame != null && !live.stale) frame.distanceToHomeMeters?.let { "${it.toInt()} m" } ?: dash else dash,
                    )
                }
                GpsFixSafetyIcon(safe = gpsFixSafe, tag = "telemetry-gps-safety", size = 18.dp)
            }
            HonestNote(stringResource(R.string.gps_safety_note))
            KeyValueRow(stringResource(R.string.telemetry_fc_utc), if (frame != null && !live.stale) frame.utc.isoUtc() else dash)
            KeyValueRow("b[54]", if (frame != null && !live.stale) XiroTelemetryDecoder.switchLabel(frame) else dash)
            KeyValueRow(stringResource(R.string.telemetry_battery_candidate), if (frame != null && !live.stale) XiroTelemetryDecoder.candidateBatteryLabel(frame) else dash)
            KeyValueRow("b[69..70]", if (frame != null && !live.stale) XiroTelemetryDecoder.candidateRemainLabel(frame) else dash)
            GpsRedactedExportToggle(state.gpsRedactedExport, onToggleGpsRedactedExport)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigOutlinedButton(stringResource(R.string.copy_jsonl), { copy(context, exportText(), clipLabel) }, modifier = Modifier.weight(1f))
                BigOutlinedButton(stringResource(R.string.share_jsonl), { share(context, exportText(), shareSubject, shareChooser) }, modifier = Modifier.weight(1f))
            }
        }

        SectionCard(stringResource(R.string.telemetry_rc)) {
            val live = state.udp6800
            val frame = live.lastFrame?.takeIf { live.listening && !live.stale }
            HonestNote(stringResource(R.string.telemetry_rc_note))
            if (frame == null) {
                HonestNote(stringResource(R.string.telemetry_no_udp_frame))
            } else {
                frame.rcInput.forEachIndexed { index, value ->
                    RcBar("CH${index + 1}", value)
                }
                frame.rcOutput.forEachIndexed { index, value ->
                    RcBar("OUT${index + 1}", value)
                }
            }
            KeyValueRow("b[54]", frame?.let { XiroTelemetryDecoder.switchLabel(it) } ?: dash)
            KeyValueRow("b[83..84]", frame?.let { XiroTelemetryDecoder.candidateB83Label(it) } ?: dash)
            KeyValueRow(stringResource(R.string.telemetry_battery_candidate), frame?.let { XiroTelemetryDecoder.candidateBatteryLabel(it) } ?: dash)
            HonestNote(stringResource(R.string.telemetry_b52_note))
            KeyValueRow("b[69..70]", frame?.let { XiroTelemetryDecoder.candidateRemainLabel(it) } ?: dash)
            HonestNote(stringResource(R.string.telemetry_b69_note))
        }

        SectionCard(stringResource(R.string.telemetry_raw_fields)) {
            BigOutlinedButton(
                if (rawOpen) stringResource(R.string.telemetry_raw_collapse) else stringResource(R.string.telemetry_raw_expand),
                onClick = { rawOpen = !rawOpen },
            )
            if (rawOpen) {
                HonestNote(stringResource(R.string.telemetry_raw_note))
                val raw = state.udp6800.lastFrame?.unconfirmed
                if (raw == null) {
                    HonestNote(stringResource(R.string.telemetry_no_valid_frame))
                } else {
                    KeyValueRow("b[23]", raw.b23.toString())
                    KeyValueRow("b[31..38]", raw.b31to38.joinToString(", "))
                    KeyValueRow("b[41..42] i16", raw.b41to42.toString())
                    KeyValueRow("b[49..50] i16", raw.b49to50.toString())
                    KeyValueRow("b[56]", raw.b56.toString())
                    KeyValueRow("b[57..62] 3×i16", raw.b57to62.joinToString(", "))
                    KeyValueRow("b[52]", raw.b52.toString())
                    KeyValueRow("b[54]", raw.b54.toString())
                    KeyValueRow("b[69] u8", raw.b69.toString())
                    KeyValueRow("b[69..70] u16", raw.b69to70.toString())
                    KeyValueRow("b[71..72] u16", raw.b71to72.toString())
                    KeyValueRow("b[74]", raw.b74.toString())
                    KeyValueRow("b[79]", raw.b79.toString())
                    KeyValueRow("b[82]", raw.b82.toString())
                    KeyValueRow("b[83] u8", raw.b83.toString())
                    KeyValueRow("b[83..84] i16", raw.b83to84.toString())
                    KeyValueRow("b[92]", raw.b92.toString())
                    KeyValueRow("b[93..94] i16", raw.b93to94.toString())
                    KeyValueRow("b[95..96]", raw.b95to96.joinToString(", "))
                    KeyValueRow(
                        "mux (b[43], A, B)",
                        muxPreview(
                            raw.muxIndex,
                            raw.muxFloatA,
                            raw.muxFloatB,
                            state.privacyMaskGps,
                            hidden,
                        ),
                    )
                }
            }
        }

        SectionCard(stringResource(R.string.telemetry_tcp_ports)) {
            HonestNote(stringResource(R.string.telemetry_tcp_note, settings.flightControllerIp))
            if (state.listening) {
                BigButton(stringResource(R.string.telemetry_tcp_stop), onClick = onStopTcp)
            } else {
                BigButton(stringResource(R.string.telemetry_tcp_start), onClick = onStartTcp)
            }
            KeyValueRow(stringResource(R.string.telemetry_bytes_sent), state.bytesSent.toString())
            listOf(6666, 6662, 6660).forEach { port ->
                val endpoint = "${settings.flightControllerIp}:$port"
                val ep = tcpEndpoints.firstOrNull { it.endpoint == endpoint }
                SectionCard("TCP $endpoint") {
                    KeyValueRow(
                        stringResource(R.string.telemetry_status),
                        StatusCopy.display(
                            ep?.status ?: if (state.listening) {
                                stringResource(R.string.telemetry_waiting)
                            } else {
                                stringResource(R.string.telemetry_not_started)
                            },
                        ),
                    )
                    KeyValueRow(stringResource(R.string.telemetry_packets_short), (ep?.packets ?: 0).toString())
                    KeyValueRow(stringResource(R.string.telemetry_bytes), (ep?.bytes ?: 0L).toString())
                    KeyValueRow(stringResource(R.string.telemetry_last_length), ep?.lastLength?.toString() ?: dash)
                    Text(
                        stringResource(R.string.telemetry_hex, GpsRedactor.previewHex(ep?.lastHexPreview, state.privacyMaskGps)),
                        color = TextMuted,
                    )
                }
            }
            tcpEndpoints.filter { ep ->
                listOf(6666, 6662, 6660).none { ep.endpoint.endsWith(":$it") }
            }.forEach { ep ->
                SectionCard("${ep.proto.uppercase()} ${ep.endpoint}") {
                    Text(ep.role, color = TextMuted)
                    KeyValueRow(stringResource(R.string.telemetry_status), StatusCopy.display(ep.status))
                    KeyValueRow(stringResource(R.string.telemetry_bytes), ep.bytes.toString())
                }
            }
            GpsRedactedExportToggle(state.gpsRedactedExport, onToggleGpsRedactedExport)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigOutlinedButton(
                    stringResource(R.string.copy_jsonl),
                    onClick = { copy(context, exportText(), clipLabel) },
                    modifier = Modifier.weight(1f),
                )
                BigOutlinedButton(
                    stringResource(R.string.share_jsonl),
                    onClick = { share(context, exportText(), shareSubject, shareChooser) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigOutlinedButton(
                    stringResource(R.string.copy_hex),
                    onClick = { copy(context, exportHexText(), clipLabel) },
                    modifier = Modifier.weight(1f),
                )
                BigOutlinedButton(
                    stringResource(R.string.share_hex),
                    onClick = { share(context, exportHexText(), shareSubject, shareChooser) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        SectionCard(stringResource(R.string.telemetry_zddrone)) {
            HonestNote(
                stringResource(
                    R.string.telemetry_zddrone_note,
                    FlightConstants.FLIGHT_STATE_DATA_LEN,
                    FlightConstants.FLIGHT_INFO_DATA_LEN,
                    FlightConstants.SERIAL_NUMBER_DATA_LEN,
                    FlightConstants.NAVI_ACK_DATA_LEN,
                    FlightConstants.HJ_HYPOTHESIS_OFFSET,
                    FlightConstants.HJ_HYPOTHESIS_SKIP,
                ),
            )
            state.droneState.displayRows().forEach { (label, value) ->
                KeyValueRow(label, value)
            }
        }

        SectionCard(stringResource(R.string.telemetry_udp_secondary)) {
            BigOutlinedButton(
                if (udpOpen) stringResource(R.string.telemetry_udp_collapse) else stringResource(R.string.telemetry_udp_expand),
                onClick = { udpOpen = !udpOpen },
            )
            if (udpOpen) {
                HonestNote(stringResource(R.string.telemetry_udp_secondary_note))
                if (state.udpListening) {
                    BigOutlinedButton(stringResource(R.string.telemetry_udp_listen_stop), onClick = onStartTcp)
                } else {
                    BigButton(stringResource(R.string.telemetry_udp_listen_start), onClick = onStartUdp)
                }
                if (udpEndpoints.isEmpty()) {
                    HonestNote(stringResource(R.string.telemetry_no_udp_status))
                }
                udpEndpoints.forEach { ep ->
                    SectionCard("${ep.proto.uppercase()} ${ep.endpoint}") {
                        Text(ep.role, color = TextMuted)
                        KeyValueRow(stringResource(R.string.telemetry_status), StatusCopy.display(ep.status))
                        KeyValueRow(stringResource(R.string.telemetry_packets_short), ep.packets.toString())
                        KeyValueRow(stringResource(R.string.telemetry_bytes), ep.bytes.toString())
                    }
                }
            }
        }

        SectionCard(stringResource(R.string.telemetry_hj)) {
            HonestNote(stringResource(R.string.telemetry_hj_note))
            BigButton(stringResource(R.string.telemetry_hj_pick), onClick = onImportHj)
            OutlinedTextField(state.hintLat, { onUpdateHint("lat", it) }, label = { Text(stringResource(R.string.hint_lat)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(state.hintLon, { onUpdateHint("lon", it) }, label = { Text(stringResource(R.string.hint_lon)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(state.hintAlt, { onUpdateHint("alt", it) }, label = { Text(stringResource(R.string.hint_alt)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(state.hintVoltage, { onUpdateHint("voltage", it) }, label = { Text(stringResource(R.string.hint_voltage)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(state.hintBattery, { onUpdateHint("battery", it) }, label = { Text(stringResource(R.string.hint_battery)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (state.hjError != null) Text(state.hjError!!, color = MaterialTheme.colorScheme.error)
            if (state.hjReport != null) {
                Text(state.hjReport!!, color = TextMuted)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigOutlinedButton(stringResource(R.string.copy_report), { copy(context, state.hjReport!!, clipLabel) }, modifier = Modifier.weight(1f))
                    BigOutlinedButton(stringResource(R.string.share_report), { share(context, state.hjReport!!, shareSubject, shareChooser) }, modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun locationValue(value: Float?, live: Boolean, masked: Boolean): String {
    if (!live) return "—"
    if (masked) return if (value == null || !value.isFinite()) "—" else "••.•••"
    return XiroTelemetryDecoder.formatCoord(value, privacy = false)
}

private fun muxPreview(index: Int, a: Float, b: Float, masked: Boolean, hidden: String): String {
    if (masked) {
        return "$index, $hidden, $hidden"
    }
    return "$index, ${nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder.formatMuxFloat(a)}, ${nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder.formatMuxFloat(b)}"
}

@Composable
private fun GpsRedactedExportToggle(checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.export_redacted), color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun RcBar(label: String, value: Int) {
    val min = 1100
    val max = 1930
    val frac = ((value - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)
    val mid = ((1500 - min).toFloat() / (max - min).toFloat())
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMuted, fontSize = 12.sp)
            Text(
                value.toString(),
                color = TextPrimary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(PanelAlt, RoundedCornerShape(4.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(frac)
                    .background(Cyan.copy(alpha = 0.85f), RoundedCornerShape(4.dp)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 0.dp)
                    .fillMaxWidth(mid)
                    .height(8.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(TextPrimary.copy(alpha = 0.7f)),
                )
            }
        }
    }
}

private fun copy(context: Context, text: String, label: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun share(context: Context, text: String, subject: String, chooser: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, chooser))
}
