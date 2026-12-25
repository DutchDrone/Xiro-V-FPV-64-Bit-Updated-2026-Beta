package nl.xiro.xplorerv.ui.fpv

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import nl.xiro.xplorerv.R
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import nl.xiro.xplorerv.net.RecordCapacity
import nl.xiro.xplorerv.ui.FlightHaptics
import nl.xiro.xplorerv.ui.CriticalHapticGate
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.net.BitrateMath
import nl.xiro.xplorerv.net.MovieBitratePresets
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.telemetry.GpsFixSafetyTracker
import nl.xiro.xplorerv.telemetry.GpsSpeedCalculator
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.components.GpsFixSafetyIcon
import nl.xiro.xplorerv.ui.theme.Amber
import nl.xiro.xplorerv.ui.theme.Danger
import nl.xiro.xplorerv.ui.theme.OkGreen
import nl.xiro.xplorerv.ui.theme.Panel
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary

data class FpvHudModel(
    val hudVisible: Boolean,
    val fullscreen: Boolean,
    val liveRefresh: Boolean,
    val wifi: WifiSnapshot?,
    val playerState: String,
    val videoWidth: Int?,
    val videoHeight: Int?,
    val videoFps: Float?,
    val videoCodec: String?,
    val latencyMs: Long?,
    val playerError: String?,
    val heartbeatOk: Boolean?,
    val modeRaw: String?,
    val recording: Boolean,
    val recordingSeconds: Long?,
    val freeSdBytes: Long?,
    val remainingPhotos: Long?,
    val camReg: Int?,
    val firmware: String?,
    val statusChips: List<String>,
    val clockWarning: Boolean,
    val captureListening: Boolean,
    val capturePill: String,
    val captureBytesSent: Int,
    val udp6800: Udp6800LiveSnapshot? = null,
    val privacyMaskGps: Boolean = true,
    val gpsRedactedExport: Boolean = true,
    val crosshair: Boolean = false,
    val cameraOnline: Boolean = false,
    val detectionOn: Boolean = false,
    val linkSummary: String = "",
    val lastXmlError: String? = null,
    val supportedCommands: Set<Int>? = null,
    val rtspTransportLabel: String = "Auto/UDP",
    val batteryAlert: String? = null,
    val resolutionVerifyNote: String? = null,
    val bitrateVerifyNote: String? = null,
    val extraVerifyNote: String? = null,
    val capacityNote: String? = null,
    val maxRecordSeconds: Long? = null,
    val previewZoom: Float = 1f,
    val streamStatsVisible: Boolean = true,
    val streamStats: nl.xiro.xplorerv.net.StreamStatsSnapshot = nl.xiro.xplorerv.net.StreamStatsSnapshot(),
    val reconnectAttempt: Int = 0,
    val wasLive: Boolean = false,
    val heartbeatLatencyMs: Long? = null,
    val adaptiveSteppedDown: Boolean = false,
    val lastCommandRejected: Boolean = false,
    val movieBitrateKb: String? = null,
    val detectionNote: String? = null,
    val detectionCount: Int = 0,
    val hitBoxColorArgb: Long = 0xFF22C55E,
    val simpleMode: Boolean = false,
    val recordTransitioning: Boolean = false,
    val sdpAsKbps: Int? = null,
    val streamPreset: String = "sharp",
    val liveBitrateKb: String? = null,
    val showWifiHudBadge: Boolean = false,
)

