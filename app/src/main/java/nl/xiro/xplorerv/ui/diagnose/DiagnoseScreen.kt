package nl.xiro.xplorerv.ui.diagnose

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.media3.common.util.UnstableApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.ui.components.BigButton
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.HonestNote
import nl.xiro.xplorerv.ui.components.KeyValueRow
import nl.xiro.xplorerv.ui.components.SectionCard
import nl.xiro.xplorerv.ui.theme.Amber
import nl.xiro.xplorerv.ui.theme.OkGreen
import nl.xiro.xplorerv.ui.theme.TextMuted

@OptIn(UnstableApi::class)
@Composable
fun DiagnoseScreen(
    settings: AppSettings,
    wifi: WifiSnapshot,
    onRefreshWifi: () -> Unit,
    onOpenFpv: () -> Unit,
    viewModel: DiagnoseViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val yes = stringResource(R.string.yes)
    val no = stringResource(R.string.no)
    val unknown = stringResource(R.string.unknown)
    val dash = stringResource(R.string.unknown_dash)
    val shareTitle = stringResource(R.string.diagnose_share_title)
    val shareChooser = stringResource(R.string.diagnose_share_chooser)

    LaunchedEffect(state.entries.size) {
        if (state.entries.isNotEmpty()) {
            listState.animateScrollToItem(state.entries.lastIndex + 2)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("diagnose-list"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.diagnose_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            HonestNote(stringResource(R.string.diagnose_honest))
        }
        item {
            val crash = nl.xiro.xplorerv.diag.CrashLogStore.readSanitized(context)
            SectionCard(stringResource(R.string.advanced_crash_log)) {
                Text(
                    crash ?: stringResource(R.string.advanced_crash_none),
                    color = TextMuted,
                    modifier = Modifier.testTag("diagnose-crash-log"),
                )
            }
        }
        item {
            SectionCard(stringResource(R.string.diagnose_extender)) {
                HonestNote(stringResource(R.string.diagnose_extender_note))
                HonestNote(stringResource(R.string.diagnose_test_targets, settings.cameraIp, settings.flightControllerIp))
            }
        }
        item {
            val rtsp = (context.applicationContext as nl.xiro.xplorerv.XiroApp).rtspSession.ui.collectAsStateWithLifecycle().value
            SectionCard(if (nl.xiro.xplorerv.data.UiLanguage.dutch) "Live stream" else "Live stream") {
                KeyValueRow("fps", rtsp.measuredFps?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: dash)
                KeyValueRow(
                    "kbps",
                    rtsp.measuredBytesPerSec?.let { ((it * 8L) / 1000L).toString() } ?: dash,
                )
                KeyValueRow("SDP b=AS", rtsp.sdpAsKbps?.let { "$it kbps" } ?: dash)
                KeyValueRow("stalls", rtsp.stallCount.toString())
                KeyValueRow("transport", rtsp.rtpTransport)
            }
        }
        item {
            SectionCard(stringResource(R.string.diagnose_wifi)) {
                KeyValueRow(stringResource(R.string.diagnose_connected), if (wifi.wifiConnected) yes else no)
                KeyValueRow(
                    stringResource(R.string.diagnose_ssid),
                    wifi.ssid ?: if (wifi.ssidPermissionGranted) unknown else stringResource(R.string.diagnose_permission_missing),
                )
                KeyValueRow(stringResource(R.string.diagnose_device_ip), wifi.deviceIp ?: unknown)
                KeyValueRow(stringResource(R.string.diagnose_gateway), wifi.gateway ?: unknown)
                KeyValueRow(stringResource(R.string.diagnose_subnet), wifi.subnet ?: unknown)
                KeyValueRow(stringResource(R.string.diagnose_wifi_bound), if (wifi.wifiBound) yes else no)
                KeyValueRow(stringResource(R.string.diagnose_rssi), wifi.rssiDbm?.let { "$it dBm" } ?: dash)
                KeyValueRow(stringResource(R.string.diagnose_link), wifi.linkSpeedMbps?.let { "$it Mbps" } ?: dash)
                KeyValueRow(stringResource(R.string.diagnose_channel), wifi.channel?.let { "ch $it · ${wifi.frequencyMhz ?: "—"} MHz" } ?: dash)
                KeyValueRow(stringResource(R.string.diagnose_rssi_age), wifi.rssiAgeMs?.let { "$it ms" } ?: dash)
                KeyValueRow(stringResource(R.string.diagnose_network), "${wifi.bindState} · epoch ${wifi.networkEpoch}")
                KeyValueRow(
                    stringResource(R.string.diagnose_wifi_lock),
                    "acquired=${wifi.wifiLockAcquired} refCount=${wifi.wifiLockRefCount} lastError=${wifi.wifiLockLastError ?: "—"}",
                )
                KeyValueRow(stringResource(R.string.diagnose_signal), wifi.signalBars?.let { "$it" } ?: dash)
                KeyValueRow(
                    stringResource(R.string.diagnose_mobile),
                    if (wifi.mobileDataActive) {
                        stringResource(R.string.diagnose_mobile_active)
                    } else {
                        stringResource(R.string.diagnose_mobile_unseen)
                    },
                )
                if (wifi.note != null) HonestNote(wifi.note)
                BigOutlinedButton(stringResource(R.string.diagnose_refresh_wifi), onRefreshWifi)
            }
        }
        item {
            SectionCard(stringResource(R.string.diagnose_full_test)) {
                HonestNote(stringResource(R.string.diagnose_timeout, settings.requestTimeoutMs))
                BigButton(
                    text = if (state.running) {
                        stringResource(R.string.diagnose_test_running)
                    } else {
                        stringResource(R.string.diagnose_full_test)
                    },
                    onClick = { viewModel.runFullTest(settings) },
                    enabled = !state.running,
                )
                BigButton(
                    text = if (state.rtspResponded) {
                        stringResource(R.string.diagnose_open_fpv_ok)
                    } else {
                        stringResource(R.string.diagnose_open_fpv)
                    },
                    onClick = onOpenFpv,
                    container = if (state.rtspResponded) OkGreen else Amber,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigOutlinedButton(
                        stringResource(R.string.copy),
                        onClick = { copyReport(context, viewModel.reportText(), shareTitle) },
                        modifier = Modifier.weight(1f),
                        enabled = state.entries.isNotEmpty(),
                    )
                    BigOutlinedButton(
                        stringResource(R.string.share),
                        onClick = { shareReport(context, viewModel.reportText(), shareTitle, shareChooser) },
                        modifier = Modifier.weight(1f),
                        enabled = state.entries.isNotEmpty(),
                    )
                }
                BigOutlinedButton(stringResource(R.string.diagnose_clear_log), onClick = { viewModel.clear() }, enabled = !state.running)
            }
        }
        item {
            SectionCard(stringResource(R.string.diagnose_bundle)) {
                HonestNote(stringResource(R.string.diagnose_bundle_note))
                BigButton(
                    stringResource(R.string.diagnose_bundle),
                    onClick = { viewModel.exportBundle(settings, gpsRedacted = true) },
                    enabled = !state.bundleBusy,
                )
                if (state.bundleText != null) {
                    Text(state.bundleText!!, color = TextMuted, modifier = Modifier.testTag("diagnose-bundle-text"))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigOutlinedButton(
                            stringResource(R.string.copy),
                            onClick = { copyReport(context, state.bundleText!!, shareTitle) },
                            modifier = Modifier.weight(1f),
                        )
                        BigOutlinedButton(
                            stringResource(R.string.diagnose_bundle_share),
                            onClick = { shareReport(context, state.bundleText!!, shareTitle, shareChooser) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.diagnose_telemetry)) {
                HonestNote(stringResource(R.string.diagnose_telemetry_note))
            }
        }
        item {
            Text(stringResource(R.string.diagnose_log), style = MaterialTheme.typography.titleLarge)
        }
        if (state.entries.isEmpty()) {
            item { HonestNote(stringResource(R.string.diagnose_no_results)) }
        }
        items(state.entries) { entry ->
            SectionCard("${entry.level} · ${entry.title}") {
                Text(entry.formatted(), color = TextMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun copyReport(context: Context, text: String, title: String) {
    nl.xiro.xplorerv.diag.UnifiedLogShare.copyToClipboard(context, text, title)
}

private fun shareReport(context: Context, text: String, title: String, chooser: String) {
    nl.xiro.xplorerv.diag.UnifiedLogShare.shareText(
        context,
        text,
        title,
        chooser,
        "xiro-v-companion-diagnose.txt",
    )
}
