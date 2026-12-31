package nl.xiro.xplorerv.ui.fpv

import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import nl.xiro.xplorerv.net.LowLatencyPlayback
import nl.xiro.xplorerv.net.RtspDiagnostics
import nl.xiro.xplorerv.net.StreamQuickPresets
import nl.xiro.xplorerv.net.StreamStatsSnapshot
import nl.xiro.xplorerv.net.StreamStatsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.stringResource
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.net.NovatekCameraWrites
import nl.xiro.xplorerv.net.NovatekCommands
import nl.xiro.xplorerv.net.WifiSnapshot
import nl.xiro.xplorerv.telemetry.LinkEventLog
import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.vision.DetectionBox
import nl.xiro.xplorerv.ui.FlightHaptics
import nl.xiro.xplorerv.ui.locale.findActivity
import nl.xiro.xplorerv.vision.ObjectDetectorEngine
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(UnstableApi::class)
@Composable
fun FpvScreen(
    settings: AppSettings,
    fullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit,
    onOpenTelemetry: () -> Unit,
    viewModel: FpvViewModel = viewModel(),
    appViewModel: nl.xiro.xplorerv.ui.AppViewModel = viewModel(),
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val shareSubject = stringResource(R.string.telemetry_clip)
    val shareChooser = stringResource(R.string.share_telemetry)
    val app = context.applicationContext as XiroApp
    val commandState by viewModel.state.collectAsStateWithLifecycle()
    val rtspUi by viewModel.rtspUi.collectAsStateWithLifecycle()
    val wifi by app.networkManager.snapshot.collectAsStateWithLifecycle()
    val adaptiveSnapshot by nl.xiro.xplorerv.net.AdaptiveStreamStore.snapshot.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val dutchUi = nl.xiro.xplorerv.data.UiLanguage.dutch
    val languageKey = settings.language

    var transport by remember(settings.rtspTransport) { mutableStateOf(settings.rtspTransport) }
    val forceTcpFallback = rtspUi.forceTcpFallback
    val reconnectAttempt = rtspUi.reconnectAttempt
    val playerState = rtspUi.playerState
    val playerError = rtspUi.playerError
    var hudVisible by remember { mutableStateOf(true) }
    val liveRefresh = settings.liveRefreshEnabled
    val videoWidth = rtspUi.videoWidth
    val videoHeight = rtspUi.videoHeight
    val videoFps = rtspUi.measuredFps ?: rtspUi.videoFps
    val videoCodec = rtspUi.videoCodec
    var modePar by remember { mutableIntStateOf(1) }
    val privacyMaskGps = settings.gpsMasked
    val gpsRedactedExport = settings.gpsRedacted
    val crosshair = settings.crosshairEnabled
    val detectionOn = settings.detectionEnabled
    var detections by remember { mutableStateOf<List<DetectionBox>>(emptyList()) }
    var detectionNote by remember { mutableStateOf<String?>(null) }
    val lastReadyAt = rtspUi.lastReadyAt
    val bufferingSince = rtspUi.bufferingSince
    var previewZoom by remember { mutableStateOf(PreviewZoom.RESET) }
    val droppedFrames = rtspUi.droppedFrames
    val observedBitrateBps = rtspUi.observedBitrateBps
    val wasLive = rtspUi.wasLive
    var adaptiveSteppedDown by remember { mutableStateOf(false) }
    val playerStateLatest = androidx.compose.runtime.rememberUpdatedState(playerState)
    val droppedLatest = androidx.compose.runtime.rememberUpdatedState(droppedFrames)
    val bitrateLatest = androidx.compose.runtime.rememberUpdatedState(observedBitrateBps)
    val wifiLatest = androidx.compose.runtime.rememberUpdatedState(wifi)
    val settingsLatest = androidx.compose.runtime.rememberUpdatedState(settings)
    val playerErrorLatest = androidx.compose.runtime.rememberUpdatedState(playerError)
    val wasLiveLatest = androidx.compose.runtime.rememberUpdatedState(wasLive)
    val reconnectLatest = androidx.compose.runtime.rememberUpdatedState(reconnectAttempt)
    val adaptiveLatest = androidx.compose.runtime.rememberUpdatedState(adaptiveSteppedDown)
    val streamStatsVisible = settings.streamStatsVisible
    val textureViewState = remember { mutableStateOf<TextureView?>(null) }
    val textureAttachGate = remember { TextureAttachGate() }
    val sharpening = SharpeningLevel.fromStorage(settings.sharpening)
    var topSafePx by remember { mutableStateOf(0f) }
    var bottomSafePx by remember { mutableStateOf(0f) }
    var highlightedBox by remember { mutableStateOf<DetectionBox?>(null) }
    var highlightSeenAtMs by remember { mutableStateOf(0L) }
    val detectionsLatest = androidx.compose.runtime.rememberUpdatedState(detections)
    val videoWidthLatest = androidx.compose.runtime.rememberUpdatedState(videoWidth)
    val videoHeightLatest = androidx.compose.runtime.rememberUpdatedState(videoHeight)
    val hitBoxCapture = remember { nl.xiro.xplorerv.vision.HitBoxFrameCapture() }
    val hitBoxTracker = remember { nl.xiro.xplorerv.vision.HitBoxTracker() }
    val hitBoxInferenceBusy = remember { AtomicBoolean(false) }
    val hitBoxReleasePending = remember { AtomicBoolean(false) }

    var streamSheetOpen by remember { mutableStateOf(false) }
    var streamPresetApplied by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        viewModel.setFlyTabVisible(true)
        onDispose {
            viewModel.detachSurface()
            viewModel.setFlyTabVisible(false)
            if (!hitBoxInferenceBusy.get()) {
                hitBoxCapture.release()
            } else {
                hitBoxReleasePending.set(true)
            }
            hitBoxTracker.reset()
            onFullscreenChange(false)
        }
    }

    if (fullscreen) {
        BackHandler { onFullscreenChange(false) }
    }

    DisposableEffect(fullscreen) {
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        WindowCompat.setDecorFitsSystemWindows(activity.window, !fullscreen)
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            WindowCompat.setDecorFitsSystemWindows(activity.window, true)
        }
    }

    LaunchedEffect(
        settings.rtspUrl,
        settings.bufferPreset,
        settings.rtspTransport,
        settings.autoBindDroneWifi,
        settings.decoderLowLatency,
    ) {
        viewModel.syncRtsp(settings)
    }

    LaunchedEffect(settings.rtspUrl, settings.cameraIp) {
        viewModel.probeClock(settings)
        viewModel.refreshCapture()
        viewModel.discoverCapabilities(settings)
    }

    DisposableEffect(lifecycleOwner) {
        viewModel.startUdp6800()
        onDispose { }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refreshCapture()
                viewModel.onFlightSafetyTick(
                    settings = settingsLatest.value,
                    playerState = playerStateLatest.value,
                    playerError = playerErrorLatest.value,
                    wasLive = wasLiveLatest.value,
                    reconnectAttempt = reconnectLatest.value,
                    rssiDbm = wifiLatest.value.rssiDbm,
                    adaptiveSteppedDown = adaptiveLatest.value,
                )
                delay(500)
            }
        }
    }

    LaunchedEffect(liveRefresh, settings.cameraIp, lifecycleOwner) {
        if (!liveRefresh) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var interval = nl.xiro.xplorerv.net.CameraPollPolicy.HUD_POLL_MS
            while (true) {
                if (playerStateLatest.value != FpvHudFormat.PLAYER_LIVE) {
                    delay(1000)
                    continue
                }
                val ok = viewModel.pollHud(settingsLatest.value)
                interval = if (ok) {
                    nl.xiro.xplorerv.net.CameraPollPolicy.HUD_POLL_MS
                } else {
                    (interval * 2).coerceAtMost(nl.xiro.xplorerv.net.CameraPollPolicy.HUD_POLL_MAX_MS)
                }
                delay(interval)
            }
        }
    }

    LaunchedEffect(lifecycleOwner, settings.cameraIp) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (playerStateLatest.value == FpvHudFormat.PLAYER_LIVE) {
                    viewModel.heartbeat(settingsLatest.value)
                }
                delay(nl.xiro.xplorerv.net.CameraPollPolicy.HEARTBEAT_MS)
            }
        }
    }

    LaunchedEffect(settings.streamPreset, lifecycleOwner) {
        if (settings.streamPreset != "auto") {
            adaptiveSteppedDown = false
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastDropped = droppedLatest.value
            var lastAt = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
            var machine = nl.xiro.xplorerv.net.AdaptiveStreamStore.snapshot.value
            var wasConnected = false
            while (isActive) {
                delay(1000)
                val now = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
                val live = playerStateLatest.value == FpvHudFormat.PLAYER_LIVE
                if (live && !wasConnected) {
                    machine = nl.xiro.xplorerv.net.AdaptiveStreamMachine.onReconnected(machine)
                }
                wasConnected = live
                val droppedNow = droppedLatest.value
                val dt = ((now - lastAt).coerceAtLeast(1L)) / 1000f
                val dropRate = (droppedNow - lastDropped).coerceAtLeast(0) / dt
                lastDropped = droppedNow
                lastAt = now
                val expected = machine.rung.bitrateKbps.toIntOrNull()?.times(1024 * 8)
                val sample = nl.xiro.xplorerv.net.AdaptiveLinkSample(
                    nowMs = now,
                    connected = live,
                    stalled = playerStateLatest.value == FpvHudFormat.PLAYER_BUFFERING ||
                        playerStateLatest.value == FpvHudFormat.PLAYER_ERROR,
                    reconnectsInWindow = if (reconnectAttempt > 0) 1 else 0,
                    dropRatePerSec = dropRate,
                    observedBitrateBps = bitrateLatest.value,
                    expectedBitrateBps = expected,
                    heartbeatTimeout = viewModel.state.value.heartbeatOk == false,
                    heartbeatLatencyMs = viewModel.state.value.heartbeatLatencyMs,
                    rssiDbm = wifiLatest.value.rssiDbm,
                    recording = viewModel.state.value.recordingGuess,
                    recordCooldown = viewModel.inRecordCooldown(),
                )
                val (next, action) = nl.xiro.xplorerv.net.AdaptiveStreamMachine.tick(machine, sample)
                machine = next
                if (action != null) {
                    val ok = viewModel.applyAdaptiveLive(settingsLatest.value, action)
                    if (!ok) {
                        val cmd = when (action) {
                            is nl.xiro.xplorerv.net.AdaptiveAction.SetBitrate -> 2014
                            is nl.xiro.xplorerv.net.AdaptiveAction.SetResolution -> 2010
                        }
                        machine = nl.xiro.xplorerv.net.AdaptiveStreamMachine.onRejected(machine, cmd)
                    } else {
                        adaptiveSteppedDown = machine.rung.ordinal > nl.xiro.xplorerv.net.AdaptiveRung.BALANCED.ordinal
                    }
                }
                nl.xiro.xplorerv.net.AdaptiveStreamStore.publish(
                    machine,
                    "Auto ${machine.rung.id} ${machine.lastAction ?: ""}".trim(),
                )
            }
        }
    }

    LaunchedEffect(
        playerState,
        settings.streamPreset,
        commandState.statusChips,
        commandState.recordingGuess,
        commandState.isRecordTransitioning,
    ) {
        if (playerState != FpvHudFormat.PLAYER_LIVE) return@LaunchedEffect
        if (settings.streamPreset == "auto") return@LaunchedEffect
        if (commandState.recordingGuess || commandState.isRecordTransitioning) return@LaunchedEffect
        val preset = StreamQuickPresets.ALL.firstOrNull { it.id == settings.streamPreset } ?: return@LaunchedEffect
        if (streamPresetApplied == settings.streamPreset) return@LaunchedEffect
        streamPresetApplied = settings.streamPreset
        viewModel.changeStream(
            settings,
            liveSizePar = preset.liveSizePar,
            liveBitrateKbps = preset.liveBitrateKbps,
            persistId = settings.streamPreset,
            fallbackLiveSizePar = preset.fallbackLiveSizePar,
        )
    }

    val personAlertGate = remember { nl.xiro.xplorerv.vision.PersonAlertGate() }
    LaunchedEffect(detectionOn, settings.hitBoxTapHighlight) {
        if (!detectionOn || !settings.hitBoxTapHighlight) highlightedBox = null
    }
    LaunchedEffect(detectionOn, settings.hitBoxConfidencePct, settings.hitBoxModel, commandState.hitBoxPaused, dutchUi, languageKey) {
        if (!detectionOn) {
            detections = emptyList()
            detectionNote = null
            highlightedBox = null
            personAlertGate.reset()
            hitBoxTracker.reset()
            nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                nl.xiro.xplorerv.vision.HitBoxRuntimeKind.OFF,
                dutch = dutchUi,
            )
            return@LaunchedEffect
        }
        if (commandState.hitBoxPaused) {
            detections = emptyList()
            detectionNote = null
            highlightedBox = null
            personAlertGate.reset()
            hitBoxTracker.reset()
            nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                nl.xiro.xplorerv.vision.HitBoxRuntimeKind.OFF,
                dutch = dutchUi,
            )
            return@LaunchedEffect
        }
        var engine: nl.xiro.xplorerv.vision.ObjectDetectorEngine? = null
        val session = nl.xiro.xplorerv.vision.DetectionSession()
        try {
            while (isActive && detectionOn) {
                val liveSettings = settingsLatest.value
                val interval = nl.xiro.xplorerv.vision.HitBoxSettings.intervalMs(liveSettings.hitBoxFps)
                if (playerStateLatest.value != FpvHudFormat.PLAYER_LIVE) {
                    detections = emptyList()
                    detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                        nl.xiro.xplorerv.vision.HitBoxRuntimeKind.WAITING_VIDEO,
                        dutch = dutchUi,
                    )
                    highlightedBox = null
                    personAlertGate.reset()
                    hitBoxTracker.reset()
                    nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                        nl.xiro.xplorerv.vision.HitBoxRuntimeKind.WAITING_VIDEO,
                        dutch = dutchUi,
                    )
                    delay(interval)
                    continue
                }
                if (engine == null) {
                    detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                        nl.xiro.xplorerv.vision.HitBoxRuntimeKind.LOADING_MODEL,
                        dutch = dutchUi,
                    )
                    nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                        nl.xiro.xplorerv.vision.HitBoxRuntimeKind.LOADING_MODEL,
                        dutch = dutchUi,
                    )
                    val model = nl.xiro.xplorerv.vision.HitBoxModel.fromStorage(liveSettings.hitBoxModel)
                    val created = try {
                        nl.xiro.xplorerv.vision.DetectionRuntime.hotSwap(
                            context = context,
                            current = null,
                            scoreThreshold = nl.xiro.xplorerv.vision.HitBoxSettings.hysteresisFloor(liveSettings.hitBoxConfidencePct),
                            modelAsset = model.assetName,
                            tracker = hitBoxTracker,
                        )
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (t: Throwable) {
                        nl.xiro.xplorerv.vision.HitBoxRuntime.logError("init", t)
                        Result.failure(t)
                    }
                    engine = created.getOrElse { error ->
                        detections = emptyList()
                        val reason = nl.xiro.xplorerv.vision.HitBoxRuntime.userMessage(error, dutchUi)
                        detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                            nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                            dutch = dutchUi,
                        )
                        nl.xiro.xplorerv.vision.HitBoxRuntime.logError("init", error)
                        nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                            kind = nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                            reason = reason,
                            dutch = dutchUi,
                        )
                        return@LaunchedEffect
                    }
                }
                val activeEngine = engine ?: continue
                if (!session.tryAcquire()) {
                    delay(nl.xiro.xplorerv.vision.HitBoxPacing.MIN_DELAY_MS)
                    continue
                }
                val startedAt = android.os.SystemClock.elapsedRealtime()
                var inferenceMs = 0L
                try {
                    when (
                        val captured = hitBoxCapture.capture(
                            textureViewState.value,
                            videoWidthLatest.value,
                            videoHeightLatest.value,
                        )
                    ) {
                        is nl.xiro.xplorerv.vision.HitBoxCaptureResult.NoFrame -> {
                            detections = emptyList()
                            detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                                nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ACTIVE_NO_FRAMES,
                                dutch = dutchUi,
                            )
                            nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                                kind = nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ACTIVE_NO_FRAMES,
                                reason = captured.reason,
                                dutch = dutchUi,
                            )
                        }
                        is nl.xiro.xplorerv.vision.HitBoxCaptureResult.Failed -> {
                            val reason = nl.xiro.xplorerv.vision.HitBoxRuntime.userMessage(captured.error, dutchUi)
                            detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                                nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                                dutch = dutchUi,
                            )
                            nl.xiro.xplorerv.vision.HitBoxRuntime.logError("capture", captured.error)
                            nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                                kind = nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                                reason = reason,
                                dutch = dutchUi,
                            )
                        }
                        is nl.xiro.xplorerv.vision.HitBoxCaptureResult.Ok -> {
                            hitBoxInferenceBusy.set(true)
                            val inferenceBitmap = captured.frame.bitmap.copy(
                                captured.frame.bitmap.config ?: android.graphics.Bitmap.Config.ARGB_8888,
                                false,
                            ) ?: captured.frame.bitmap
                            val found = try {
                                nl.xiro.xplorerv.vision.DetectionRuntime.detect(
                                    context,
                                    activeEngine,
                                    inferenceBitmap,
                                )
                            } finally {
                                if (inferenceBitmap !== captured.frame.bitmap && !inferenceBitmap.isRecycled) {
                                    inferenceBitmap.recycle()
                                }
                                hitBoxCapture.releaseOwned(captured.frame)
                                hitBoxInferenceBusy.set(false)
                                if (hitBoxReleasePending.compareAndSet(true, false)) {
                                    hitBoxCapture.release()
                                }
                            }
                            inferenceMs = android.os.SystemClock.elapsedRealtime() - startedAt
                            if (found.isFailure) {
                                val error = found.exceptionOrNull() ?: IllegalStateException("detect failed")
                                val reason = nl.xiro.xplorerv.vision.HitBoxRuntime.userMessage(error, dutchUi)
                                detections = emptyList()
                                detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                                    nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                                    dutch = dutchUi,
                                )
                                nl.xiro.xplorerv.vision.HitBoxRuntime.logError("detect", error)
                                nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                                    kind = nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                                    inferenceMs = inferenceMs,
                                    reason = reason,
                                    dutch = dutchUi,
                                )
                            } else {
                                val prepared = nl.xiro.xplorerv.vision.HitBoxSettings.prepareForTracker(
                                    found.getOrDefault(emptyList()),
                                    liveSettings,
                                )
                                val tracked = hitBoxTracker.update(
                                    prepared,
                                    nl.xiro.xplorerv.time.Clocks.elapsedRealtime(),
                                    nl.xiro.xplorerv.vision.HitBoxSettings.scoreThreshold(liveSettings.hitBoxConfidencePct),
                                )
                                detections = nl.xiro.xplorerv.vision.HitBoxSettings.limitBoxes(tracked, liveSettings)
                                detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                                    nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ACTIVE,
                                    tracked.count { !it.held },
                                    dutch = dutchUi,
                                )
                                highlightedBox = highlightedBox?.let { current ->
                                    val now = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
                                    val (followed, seenAt) = nl.xiro.xplorerv.vision.HitBoxSettings.followLockedHighlight(
                                        current,
                                        tracked,
                                        highlightSeenAtMs,
                                        now,
                                    )
                                    highlightSeenAtMs = seenAt
                                    followed
                                }
                                val personPresent = tracked.any { box ->
                                    box.englishLabel == "person" ||
                                        box.labelNl.equals("persoon", true) ||
                                        box.labelNl.equals("person", true)
                                }
                                if (liveSettings.voiceAlertsEnabled &&
                                    personAlertGate.onFrame(nl.xiro.xplorerv.time.Clocks.elapsedRealtime(), personPresent, liveSettings.hitBoxPersonAlert)
                                ) {
                                    (context.applicationContext as XiroApp).voiceAlerts.speakPerson(
                                        liveSettings,
                                        nl.xiro.xplorerv.data.UiLanguage.dutch,
                                    )
                                }
                                val fps = nl.xiro.xplorerv.vision.HitBoxPacing.observedFps(interval, inferenceMs)
                                nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                                    kind = nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ACTIVE,
                                    count = tracked.count { !it.held },
                                    inferenceMs = inferenceMs,
                                    fps = fps,
                                    dutch = dutchUi,
                                )
                                if (inferenceMs > 0L && inferenceMs % 10L == 0L) {
                                    nl.xiro.xplorerv.vision.HitBoxRuntime.logInfo(
                                        "inference ${inferenceMs} ms · ${"%.1f".format(fps)} fps · ${hitBoxCapture.width}×${hitBoxCapture.height}",
                                    )
                                }
                            }
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (t: Throwable) {
                    val reason = nl.xiro.xplorerv.vision.HitBoxRuntime.userMessage(t, dutchUi)
                    detections = emptyList()
                    detectionNote = nl.xiro.xplorerv.vision.HitBoxRuntime.chipLabel(
                        nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                        dutch = dutchUi,
                    )
                    nl.xiro.xplorerv.vision.HitBoxRuntime.logError("loop", t)
                    nl.xiro.xplorerv.vision.HitBoxRuntimeStore.publish(
                        kind = nl.xiro.xplorerv.vision.HitBoxRuntimeKind.ERROR,
                        reason = reason,
                        dutch = dutchUi,
                    )
                } finally {
                    session.release()
                }
                delay(nl.xiro.xplorerv.vision.HitBoxPacing.nextDelayMs(interval, inferenceMs))
            }
        } finally {
            engine?.let {
                withContext(NonCancellable) {
                    nl.xiro.xplorerv.vision.DetectionRuntime.close(it)
                }
            }
            detections = emptyList()
            hitBoxTracker.reset()
        }
    }

    val hudModel = FpvHudModel(
        hudVisible = hudVisible,
        fullscreen = fullscreen,
        liveRefresh = liveRefresh,
        wifi = wifi,
        playerState = playerState,
        videoWidth = videoWidth,
        videoHeight = videoHeight,
        videoFps = videoFps,
        videoCodec = videoCodec,
        latencyMs = commandState.rtspLatencyMs,
        playerError = playerError,
        heartbeatOk = commandState.heartbeatOk,
        modeRaw = commandState.modeRaw,
        recording = commandState.recordingGuess,
        recordingSeconds = commandState.recordingSeconds,
        freeSdBytes = commandState.freeSdBytes,
        remainingPhotos = commandState.remainingPhotos,
        camReg = commandState.camReg,
        firmware = commandState.firmware,
        statusChips = commandState.statusChips,
        clockWarning = commandState.clockWarning,
        captureListening = commandState.captureListening,
        capturePill = FpvHudFormat.capturePill(commandState.captureEndpoints, settings.flightControllerIp),
        captureBytesSent = commandState.captureBytesSent,
        udp6800 = commandState.udp6800,
        gpsFixSafe = commandState.gpsFixSafe,
        gpsSpeedLabel = commandState.gpsSpeedLabel,
        privacyMaskGps = privacyMaskGps,
        gpsRedactedExport = gpsRedactedExport,
        crosshair = crosshair,
        cameraOnline = FpvHudFormat.cameraOnline(commandState.heartbeatOk, playerState, commandState.freeSdBytes),
        detectionOn = detectionOn,
        linkSummary = LinkEventLog.summaryLine(),
        lastXmlError = commandState.lastXmlError,
        supportedCommands = commandState.supportedCommands,
        batteryAlert = commandState.batteryAlert,
        resolutionVerifyNote = commandState.resolutionVerifyNote,
        bitrateVerifyNote = commandState.bitrateVerifyNote,
        extraVerifyNote = commandState.extraVerifyNote,
        capacityNote = commandState.capacityNote,
        maxRecordSeconds = commandState.maxRecordSeconds,
        previewZoom = previewZoom,
        streamStatsVisible = streamStatsVisible,
        streamStats = StreamStatsSnapshot(
            width = videoWidth,
            height = videoHeight,
            fps = rtspUi.measuredFps,
            bitrateBps = rtspUi.measuredBytesPerSec?.let { bytes ->
                (bytes * 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            },
            droppedFrames = rtspUi.decoderDroppedFrames,
            transport = nl.xiro.xplorerv.net.RtspTransportStatus.hudLabel(
                requested = transport,
                activeRtp = rtspUi.rtpTransport,
                forceTcpFallback = forceTcpFallback,
                firstFrameRendered = rtspUi.firstFrameRendered,
                startedAtMs = rtspUi.startedAt,
                nowMs = nl.xiro.xplorerv.time.Clocks.elapsedRealtime(),
            ),
        ).also { StreamStatsStore.last = it },
        rtspTransportLabel = nl.xiro.xplorerv.net.RtspTransportStatus.hudLabel(
            requested = transport,
            activeRtp = rtspUi.rtpTransport,
            forceTcpFallback = forceTcpFallback,
            firstFrameRendered = rtspUi.firstFrameRendered,
            startedAtMs = rtspUi.startedAt,
            nowMs = nl.xiro.xplorerv.time.Clocks.elapsedRealtime(),
        ),
        reconnectAttempt = reconnectAttempt,
        wasLive = wasLive,
        heartbeatLatencyMs = commandState.heartbeatLatencyMs,
        adaptiveSteppedDown = adaptiveSteppedDown,
        lastCommandRejected = commandState.lastXmlError?.contains("Status=-") == true,
        movieBitrateKb = commandState.movieBitrateKb,
        detectionNote = detectionNote,
        detectionCount = detections.size,
        hitBoxColorArgb = nl.xiro.xplorerv.vision.HitBoxSettings.colorArgb(settings.hitBoxColor),
        simpleMode = settings.appMode.simple,
        recordTransitioning = commandState.isRecordTransitioning,
        sdpAsKbps = rtspUi.sdpAsKbps,
        streamPreset = settings.streamPreset,
        liveBitrateKb = commandState.liveBitrateKb,
        showWifiHudBadge = settings.showWifiHudBadge && !settings.appMode.simple,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0C10))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            ) {
                if (fullscreen) onFullscreenChange(false)
            },
    ) {
        val videoAspect = nl.xiro.xplorerv.net.VideoFit.videoAspectRatio(
            videoWidth,
            videoHeight,
            rtspUi.pixelWidthHeightRatio,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        previewZoom = PreviewZoom.applyPinch(previewZoom, zoom)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { previewZoom = PreviewZoom.RESET },
                    )
                }
                .pointerInput(detectionOn, settings.hitBoxTapHighlight) {
                    if (!detectionOn || !settings.hitBoxTapHighlight) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        val boxes = detectionsLatest.value
                        if (boxes.isEmpty() || size.width <= 0 || size.height <= 0) return@awaitEachGesture
                        val fitted = nl.xiro.xplorerv.net.VideoFit.fitRect(
                            size.width.toFloat(),
                            size.height.toFloat(),
                            videoAspect,
                        )
                        if (fitted.width <= 0f || fitted.height <= 0f) return@awaitEachGesture
                        val nx = ((up.position.x - fitted.left) / fitted.width).coerceIn(0f, 1f)
                        val ny = ((up.position.y - fitted.top) / fitted.height).coerceIn(0f, 1f)
                        if (up.position.x < fitted.left || up.position.x > fitted.right ||
                            up.position.y < fitted.top || up.position.y > fitted.bottom
                        ) {
                            highlightedBox = null
                            highlightSeenAtMs = 0L
                            return@awaitEachGesture
                        }
                        val hit = nl.xiro.xplorerv.vision.HitBoxSettings.hitBoxAt(boxes, nx, ny)
                        if (hit != null) {
                            val current = highlightedBox
                            if (current != null && current.trackId != 0 && current.trackId == hit.trackId) {
                                highlightedBox = null
                                highlightSeenAtMs = 0L
                            } else {
                                highlightedBox = hit
                                highlightSeenAtMs = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()
                            }
                        } else {
                            highlightedBox = null
                            highlightSeenAtMs = 0L
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = previewZoom
                    scaleY = previewZoom
                },
        ) {
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
            val containerAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else videoAspect
            val fittedModifier = if (containerAspect > videoAspect) {
                Modifier.fillMaxHeight().aspectRatio(videoAspect)
            } else {
                Modifier.fillMaxWidth().aspectRatio(videoAspect)
            }
            Box(modifier = fittedModifier.testTag("fpv-video-fit")) {
            AndroidView(
                modifier = Modifier.fillMaxSize().testTag("fpv-texture"),
                factory = { ctx ->
                    TextureView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                textureViewState.value = this@apply
                                viewModel.attachSurface(this@apply)
                            }
                            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                                textureViewState.value = this@apply
                                viewModel.attachSurface(this@apply)
                            }
                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                if (textureViewState.value === this@apply) textureViewState.value = null
                                viewModel.detachSurface()
                                return true
                            }
                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                viewModel.noteVideoFrame()
                            }
                        }
                        textureViewState.value = this
                    }
                },
                update = { view ->
                    textureViewState.value = view
                    if (textureAttachGate.shouldAttach(view)) {
                        viewModel.attachSurface(view)
                    }
                    val matrix = SharpeningFilter.androidColorMatrix(sharpening)
                    if (matrix != null) {
                        val paint = android.graphics.Paint().apply {
                            colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
                        }
                        view.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, paint)
                    } else {
                        view.setLayerType(android.view.View.LAYER_TYPE_NONE, null)
                    }
                },
            )
            if (detectionOn) {
                DetectionOverlay(
                    boxes = detections,
                    topInsetPx = 0f,
                    bottomInsetPx = 0f,
                    colorArgb = nl.xiro.xplorerv.vision.HitBoxSettings.colorArgb(settings.hitBoxColor),
                    boxStyle = settings.hitBoxBoxStyle,
                    strokeDp = nl.xiro.xplorerv.vision.HitBoxSettings.strokeDp(settings.hitBoxStroke),
                    labelMode = settings.hitBoxLabelMode,
                    centerDot = settings.hitBoxCenterDot,
                    highlighted = highlightedBox,
                )
            }
            }
            }
        }
        if (detectionOn && settings.hitBoxSteerArrow) {
            nl.xiro.xplorerv.ui.fpv.HitBoxSteerArrowOverlay(
                highlighted = highlightedBox,
                colorArgb = nl.xiro.xplorerv.vision.HitBoxSettings.colorArgb(settings.hitBoxColor),
            )
        }
        commandState.streamBannerText?.let { banner ->
            val bannerColor = when (commandState.streamBannerLevel) {
                "RED" -> Color(0xFFB91C1C)
                "GREEN" -> Color(0xFF15803D)
                else -> Color(0xFFA16207)
            }
            Text(
                banner,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(bannerColor.copy(alpha = 0.82f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .testTag("fpv-stream-banner"),
            )
        }
        val videoReady = playerState == FpvHudFormat.PLAYER_LIVE && (videoWidth ?: 0) > 0 && (videoHeight ?: 0) > 0
        FpvHudFormat.cameraSurfaceHint(playerState, playerError, videoReady)?.let { hint ->
            Text(
                hint,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .testTag("fpv-camera-hint"),
            )
        }
        FpvHudOverlay(
            model = hudModel,
            onToggleHud = { hudVisible = !hudVisible },
            onToggleFullscreen = { onFullscreenChange(!fullscreen) },
            onToggleLiveRefresh = { appViewModel.updateSettings { it.copy(liveRefreshEnabled = !settings.liveRefreshEnabled) } },
            onPhoto = {
                FlightHaptics.shutter(context)
                viewModel.takePhoto(settings)
            },
            onPhotoInMovie = {
                FlightHaptics.shutter(context)
                viewModel.photoDuringRecord(settings)
            },
            onToggleRecord = {
                if (commandState.isRecordTransitioning) return@FpvHudOverlay
                FlightHaptics.record(context)
                viewModel.toggleRecord(
                    settings,
                    start = !commandState.recordingGuess,
                    rssiDbm = wifi.rssiDbm,
                    hitBoxOn = detectionOn,
                )
            },
            onMode = {
                modePar = (modePar + 1) % 3
                viewModel.send(
                    settings,
                    NovatekCommands.MODE_CHANGE,
                    par = modePar.toString(),
                    label = UiCopy.t(
                        "Modus cmd=3001&par=$modePar (par niet geverifieerd)",
                        "Mode cmd=3001&par=$modePar (par unverified)",
                    ),
                )
            },
            onTimeSync = { viewModel.syncDateTime(settings) },
            onToggleCapture = { viewModel.toggleCapture(settings) },
            onShareCapture = {
                nl.xiro.xplorerv.diag.UnifiedLogShare.shareText(
                    context,
                    viewModel.exportCapture(gpsRedactedExport || privacyMaskGps),
                    shareSubject,
                    shareChooser,
                    "xiro-v-companion-capture.txt",
                )
            },
            onOpenTelemetry = onOpenTelemetry,
            onToggleUdp6800 = { viewModel.toggleUdp6800() },
            onTogglePrivacy = { appViewModel.updateSettings { it.copy(gpsMasked = !settings.gpsMasked) } },
            onToggleCrosshair = { appViewModel.updateSettings { it.copy(crosshairEnabled = !settings.crosshairEnabled) } },
            onToggleGpsRedactedExport = { appViewModel.updateSettings { it.copy(gpsRedacted = !settings.gpsRedacted) } },
            onEvDelta = { delta ->
                val current = FpvHudFormat.statusPar(commandState.statusChips, NovatekCommands.MOVIE_EV) ?: 6
                val next = (current + delta).coerceIn(0, 12)
                viewModel.send(settings, NovatekCommands.MOVIE_EV, par = next.toString(), label = "EV cmd=2005&par=$next")
            },
            onToggleHdr = {
                val current = FpvHudFormat.statusPar(commandState.statusChips, NovatekCommands.MOVIE_HDR) ?: 0
                val next = if (current == 0) 1 else 0
                viewModel.send(settings, NovatekCommands.MOVIE_HDR, par = next.toString(), label = "HDR cmd=2004&par=$next")
            },
            onCycleResolution = {
                val current = FpvHudFormat.statusPar(commandState.statusChips, NovatekCommands.MOVIE_SIZE) ?: 0
                val next = (current + 1) % 4
                viewModel.send(
                    settings,
                    NovatekCommands.MOVIE_SIZE,
                    par = next.toString(),
                    label = UiCopy.t("Resolutie cmd=2002&par=$next", "Resolution cmd=2002&par=$next"),
                )
            },
            onToggleDetection = {
                val enabled = settingsLatest.value.detectionEnabled
                appViewModel.updateSettings { it.copy(detectionEnabled = !enabled) }
            },
            onLiveSize = { par ->
                viewModel.send(
                    settings,
                    NovatekCommands.LIVE_SIZE,
                    par = par,
                    label = UiCopy.t("Streamresolutie cmd=2010&par=$par", "Stream resolution cmd=2010&par=$par"),
                )
            },
            onLiveBitrate = { kb ->
                viewModel.send(
                    settings,
                    NovatekCommands.LIVE_BITRATE,
                    str = kb,
                    label = UiCopy.t("Stream-bitrate cmd=2014&str=$kb", "Stream bitrate cmd=2014&str=$kb"),
                )
            },
            onMovieBitrate = { kb ->
                viewModel.send(
                    settings,
                    NovatekCommands.MOVIE_BITRATE_2013,
                    str = kb,
                    label = UiCopy.t("Opname-bitrate cmd=2013&str=$kb", "Recording bitrate cmd=2013&str=$kb"),
                )
            },
            onPhotoSize = { par ->
                viewModel.send(
                    settings,
                    NovatekCommands.CAPTURE_SIZE,
                    par = par,
                    label = UiCopy.t("Fotoresolutie cmd=1002&par=$par", "Photo resolution cmd=1002&par=$par"),
                )
            },
            onMovieSize = { par ->
                viewModel.send(
                    settings,
                    NovatekCommands.MOVIE_SIZE,
                    par = par,
                    label = UiCopy.t("Opnameresolutie cmd=2002&par=$par", "Recording resolution cmd=2002&par=$par"),
                )
            },
            onDigitalZoom = { par ->
                viewModel.send(
                    settings,
                    NovatekCommands.DIGITAL_ZOOM,
                    par = par,
                    label = UiCopy.t("Digitale zoom cmd=2031&par=$par", "Digital zoom cmd=2031&par=$par"),
                )
            },
            onAntiFlicker = { par ->
                viewModel.send(
                    settings,
                    NovatekCommands.ANTI_FLICKER,
                    par = par,
                    label = UiCopy.t("Anti-flicker cmd=3080&par=$par", "Anti-flicker cmd=3080&par=$par"),
                )
            },
            onProImage = { cmd, par ->
                viewModel.send(
                    settings,
                    cmd,
                    par = par,
                    label = "cmd=$cmd&par=$par",
                )
            },
            onToggleStreamStats = { appViewModel.updateSettings { it.copy(streamStatsVisible = !settings.streamStatsVisible) } },
            onStreamPreset = { preset ->
                streamPresetApplied = preset.id
                viewModel.changeStream(
                    settings,
                    liveSizePar = preset.liveSizePar,
                    liveBitrateKbps = preset.liveBitrateKbps,
                    persistId = preset.id,
                    fallbackLiveSizePar = preset.fallbackLiveSizePar,
                )
            },
            onAutoStreamPreset = {
                streamPresetApplied = "auto"
                appViewModel.updateSettings { it.copy(streamPreset = "auto") }
            },
            liveSizePresets = NovatekCameraWrites.LIVE_SIZE_PRESETS,
            bitratePresets = NovatekCameraWrites.BITRATE_KBPS_PRESETS,
            streamPresets = StreamQuickPresets.ALL,
            onPreviewZoom = { previewZoom = PreviewZoom.clamp(it) },
            onSafeInsets = { top, bottom ->
                topSafePx = top
                bottomSafePx = bottom
            },
        )
        if (hudVisible) {
            StreamResolutionChip(
                presetId = settings.streamPreset,
                spsWidth = videoWidth,
                spsHeight = videoHeight,
                liveSizePar = FpvHudFormat.statusPar(commandState.statusChips, NovatekCommands.LIVE_SIZE)?.toString(),
                liveBitrateKbps = commandState.liveBitrateKb
                    ?: StreamQuickPresets.byId(settings.streamPreset)?.liveBitrateKbps
                    ?: adaptiveSnapshot.rung.bitrateKbps.takeIf {
                        settings.streamPreset == "auto"
                    },
                measuredBitrateBps = rtspUi.measuredBytesPerSec?.let { bytes ->
                    (bytes * 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                },
                adaptiveSteppedDown = adaptiveSteppedDown,
                enabled = !commandState.recordingGuess && !commandState.isRecordTransitioning,
                onClick = {
                    if (commandState.recordingGuess || commandState.isRecordTransitioning) {
                        android.widget.Toast.makeText(
                            context,
                            nl.xiro.xplorerv.net.StreamChangeSequencer.blockedMessage(nl.xiro.xplorerv.data.UiLanguage.dutch),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        streamSheetOpen = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = 52.dp),
            )
        }
        if (streamSheetOpen) {
            StreamResolutionSheet(
                selectedId = settings.streamPreset,
                onSelect = { id ->
                    streamSheetOpen = false
                    if (id == "auto") {
                        streamPresetApplied = "auto"
                        appViewModel.updateSettings { it.copy(streamPreset = "auto") }
                    } else {
                        streamPresetApplied = id
                        val preset = StreamQuickPresets.ALL.first { it.id == id }
                        viewModel.changeStream(
                            settings,
                            liveSizePar = preset.liveSizePar,
                            liveBitrateKbps = preset.liveBitrateKbps,
                            persistId = id,
                            fallbackLiveSizePar = preset.fallbackLiveSizePar,
                        )
                    }
                },
                onDismiss = { streamSheetOpen = false },
            )
        }
        commandState.recordHint?.let { hint ->
            Text(
                hint,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .testTag("fpv-record-hint"),
            )
        }
    }
}

internal class TextureAttachGate {
    private var lastView: TextureView? = null
    private var lastWidth: Int = -1
    private var lastHeight: Int = -1

    fun shouldAttach(view: TextureView): Boolean {
        val changed = lastView !== view || lastWidth != view.width || lastHeight != view.height
        if (changed) {
            lastView = view
            lastWidth = view.width
            lastHeight = view.height
        }
        return changed
    }
}