private val HudShadow = Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(0f, 1f), blurRadius = 3f)
private val Tabular = TextStyle(
    color = TextPrimary,
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
    shadow = HudShadow,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BoxScope.FpvHudOverlay(
    model: FpvHudModel,
    onToggleHud: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleLiveRefresh: () -> Unit,
    onPhoto: () -> Unit,
    onToggleRecord: () -> Unit,
    onMode: () -> Unit,
    onTimeSync: () -> Unit,
    onToggleCapture: () -> Unit,
    onShareCapture: () -> Unit,
    onOpenTelemetry: () -> Unit,
    onToggleUdp6800: () -> Unit = {},
    onTogglePrivacy: () -> Unit = {},
    onToggleCrosshair: () -> Unit = {},
    onToggleGpsRedactedExport: () -> Unit = {},
    onEvDelta: (Int) -> Unit = {},
    onToggleHdr: () -> Unit = {},
    onCycleResolution: () -> Unit = {},
    onToggleDetection: () -> Unit = {},
    onLiveSize: (String) -> Unit = {},
    onLiveBitrate: (String) -> Unit = {},
    onMovieBitrate: (String) -> Unit = {},
    onPhotoSize: (String) -> Unit = {},
    onMovieSize: (String) -> Unit = {},
    onPhotoInMovie: () -> Unit = {},
    onDigitalZoom: (String) -> Unit = {},
    onAntiFlicker: (String) -> Unit = {},
    onProImage: (Int, String) -> Unit = { _, _ -> },
    onToggleStreamStats: () -> Unit = {},
    onStreamPreset: (nl.xiro.xplorerv.net.StreamQuickPreset) -> Unit = {},
    onAutoStreamPreset: () -> Unit = {},
    onPreviewZoom: (Float) -> Unit = {},
    liveSizePresets: List<String> = listOf("0", "1", "2", "3"),
    bitratePresets: List<String> = nl.xiro.xplorerv.net.NovatekCameraWrites.BITRATE_KBPS_PRESETS,
    streamPresets: List<nl.xiro.xplorerv.net.StreamQuickPreset> = nl.xiro.xplorerv.net.StreamQuickPresets.ALL,
    onSafeInsets: (topPx: Float, bottomPx: Float) -> Unit = { _, _ -> },
) {
    var sheetOpen by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val hitBoxInTopBar = HitBoxHudPlacement.inTopTelemetryBar(
        orientation = configuration.orientation,
        screenWidthDp = configuration.screenWidthDp,
        screenHeightDp = configuration.screenHeightDp,
    )
    val hapticGate = remember { CriticalHapticGate() }
    var topInsetPx by remember { mutableStateOf(0f) }
    var bottomInsetPx by remember { mutableStateOf(0f) }
    LaunchedEffect(topInsetPx, bottomInsetPx) {
        onSafeInsets(topInsetPx, bottomInsetPx)
    }
    if (sheetOpen && !model.simpleMode) {
        BackHandler { sheetOpen = false }
    }
    val gpsFixTracker = remember { GpsFixSafetyTracker() }
    val gpsFixSafe = gpsFixTracker.evaluate(model.udp6800)
    var gpsWasLocked by remember { mutableStateOf(false) }
    LaunchedEffect(gpsFixSafe) {
        if (gpsFixSafe) gpsWasLocked = true
    }
    val speedCalc = remember { GpsSpeedCalculator() }
    val speedLabel = speedCalc.update(model.udp6800)
    val gpsHasLive = model.udp6800?.let { live ->
        live.listening && !live.stale && live.lastFrame != null
    } == true
    val alerts = HudAlertEvaluator.evaluate(
        HudAlertInput(
            batteryPct = FpvHudFormat.compactBatteryPct(model.udp6800),
            gpsHasLiveTelemetry = gpsHasLive,
            gpsSafe = gpsFixSafe,
            gpsWasLocked = gpsWasLocked,
            playerState = model.playerState,
            playerError = model.playerError,
            wasLive = model.wasLive,
            reconnectAttempt = model.reconnectAttempt,
            heartbeatOk = model.heartbeatOk,
            heartbeatLatencyMs = model.heartbeatLatencyMs ?: model.latencyMs,
            adaptiveSteppedDown = model.adaptiveSteppedDown,
            freeSdBytes = model.freeSdBytes,
            maxRecordSeconds = model.maxRecordSeconds,
            recording = model.recording,
            lastXmlError = model.lastXmlError,
            lastCommandRejected = model.lastCommandRejected,
        ),
    )
    LaunchedEffect(alerts.anyCritical) {
        if (hapticGate.onSeverity(alerts.anyCritical)) {
            FlightHaptics.critical(context)
        }
    }

    if (model.crosshair) {
        Canvas(Modifier.fillMaxSize().testTag("fpv-crosshair")) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val arm = 10.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.55f), Offset(cx - arm, cy), Offset(cx + arm, cy), 1.dp.toPx(), StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.55f), Offset(cx, cy - arm), Offset(cx, cy + arm), 1.dp.toPx(), StrokeCap.Round)
        }
    }

    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .then(
                if (model.fullscreen) {
                    Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                } else {
                    Modifier
                },
            )
            .onGloballyPositioned { coords ->
                topInsetPx = coords.size.height.toFloat()
            }
            .testTag("fpv-hud-top-stack"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
    if (model.hudVisible) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                    ),
                )
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .testTag("fpv-hud-top"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(if (model.wifi?.wifiConnected == true) OkGreen else TextMuted, CircleShape)
                        .testTag("fpv-link-dot"),
                )
                Text(
                    if (model.showWifiHudBadge) {
                        nl.xiro.xplorerv.net.WifiRadarFormat.hudBadge(model.wifi?.rssiDbm, model.wifi?.channel)
                    } else {
                        FpvHudFormat.compactWifi(model.wifi?.rssiDbm)
                    },
                    style = Tabular.copy(fontSize = 11.sp),
                    modifier = Modifier.testTag("fpv-wifi"),
                )
                Text(
                    model.rtspTransportLabel.takeIf { it == "TCP" || it == "UDP" } ?: model.streamStats.transport,
                    style = Tabular.copy(fontSize = 11.sp),
                    modifier = Modifier.testTag("fpv-rtsp-transport"),
                )
                Text(
                    FpvHudFormat.compactHz(model.udp6800),
                    style = Tabular.copy(fontSize = 11.sp),
                    modifier = Modifier.testTag("fpv-udp6800"),
                )
                FpvHudFormat.compactSwitch(model.udp6800)?.let { sw ->
                    Text(sw, style = Tabular.copy(fontSize = 11.sp, color = TextMuted), modifier = Modifier.testTag("fpv-switch"))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    FpvHudFormat.compactHeading(model.udp6800),
                    style = Tabular.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.testTag("fpv-heading"),
                )
                Canvas(Modifier.width(18.dp).height(3.dp).testTag("fpv-heading-tick")) {
                    drawLine(
                        Color.White.copy(alpha = 0.8f),
                        Offset(size.width / 2f, 0f),
                        Offset(size.width / 2f, size.height),
                        1.dp.toPx(),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BatteryBadge(
                    label = FpvHudFormat.compactBattery(model.udp6800),
                    severity = alerts.battery,
                )
                if (model.captureListening || model.udp6800?.listening == true) {
                    CapturePulse()
                }
                if (model.clockWarning) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(Amber, CircleShape)
                            .testTag("fpv-clock-dot"),
                    )
                }
                if (model.batteryAlert != null) {
                    Text(
                        model.batteryAlert,
                        style = Tabular.copy(fontSize = 10.sp, color = Amber),
                        modifier = Modifier.testTag("fpv-battery-alert"),
                    )
                }
            }
            val hitBoxStatus = hitBoxStatusLabel(model)
            if (hitBoxInTopBar) {
                hitBoxStatus?.let { status ->
                    HitBoxStatusChip(status = status, accent = Color(model.hitBoxColorArgb))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!model.simpleMode) {
                    Icon(
                        painterResource(R.drawable.ic_tune),
                        contentDescription = stringResource(R.string.fpv_tune),
                        tint = TextPrimary,
                        modifier = Modifier
                            .size(32.dp)
                            .clickable { sheetOpen = true }
                            .padding(4.dp)
                            .testTag("fpv-tune"),
                    )
                }
                Icon(
                    painterResource(if (model.fullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen),
                    contentDescription = if (model.fullscreen) stringResource(R.string.fpv_window) else stringResource(R.string.fpv_fullscreen),
                    tint = TextPrimary,
                    modifier = Modifier
                        .size(32.dp)
                        .clickable(onClick = onToggleFullscreen)
                        .padding(4.dp)
                        .testTag("fpv-fullscreen"),
                )
            }
        }
    }

        if (model.hudVisible) {
            Column(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .testTag("fpv-stream-tools"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!model.simpleMode && model.streamStatsVisible) {
                    Text(
                        FpvHudFormat.displayPlayerState(model.playerState) + " · " + model.streamStats.pill() +
                            (model.sdpAsKbps?.let { " · SDP $it kbps" } ?: ""),
                        style = Tabular.copy(fontSize = 10.sp),
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .clickable(onClick = onToggleStreamStats)
                            .testTag("fpv-stream-stats"),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .testTag("fpv-stream-preset-strip"),
                ) {
                    val autoSelected = model.streamPreset == "auto"
                    Text(
                        stringResource(R.string.fpv_quick_auto),
                        style = Tabular.copy(fontSize = 10.sp, color = if (autoSelected) TextPrimary else OkGreen),
                        modifier = Modifier
                            .clickable(onClick = onAutoStreamPreset)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("fpv-stream-preset-auto"),
                    )
                    streamPresets.forEach { preset ->
                        val name = when (preset.id) {
                            "range" -> stringResource(R.string.fpv_quick_range)
                            "balanced" -> stringResource(R.string.fpv_quick_balanced)
                            else -> stringResource(R.string.fpv_quick_sharp)
                        }
                        val selected = model.streamPreset == preset.id
                        Text(
                            "$name · ${preset.liveBitrateKbps} KB/s",
                            style = Tabular.copy(fontSize = 10.sp, color = if (selected) TextPrimary else OkGreen),
                            modifier = Modifier
                                .clickable { onStreamPreset(preset) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("fpv-stream-preset-${preset.id}"),
                        )
                    }
                }
                if (model.previewZoom > 1.01f) {
                    Text(
                        stringResource(R.string.fpv_preview_zoom, PreviewZoom.label(model.previewZoom)),
                        style = Tabular.copy(fontSize = 10.sp),
                        modifier = Modifier.testTag("fpv-preview-zoom"),
                    )
                }
            }
        }

        val portraitHitBoxStatus = if (!hitBoxInTopBar) hitBoxStatusLabel(model) else null
        if (model.hudVisible && portraitHitBoxStatus != null) {
            HitBoxStatusChip(
                status = portraitHitBoxStatus,
                accent = Color(model.hitBoxColorArgb),
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            )
        }
        model.lastXmlError?.takeIf { it.isNotBlank() }?.let { hint ->
            Text(
                hint,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .padding(top = 6.dp, start = 12.dp, end = 96.dp)
                    .background(Color(0xCC1A0508), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("fpv-photo-hint"),
            )
        }
    }

    if (model.hudVisible) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(
                    if (model.fullscreen) {
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                    } else {
                        Modifier
                    },
                )
                .heightIn(min = 40.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.60f)),
                    ),
                )
                .padding(horizontal = 12.dp)
                .onGloballyPositioned { coords ->
                    bottomInsetPx = coords.size.height.toFloat()
                }
                .testTag("fpv-hud-bottom"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MicroMetric("D", FpvHudFormat.compactDistance(model.udp6800), "fpv-flight-d", severity = alerts.gps)
                GpsFixSafetyIcon(
                    safe = gpsFixSafe,
                    tag = "fpv-gps-safety",
                    size = when (alerts.gps) {
                        AlertSeverity.CRITICAL -> 18.dp
                        AlertSeverity.WARNING -> 15.dp
                        AlertSeverity.NORMAL -> 12.dp
                    },
                )
                FpvHudFormat.homeRelativeBearingDeg(model.udp6800)?.let { relative ->
                    Canvas(
                        Modifier
                            .size(12.dp)
                            .graphicsLayer { rotationZ = relative }
                            .testTag("fpv-home-arrow"),
                    ) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width / 2f, 0f)
                            lineTo(size.width, size.height)
                            lineTo(size.width / 2f, size.height * 0.72f)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(path, Color.White.copy(alpha = 0.92f))
                    }
                }
            }
            MicroMetric(
                "GPS",
                FpvHudFormat.compactGps(model.udp6800, model.privacyMaskGps),
                "fpv-flight-gps",
                onClick = onTogglePrivacy,
                severity = alerts.gps,
            )
            MicroMetric("SPD", FpvHudFormat.compactSpeed(speedLabel), "fpv-speed")
            MicroMetric(
                "SD",
                FpvHudFormat.compactSd(model.freeSdBytes) + " · " +
                    RecordCapacity.remainingEstimateLabel(model.freeSdBytes, model.movieBitrateKb),
                "fpv-sd",
                severity = alerts.sd,
            )
            MicroMetric(
                "RES",
                if (alerts.showNoVideo) UiCopy.t("BEELD WEG", "NO VIDEO") else FpvHudFormat.compactRes(model.videoWidth, model.videoHeight, model.videoFps),
                "fpv-video",
                severity = alerts.link,
            )
        }
        if (alerts.cameraWrite == AlertSeverity.CRITICAL && model.lastXmlError.isNullOrBlank()) {
            Text(
                UiCopy.t("CAM FOUT", "CAM FAIL"),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC1A0508), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("fpv-cam-fail"),
            )
        }
    } else if (model.fullscreen) {
        Icon(
            painterResource(R.drawable.ic_fullscreen_exit),
            contentDescription = stringResource(R.string.fpv_window),
            tint = TextPrimary.copy(alpha = 0.8f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .then(
                    if (model.fullscreen) {
                        Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                    } else {
                        Modifier
                    },
                )
                .padding(8.dp)
                .size(32.dp)
                .clickable(onClick = onToggleFullscreen)
                .padding(4.dp)
                .testTag("fpv-fullscreen"),
        )
    }

    if (model.hudVisible) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .size(48.dp)
                .clickable(onClick = onToggleDetection)
                .testTag("fpv-ai-toggle"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_hitbox),
                contentDescription = "HitBox",
                tint = if (model.detectionOn) Color(model.hitBoxColorArgb) else TextMuted,
                modifier = Modifier.size(28.dp),
            )
        }
    }

    if (model.cameraOnline && model.hudVisible) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(R.drawable.ic_photo),
                contentDescription = stringResource(R.string.fpv_photo_cd),
                tint = TextPrimary,
                modifier = Modifier
                    .size(28.dp)
                    .clickable(onClick = onPhoto)
                    .testTag("fpv-photo"),
            )
            Icon(
                painterResource(R.drawable.ic_record),
                contentDescription = if (model.recording) stringResource(R.string.fpv_record_stop) else stringResource(R.string.fpv_record_start),
                tint = when {
                    model.recordTransitioning -> Amber
                    model.recording -> Color(0xFFFF5A6A)
                    else -> TextPrimary
                },
                modifier = Modifier
                    .size(28.dp)
                    .clickable(enabled = !model.recordTransitioning, onClick = onToggleRecord)
                    .testTag("fpv-record"),
            )
            if (model.recording) {
                Icon(
                    painterResource(R.drawable.ic_photo),
                    contentDescription = stringResource(R.string.fpv_photo_in_movie_cd),
                    tint = TextPrimary,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable(onClick = onPhotoInMovie)
                        .testTag("fpv-photo-in-movie"),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(Color(0xFFFF5A6A), CircleShape)
                            .testTag("fpv-rec-dot"),
                    )
                    Text(
                        FpvHudFormat.recordingLabel(true, model.recordingSeconds),
                        style = Tabular.copy(fontSize = 10.sp, color = Color(0xFFFF5A6A)),
                        modifier = Modifier.testTag("fpv-rec-timer"),
                    )
                }
            }
        }
    }

    if (sheetOpen && !model.simpleMode) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState,
            containerColor = Panel,
            modifier = Modifier.testTag("fpv-sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .testTag("fpv-sheet-content"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.fpv_controls), color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                SheetToggle(
                    stringResource(R.string.fpv_hud) + ": " + if (model.hudVisible) stringResource(R.string.value_on) else stringResource(R.string.value_off),
                    model.hudVisible,
                    "fpv-hud-toggle",
                    onToggleHud,
                )
                SheetToggle(
                    stringResource(R.string.fpv_crosshair) + ": " + if (model.crosshair) stringResource(R.string.value_on) else stringResource(R.string.value_off),
                    model.crosshair,
                    "fpv-crosshair-toggle",
                    onToggleCrosshair,
                )
                Text(
                    stringResource(R.string.fpv_preview_zoom, PreviewZoom.label(model.previewZoom)),
                    color = TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.testTag("fpv-preview-zoom-sheet"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1f, 2f, 3f, 4f).forEach { step ->
                        val selected = kotlin.math.abs(model.previewZoom - step) < 0.05f
                        Text(
                            if (selected) "✓ ${step.toInt()}×" else "${step.toInt()}×",
                            color = if (selected) OkGreen else TextPrimary,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .clickable { onPreviewZoom(step) }
                                .padding(vertical = 6.dp, horizontal = 8.dp)
                                .testTag("fpv-zoom-${step.toInt()}"),
                        )
                    }
                }
                Text(
                    FpvHudFormat.homeLine(model.udp6800, model.privacyMaskGps),
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("fpv-home-line"),
                )
                SheetAction(
                    if (model.fullscreen) stringResource(R.string.fpv_window) else stringResource(R.string.fpv_fullscreen),
                    "fpv-sheet-fullscreen",
                    onToggleFullscreen,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun hitBoxStatusLabel(model: FpvHudModel): String? = when {
    !model.detectionOn -> null
    !model.detectionNote.isNullOrBlank() -> model.detectionNote
    model.detectionCount > 0 -> "HitBox ${model.detectionCount}"
    else -> "HitBox"
}

@Composable
private fun HitBoxStatusChip(
    status: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("fpv-detection-note"),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(accent, CircleShape)
                .testTag("fpv-detect-chip"),
        )
        Text(status, style = Tabular.copy(fontSize = 11.sp, color = accent))
    }
}

