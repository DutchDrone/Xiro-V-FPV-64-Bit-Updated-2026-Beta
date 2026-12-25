package nl.xiro.xplorerv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.ui.fpv.SharpeningLevel
import nl.xiro.xplorerv.ui.components.BigButton
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.HonestNote
import nl.xiro.xplorerv.ui.components.SectionCard

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
        HonestNote(stringResource(R.string.settings_note))

        SectionCard(stringResource(R.string.settings_addresses)) {
            OutlinedTextField(
                value = form.cameraIp,
                onValueChange = { value -> viewModel.update { it.copy(cameraIp = value) } },
                label = { Text(stringResource(R.string.settings_camera_ip)) },
                isError = form.validation.cameraIpError != null,
                supportingText = { form.validation.cameraIpError?.let { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.flightControllerIp,
                onValueChange = { value -> viewModel.update { it.copy(flightControllerIp = value) } },
                label = { Text(stringResource(R.string.settings_fc_ip)) },
                isError = form.validation.flightControllerIpError != null,
                supportingText = { form.validation.flightControllerIpError?.let { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.repeaterIp,
                onValueChange = { value -> viewModel.update { it.copy(repeaterIp = value) } },
                label = { Text(stringResource(R.string.settings_repeater_ip)) },
                isError = form.validation.repeaterIpError != null,
                supportingText = { form.validation.repeaterIpError?.let { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.rtspUrl,
                onValueChange = { value -> viewModel.update { it.copy(rtspUrl = value) } },
                label = { Text(stringResource(R.string.settings_rtsp_url)) },
                isError = form.validation.rtspUrlError != null,
                supportingText = { form.validation.rtspUrlError?.let { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.settings_presets))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("192.168.1.254", "192.168.2.254", "192.168.1.1").forEach { ip ->
                    FilterChip(
                        selected = form.cameraIp == ip,
                        onClick = { viewModel.applyPreset(ip) },
                        label = { Text(ip) },
                    )
                }
            }
            HonestNote(stringResource(R.string.settings_presets_note))
        }

        SectionCard(stringResource(R.string.settings_rtsp_transport)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(RtspTransport.AUTO, RtspTransport.UDP, RtspTransport.TCP).forEach { option ->
                    FilterChip(
                        selected = form.rtspTransport == option,
                        onClick = { viewModel.update { it.copy(rtspTransport = option) } },
                        label = { Text(option.label(UiLanguage.dutch)) },
                    )
                }
            }
            HonestNote(stringResource(R.string.settings_rtsp_transport_note))
        }

        SectionCard(stringResource(R.string.settings_sharpening)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SharpeningLevel.entries.forEach { option ->
                    FilterChip(
                        selected = SharpeningLevel.fromStorage(form.sharpening) == option,
                        onClick = { viewModel.update { it.copy(sharpening = option.storageValue) } },
                        label = {
                            Text(
                                when (option) {
                                    SharpeningLevel.OFF -> stringResource(R.string.sharpening_off)
                                    SharpeningLevel.LOW -> stringResource(R.string.sharpening_low)
                                    SharpeningLevel.MEDIUM -> stringResource(R.string.sharpening_medium)
                                },
                            )
                        },
                    )
                }
            }
            HonestNote(stringResource(R.string.settings_sharpening_note))
        }

        SectionCard(stringResource(R.string.settings_network)) {
            OutlinedTextField(
                value = form.timeoutRaw,
                onValueChange = { value -> viewModel.update { it.copy(timeoutRaw = value) } },
                label = { Text(stringResource(R.string.settings_timeout)) },
                isError = form.validation.timeoutError != null,
                supportingText = { form.validation.timeoutError?.let { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SettingsSwitch(
                title = stringResource(R.string.settings_auto_bind),
                note = stringResource(R.string.settings_auto_bind_note),
                checked = form.autoBind,
                onChecked = { checked -> viewModel.update { it.copy(autoBind = checked) } },
            )
            SettingsSwitch(
                title = stringResource(R.string.more_auto_time_sync),
                note = stringResource(R.string.settings_auto_time_sync_note),
                checked = form.autoSyncDateTime,
                onChecked = { checked -> viewModel.update { it.copy(autoSyncDateTime = checked) } },
            )
            SettingsSwitch(
                title = stringResource(R.string.settings_battery_vibrate),
                note = stringResource(R.string.settings_battery_vibrate_note),
                checked = form.batteryVibrateEnabled,
                onChecked = { checked -> viewModel.update { it.copy(batteryVibrateEnabled = checked) } },
            )
            SettingsSwitch(
                title = stringResource(R.string.settings_battery_sound),
                note = stringResource(R.string.settings_battery_sound_note),
                checked = form.batterySoundEnabled,
                onChecked = { checked -> viewModel.update { it.copy(batterySoundEnabled = checked) } },
            )
            SettingsSwitch(
                title = stringResource(R.string.settings_heartbeat),
                note = stringResource(R.string.settings_heartbeat_note),
                checked = form.heartbeatEnabled,
                onChecked = { checked -> viewModel.update { it.copy(heartbeatEnabled = checked) } },
            )
            SettingsSwitch(
                title = stringResource(R.string.settings_probe_repeater),
                note = stringResource(R.string.settings_default_off),
                checked = form.probeFourKRepeater,
                onChecked = { checked -> viewModel.update { it.copy(probeFourKRepeater = checked) } },
            )
            SettingsSwitch(
                title = stringResource(R.string.settings_probe_7088),
                note = stringResource(R.string.settings_default_off),
                checked = form.probeTcp7088,
                onChecked = { checked -> viewModel.update { it.copy(probeTcp7088 = checked) } },
            )
        }

        if (form.savedMessage != null) {
            Text(form.savedMessage!!, color = MaterialTheme.colorScheme.primary)
        }
        BigButton(stringResource(R.string.settings_save), onClick = { viewModel.save() })
        BigOutlinedButton(stringResource(R.string.settings_restore), onClick = { viewModel.restoreDefaults() })
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    note: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            HonestNote(note)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
