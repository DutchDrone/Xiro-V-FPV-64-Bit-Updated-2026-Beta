package nl.xiro.xplorerv.ui.meer

import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.viewmodel.compose.viewModel
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppLanguage
import nl.xiro.xplorerv.data.AppMode
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.ui.AppModeCopy
import nl.xiro.xplorerv.net.SettingValueFormat
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.ui.AppViewModel
import nl.xiro.xplorerv.ui.components.InfoIconButton
import nl.xiro.xplorerv.ui.components.OptionChipRow
import nl.xiro.xplorerv.ui.components.OptionNavRow
import nl.xiro.xplorerv.ui.components.OptionSectionHeader
import nl.xiro.xplorerv.ui.components.OptionValuePill
import nl.xiro.xplorerv.ui.components.SettingInfos
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary
import nl.xiro.xplorerv.vision.HitBoxSettings

@Composable
fun MeerScreen(
    settings: AppSettings,
    wifi: WifiSnapshot,
    onRefreshWifi: () -> Unit,
    onOpenFpv: () -> Unit,
    appViewModel: AppViewModel = viewModel(),
) {
    var advancedOpen by remember { mutableStateOf(false) }
    var hitBoxOpen by remember { mutableStateOf(false) }
    if (hitBoxOpen) {
        BackHandler { hitBoxOpen = false }
        HitBoxSettingsScreen(
            settings = settings,
            onBack = { hitBoxOpen = false },
            appViewModel = appViewModel,
        )
        return
    }
    if (advancedOpen) {
        BackHandler { advancedOpen = false }
        AdvancedScreen(
            settings = settings,
            wifi = wifi,
            onRefreshWifi = onRefreshWifi,
            onOpenFpv = onOpenFpv,
            onBack = { advancedOpen = false },
            appViewModel = appViewModel,
        )
        return
    }
    val dutch = UiLanguage.dutch
    val on = stringResource(R.string.value_on)
    val off = stringResource(R.string.value_off)
    val batteryOn = settings.batteryVibrateEnabled || settings.batterySoundEnabled
    val context = LocalContext.current
    val app = context.applicationContext as XiroApp
    var gpsEraseOpen by remember { mutableStateOf(false) }
    var gpsStoreLabel by remember { mutableStateOf("—") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(dutch) {
        gpsStoreLabel = withContext(Dispatchers.IO) { app.gpsStore.storedStateLabel(dutch) }
    }
    val voiceLang = when (settings.language) {
        AppLanguage.DUTCH -> "NL"
        AppLanguage.ENGLISH -> "EN"
        AppLanguage.SYSTEM -> if (dutch) "NL" else "EN"
    }
    val voiceValue = if (settings.voiceAlertsEnabled) {
        if (dutch) "Aan · $voiceLang" else "On · $voiceLang"
    } else {
        off
    }
    if (gpsEraseOpen) {
        BackHandler { gpsEraseOpen = false }
        AlertDialog(
            onDismissRequest = { gpsEraseOpen = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        gpsEraseOpen = false
                        scope.launch {
                            val erased = withContext(Dispatchers.IO) { app.gpsStore.erase() }
                            gpsStoreLabel = withContext(Dispatchers.IO) { app.gpsStore.storedStateLabel(dutch) }
                            if (erased) {
                                Toast.makeText(context, context.getString(R.string.erase_gps_done), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("options-gps-erase-confirm"),
                ) { Text(stringResource(R.string.erase_gps_yes)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { gpsEraseOpen = false },
                    modifier = Modifier.testTag("options-gps-erase-cancel"),
                ) { Text(stringResource(R.string.erase_gps_no)) }
            },
            title = { Text(stringResource(R.string.erase_gps_confirm_title)) },
            text = { Text(stringResource(R.string.erase_gps_confirm_body)) },
            modifier = Modifier.testTag("options-gps-erase-dialog"),
        )
    }
    val simple = settings.appMode.simple
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("options-list"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "title") {
            Text(stringResource(R.string.tab_options), style = MaterialTheme.typography.headlineMedium)
        }
        item(key = "mode-header") {
            OptionSectionHeader(if (dutch) "App-modus" else "App mode", "options-section-mode")
        }
        item(key = "app-mode") {
            OptionChipRow(
                label = AppModeCopy.optionsLabel(dutch),
                value = if (simple) AppModeCopy.simpleTitle(dutch) else AppModeCopy.advancedTitle(dutch),
                options = listOf(
                    AppMode.SIMPLE.storageValue to AppModeCopy.simpleTitle(dutch),
                    AppMode.ADVANCED.storageValue to AppModeCopy.advancedTitle(dutch),
                ),
                selectedId = settings.appMode.storageValue,
                tag = "options-app-mode",
                info = SettingInfos.appMode(dutch),
                onSelect = { appViewModel.setAppMode(AppMode.fromStorage(it)) },
            )
        }
        if (!simple) {
            item(key = "display") {
                OptionSectionHeader(stringResource(R.string.options_display), "options-section-display")
            }
            item(key = "crosshair") {
                OptionChipRow(
                    label = stringResource(R.string.fpv_crosshair),
                    value = SettingValueFormat.onOff(settings.crosshairEnabled, dutch),
                    options = listOf("on" to on, "off" to off),
                    selectedId = if (settings.crosshairEnabled) "on" else "off",
                    tag = "options-crosshair",
                    info = SettingInfos.crosshair(dutch),
                    onSelect = { appViewModel.updateSettings { current -> current.copy(crosshairEnabled = it == "on") } },
                )
            }
        }
        item(key = "detect-header") {
            OptionSectionHeader(
                if (simple) AppModeCopy.hitBoxBasis(dutch) else "HitBox",
                "options-section-hitbox",
            )
        }
        item(key = "detect") {
            OptionChipRow(
                label = stringResource(R.string.opt_detection),
                value = HitBoxSettings.summary(settings, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.detectionEnabled) "on" else "off",
                tag = "options-detection",
                info = SettingInfos.detection(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(detectionEnabled = it == "on") } },
            )
        }
        if (simple) {
            item(key = "hitbox-color") {
                OptionChipRow(
                    label = stringResource(R.string.hitbox_color),
                    value = HitBoxSettings.colorName(settings.hitBoxColor, dutch),
                    options = HitBoxSettings.COLORS.map { it to HitBoxSettings.colorName(it, dutch) },
                    selectedId = settings.hitBoxColor,
                    tag = "options-hitbox-color",
                    info = SettingInfos.hitBoxColor(dutch),
                    onSelect = { appViewModel.updateSettings { current -> current.copy(hitBoxColor = it) } },
                )
            }
        } else {
            item(key = "hitbox-settings") {
                OptionNavRow(
                    label = stringResource(R.string.hitbox_settings),
                    tag = "options-hitbox-settings",
                    subtitle = SettingInfos.hitBoxModel(dutch).line(),
                    value = nl.xiro.xplorerv.vision.HitBoxModel.fromStorage(settings.hitBoxModel).chipName(dutch),
                    onClick = { hitBoxOpen = true },
                )
            }
            item(key = "stats") {
                OptionChipRow(
                    label = stringResource(R.string.fpv_stream_stats),
                    value = SettingValueFormat.onOff(settings.streamStatsVisible, dutch),
                    options = listOf("on" to on, "off" to off),
                    selectedId = if (settings.streamStatsVisible) "on" else "off",
                    tag = "options-stats",
                    info = SettingInfos.stats(dutch),
                    onSelect = { appViewModel.updateSettings { current -> current.copy(streamStatsVisible = it == "on") } },
                )
            }
        }
        item(key = "safety") {
            OptionSectionHeader(stringResource(R.string.options_safety), "options-section-safety")
        }
        item(key = "battery") {
            OptionChipRow(
                label = stringResource(R.string.opt_battery_alert),
                value = SettingValueFormat.batteryAlert(batteryOn, dutch),
                options = listOf("on" to stringResource(R.string.battery_alert_on), "off" to off),
                selectedId = if (batteryOn) "on" else "off",
                tag = "options-battery",
                info = SettingInfos.battery(dutch),
                onSelect = { selected ->
                    val enabled = selected == "on"
                    appViewModel.updateAlertSettings(
                        batteryVibrateEnabled = enabled,
                        batterySoundEnabled = enabled,
                    )
                },
            )
        }
        item(key = "gps") {
            OptionChipRow(
                label = stringResource(R.string.opt_gps_mask),
                value = SettingValueFormat.onOff(settings.gpsMasked, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.gpsMasked) "on" else "off",
                tag = "options-gps-mask",
                info = SettingInfos.gpsMask(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(gpsMasked = it == "on") } },
            )
        }
        item(key = "gps-erase") {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("options-gps-erase"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.opt_erase_gps), color = TextPrimary, modifier = Modifier.weight(1f))
                    InfoIconButton(SettingInfos.eraseGps(dutch), "options-gps-erase")
                    OptionValuePill(gpsStoreLabel, "options-gps-erase-value")
                    TextButton(
                        onClick = { gpsEraseOpen = true },
                        modifier = Modifier.testTag("options-gps-erase-button"),
                    ) { Text(stringResource(R.string.opt_erase_gps)) }
                }
                Text(
                    SettingInfos.eraseGps(dutch).line(),
                    color = TextMuted,
                    modifier = Modifier.testTag("options-gps-erase-subtitle"),
                )
            }
        }
        item(key = "stream-beep") {
            OptionChipRow(
                label = stringResource(R.string.opt_stream_alert_beep),
                value = SettingValueFormat.onOff(settings.streamAlertBeepEnabled, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.streamAlertBeepEnabled) "on" else "off",
                tag = "options-stream-beep",
                info = SettingInfos.streamAlertBeep(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(streamAlertBeepEnabled = it == "on") } },
            )
        }
        item(key = "stream-vibrate") {
            OptionChipRow(
                label = stringResource(R.string.opt_stream_alert_vibrate),
                value = SettingValueFormat.onOff(settings.streamAlertVibrateEnabled, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.streamAlertVibrateEnabled) "on" else "off",
                tag = "options-stream-vibrate",
                info = SettingInfos.streamAlertVibrate(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(streamAlertVibrateEnabled = it == "on") } },
            )
        }
        item(key = "voice") {
            OptionChipRow(
                label = stringResource(R.string.opt_voice_alerts),
                value = voiceValue,
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.voiceAlertsEnabled) "on" else "off",
                tag = "options-voice",
                info = SettingInfos.voiceAlerts(dutch),
                onSelect = { appViewModel.updateSettings { current -> current.copy(voiceAlertsEnabled = it == "on") } },
            )
        }
        if (simple) {
            item(key = "camera-basic") {
                OptionSectionHeader(AppModeCopy.cameraBasis(dutch), "options-section-camera")
            }
            item(key = "simple-time-sync") {
                OptionChipRow(
                    label = stringResource(R.string.more_auto_time_sync),
                    value = SettingValueFormat.timeSync(settings.autoSyncDateTime, dutch),
                    options = listOf("on" to on, "off" to off),
                    selectedId = if (settings.autoSyncDateTime) "on" else "off",
                    tag = "options-time-sync",
                    info = SettingInfos.timeSync(dutch),
                    onSelect = { appViewModel.updateAlertSettings(autoSyncDateTime = it == "on") },
                )
            }
        }
        item(key = "app") {
            OptionSectionHeader(stringResource(R.string.options_app), "options-section-app")
        }
        item(key = "language") {
            OptionChipRow(
                label = stringResource(R.string.opt_language),
                value = when (settings.language) {
                    AppLanguage.DUTCH -> "NL"
                    AppLanguage.ENGLISH -> "EN"
                    AppLanguage.SYSTEM -> stringResource(R.string.language_system_short)
                },
                options = listOf(
                    "nl" to "NL",
                    "en" to "EN",
                    "system" to stringResource(R.string.language_system_short),
                ),
                selectedId = settings.language.storageValue,
                tag = "options-language",
                info = SettingInfos.language(dutch),
                onSelect = { appViewModel.setLanguage(AppLanguage.fromStorage(it)) },
            )
        }
        if (!simple) {
            item(key = "advanced") {
                OptionNavRow(
                    label = stringResource(R.string.options_advanced),
                    tag = "options-advanced",
                    subtitle = if (dutch) {
                        "Camera, stream, Wi-Fi Tuning, decoder, experimentele 3001-wissel en diagnose."
                    } else {
                        "Camera, stream, Wi-Fi Tuning, decoder, experimental 3001 switch, and diagnostics."
                    },
                    onClick = { advancedOpen = true },
                )
            }
        } else {
            item(key = "switch-advanced") {
                OptionNavRow(
                    label = AppModeCopy.switchToAdvanced(dutch),
                    tag = "options-switch-advanced",
                    subtitle = if (dutch) {
                        "Toont alle camera-, stream- en diagnoseschakelaars."
                    } else {
                        "Shows every camera, stream, and diagnostic switch."
                    },
                    onClick = { appViewModel.setAppMode(AppMode.ADVANCED) },
                )
            }
        }
    }
}