@Composable
private fun CapturePulse() {
    val pulse = rememberInfiniteTransition(label = "capture-pulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "capture-alpha",
    )
    Box(
        Modifier
            .size(6.dp)
            .background(OkGreen.copy(alpha = alpha), CircleShape)
            .testTag("fpv-capture-dot"),
    )
}

@Composable
private fun BatteryBadge(label: String, severity: AlertSeverity) {
    val blink = remember { Animatable(1f) }
    val critical = HudAlertEvaluator.batteryShouldBlink(severity)
    LaunchedEffect(critical) {
        if (!critical) {
            blink.snapTo(1f)
            return@LaunchedEffect
        }
        while (true) {
            blink.animateTo(0.35f, tween(400))
            blink.animateTo(1f, tween(400))
        }
    }
    val color = when (severity) {
        AlertSeverity.CRITICAL -> Danger
        AlertSeverity.WARNING -> Amber
        AlertSeverity.NORMAL -> TextPrimary
    }
    val font = when (severity) {
        AlertSeverity.CRITICAL -> 16.sp
        AlertSeverity.WARNING -> 13.sp
        AlertSeverity.NORMAL -> 11.sp
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .graphicsLayer { alpha = if (critical) blink.value else 1f }
            .then(
                if (severity == AlertSeverity.NORMAL) {
                    Modifier
                } else {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC12080A))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                },
            )
            .testTag("fpv-battery"),
    ) {
        Icon(
            painterResource(R.drawable.ic_battery),
            contentDescription = stringResource(R.string.fpv_battery_cd),
            tint = color,
            modifier = Modifier.size(if (severity == AlertSeverity.CRITICAL) 16.dp else 12.dp),
        )
        Text(label, style = Tabular.copy(fontSize = font, color = color, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun MicroMetric(
    label: String,
    value: String,
    tag: String,
    onClick: (() -> Unit)? = null,
    severity: AlertSeverity = AlertSeverity.NORMAL,
) {
    val color = when (severity) {
        AlertSeverity.CRITICAL -> Danger
        AlertSeverity.WARNING -> Amber
        AlertSeverity.NORMAL -> TextPrimary
    }
    val valueSize = when (severity) {
        AlertSeverity.CRITICAL -> 16.sp
        AlertSeverity.WARNING -> 13.sp
        AlertSeverity.NORMAL -> 12.sp
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(
                if (severity == AlertSeverity.NORMAL) {
                    Modifier
                } else {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC12080A))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                },
            )
            .testTag(tag),
    ) {
        Text(label, color = if (severity == AlertSeverity.NORMAL) TextMuted else color, fontSize = 9.sp, style = TextStyle(shadow = HudShadow, fontFeatureSettings = "tnum"))
        Text(value, style = Tabular.copy(fontSize = valueSize, color = color, fontWeight = if (severity == AlertSeverity.CRITICAL) FontWeight.Bold else FontWeight.Medium))
    }
}

@Composable
private fun SheetToggle(label: String, checked: Boolean, tag: String, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = TextPrimary, fontSize = 15.sp)
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetRow(values: List<String>, tagPrefix: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        values.forEach { value ->
            Text(
                value,
                color = TextPrimary,
                fontSize = 14.sp,
                modifier = Modifier
                    .clickable { onPick(value) }
                    .padding(vertical = 4.dp)
                    .testTag("$tagPrefix-$value"),
            )
        }
    }
}

@Composable
private fun CompactField(value: String, onValue: (String) -> Unit, label: String, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    )
}

@Composable
private fun SheetAction(label: String, tag: String, onClick: () -> Unit) {
    Text(
        label,
        color = TextPrimary,
        fontSize = 15.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(tag),
    )
}
