package nl.xiro.xplorerv.ui.meer

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.BuildConfig
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.firmware.FirmwareBadge
import nl.xiro.xplorerv.firmware.FirmwareDevice
import nl.xiro.xplorerv.firmware.FirmwareReference
import nl.xiro.xplorerv.firmware.FirmwareReferenceCatalog
import nl.xiro.xplorerv.firmware.FirmwareVersionCompare
import nl.xiro.xplorerv.ui.AppViewModel
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.HonestNote
import nl.xiro.xplorerv.ui.components.KeyValueRow
import nl.xiro.xplorerv.ui.components.SectionCard
import nl.xiro.xplorerv.ui.theme.Amber
import nl.xiro.xplorerv.ui.theme.Cyan
import nl.xiro.xplorerv.ui.theme.OkGreen
import nl.xiro.xplorerv.ui.theme.TextMuted

@Composable
fun SystemInfoScreen(
    settings: AppSettings,
    liveCameraFirmware: String?,
    onBack: () -> Unit,
    appViewModel: AppViewModel = viewModel(),
) {
    val dash = stringResource(R.string.unknown_dash)
    val bundleText by appViewModel.bundleText.collectAsStateWithLifecycle()
    val bundleBusy by appViewModel.bundleBusy.collectAsStateWithLifecycle()
    LaunchedEffect(settings.cameraIp) {
        appViewModel.refreshCameraFirmware()
    }
    val cameraLive = liveCameraFirmware?.takeIf { it.isNotBlank() }
        ?: settings.lastSeenCameraFirmware.takeIf { it.isNotBlank() }
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("system-info"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BigOutlinedButton(stringResource(R.string.system_info_back), onBack)
        Text(stringResource(R.string.system_info_title), style = MaterialTheme.typography.headlineMedium)

        SectionCard(stringResource(R.string.system_info_app)) {
            KeyValueRow(stringResource(R.string.system_info_version), BuildConfig.VERSION_NAME)
            KeyValueRow(stringResource(R.string.system_info_build), BuildConfig.VERSION_CODE.toString())
            KeyValueRow(
                stringResource(R.string.system_info_abi),
                Build.SUPPORTED_ABIS.firstOrNull() ?: dash,
            )
        }

        SectionCard(stringResource(R.string.system_info_firmware)) {
            FirmwareRow(
                title = stringResource(R.string.firmware_camera),
                live = cameraLive,
                lastSeen = settings.lastSeenCameraFirmware.takeIf { it.isNotBlank() },
                installedForBadge = cameraLive,
                device = FirmwareDevice.CAMERA,
                dash = dash,
            )
            BigOutlinedButton(
                stringResource(R.string.firmware_refresh_camera),
                onClick = { appViewModel.refreshCameraFirmware() },
            )
            ManualFirmwareRow(
                title = stringResource(R.string.firmware_fc),
                value = settings.manualFcFirmware,
                device = FirmwareDevice.FLIGHT_CONTROLLER,
                dash = dash,
                onSave = { appViewModel.saveManualFirmware(FirmwareDevice.FLIGHT_CONTROLLER, it) },
            )
            ManualFirmwareRow(
                title = stringResource(R.string.firmware_gimbal),
                value = settings.manualGimbalFirmware,
                device = FirmwareDevice.GIMBAL,
                dash = dash,
                onSave = { appViewModel.saveManualFirmware(FirmwareDevice.GIMBAL, it) },
            )
            ManualFirmwareRow(
                title = stringResource(R.string.firmware_extender),
                value = settings.manualExtenderFirmware,
                device = FirmwareDevice.RANGE_EXTENDER,
                dash = dash,
                onSave = { appViewModel.saveManualFirmware(FirmwareDevice.RANGE_EXTENDER, it) },
            )
            HonestNote(stringResource(R.string.firmware_safety_note))
            HonestNote(FirmwareReferenceCatalog.assistantFootnote(UiLanguage.dutch))
        }

        SectionCard(stringResource(R.string.system_info_bundle)) {
            HonestNote(stringResource(R.string.diagnose_bundle_note))
            BigOutlinedButton(
                stringResource(R.string.diagnose_bundle),
                onClick = { appViewModel.exportDiagnosticBundle(gpsRedacted = true) },
            )
            if (bundleBusy) HonestNote(stringResource(R.string.diagnose_test_running))
            if (bundleText != null) {
                Text(bundleText!!, color = TextMuted, modifier = Modifier.testTag("system-info-bundle-text"))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FirmwareRow(
    title: String,
    live: String?,
    lastSeen: String?,
    installedForBadge: String?,
    device: FirmwareDevice,
    dash: String,
) {
    val reference = FirmwareReferenceCatalog.reference(device)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            BadgeChip(
                badge = FirmwareVersionCompare.badge(installedForBadge, reference.latestOfficialVersion),
                noOfficial = reference.latestOfficialVersion == null,
            )
        }
        KeyValueRow(stringResource(R.string.firmware_live), live ?: dash)
        KeyValueRow(stringResource(R.string.firmware_last_seen), lastSeen ?: dash)
        ReferenceDetails(reference, dash)
    }
}

@Composable
private fun ManualFirmwareRow(
    title: String,
    value: String,
    device: FirmwareDevice,
    dash: String,
    onSave: (String) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value) }
    val reference = FirmwareReferenceCatalog.reference(device)
    val shown = value.takeIf { it.isNotBlank() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            BadgeChip(
                badge = FirmwareVersionCompare.badge(shown, reference.latestOfficialVersion),
                noOfficial = reference.latestOfficialVersion == null,
            )
        }
        KeyValueRow(stringResource(R.string.firmware_live), shown ?: dash)
        OutlinedTextField(
            value = draft,
            onValueChange = {
                draft = it
                onSave(it)
            },
            label = { Text(stringResource(R.string.firmware_manual)) },
            placeholder = { Text(stringResource(R.string.firmware_manual_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ReferenceDetails(reference, dash)
    }
}

@Composable
private fun ReferenceDetails(reference: FirmwareReference, dash: String) {
    val dutch = UiLanguage.dutch
    val context = LocalContext.current
    KeyValueRow(
        stringResource(R.string.firmware_reference),
        reference.latestOfficialVersion ?: stringResource(R.string.firmware_no_official),
    )
    KeyValueRow(stringResource(R.string.firmware_release_date), reference.releaseDate ?: dash)
    KeyValueRow(stringResource(R.string.firmware_archive_file), reference.archiveFilename ?: dash)
    KeyValueRow(stringResource(R.string.firmware_archive_status), reference.archiveStatus(dutch))
    HonestNote(reference.note(dutch))
    val url = reference.verifiedUrl
    if (!url.isNullOrBlank()) {
        Text(
            stringResource(R.string.firmware_reference_url),
            color = TextMuted,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            url,
            color = Cyan,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    } catch (_: Exception) {
                    }
                }
                .testTag("system-info-camera-url"),
        )
        Text(
            stringResource(R.string.firmware_open_reference),
            color = TextMuted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun BadgeChip(badge: FirmwareBadge, noOfficial: Boolean) {
    val (label, color) = when {
        noOfficial -> stringResource(R.string.firmware_badge_no_update) to TextMuted
        badge == FirmwareBadge.UP_TO_DATE -> stringResource(R.string.firmware_badge_up_to_date) to OkGreen
        badge == FirmwareBadge.OLDER -> stringResource(R.string.firmware_badge_older) to Amber
        else -> stringResource(R.string.firmware_badge_unknown) to TextMuted
    }
    Text(
        label,
        color = Color.White,
        modifier = Modifier
            .background(color.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
