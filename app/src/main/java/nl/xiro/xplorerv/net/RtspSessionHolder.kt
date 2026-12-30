package nl.xiro.xplorerv.net

import android.content.Context
import android.view.TextureView
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.RtspTransport
import nl.xiro.xplorerv.telemetry.LinkEventLog
import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.time.Clocks
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat

data class RtspUiState(
    val playerState: String = FpvHudFormat.PLAYER_NOT_CONNECTED,
    val playerError: String? = null,
    val videoWidth: Int? = null,
    val videoHeight: Int? = null,
    val videoFps: Float? = null,
    val videoCodec: String? = null,
    val pixelWidthHeightRatio: Float = 1f,
    val droppedFrames: Int = 0,
    val observedBitrateBps: Int? = null,
    val lastReadyAt: Long = 0L,
    val bufferingSince: Long = 0L,
    val wasLive: Boolean = false,
    val reconnectAttempt: Int = 0,
    val forceTcpFallback: Boolean = false,
    val createCount: Int = 0,
    val releaseCount: Int = 0,
    val surfaceAttached: Boolean = false,
    val running: Boolean = false,
    val firstFrameRendered: Boolean = false,
    val surfaceWidth: Int = 0,
    val surfaceHeight: Int = 0,
    val rtpTransport: String = "UDP",
    val startedAt: Long = 0L,
    val declaredFps: Float? = null,
    val declaredBitrateBps: Int? = null,
    val measuredFps: Float? = null,
    val p95IntervalMs: Long? = null,
    val measuredBytesPerSec: Long? = null,
    val decoderDroppedFrames: Int = 0,
    val timeToFirstFrameMs: Long? = null,
    val recoveryDurationMs: Long? = null,
    val lastFrameAt: Long = 0L,
    val lastRenderedFrameAt: Long = 0L,
    val intentionalStop: Boolean = false,
    val frozen: Boolean = false,
    val provenTransportTried: String? = null,
    val sdpAsKbps: Int? = null,
    val stallCount: Int = 0,
    val lastStallGapMs: Long = 0L,
)

@UnstableApi
class RtspSessionHolder(
    private val appContext: Context,
    private val networkManager: DroneNetworkManager,
) {
    private val _ui = MutableStateFlow(RtspUiState())
    val ui: StateFlow<RtspUiState> = _ui.asStateFlow()

    var player: ExoPlayer? = null
        private set
    private var textureView: TextureView? = null
    private var listener: Player.Listener? = null
    private var analytics: AnalyticsListener? = null
    private var lastSettings: AppSettings? = null
    private var lastTransport: RtspTransport = RtspTransport.AUTO
    private var transientErrorSince = 0L
    private var robolectricSession = false
    private var provenTransport: String? = null
    private var recoveryStartedAt = 0L
    private var fellBack = false
    private val frameTimes = LongArray(32)
    private var frameTimeCount = 0
    private var frameTimeIndex = 0
    @Volatile private var lastFrameAtMs = 0L
    @Volatile private var lastRenderedFrameAtMs = 0L
    private var lastSampleAtMs = 0L
    private var lastSampleBytes = 0L
    private var lastDecoderCount = 0
    private var lastDecoderAtMs = 0L
    @Volatile var lastBufferedDurationMs: Long? = null
        private set
    @Volatile var rtspPlaybackSpeed: Float = 1.0f
        private set
    @Volatile var rtspSeekCount: Int = 0
        private set
    /**
     * Robolectric has no ExoPlayer, so tests feed the same buffered duration
     * the production stats path reads from the player.
     */
    @Volatile var liveBufferedOverrideMs: Long? = null
    var onProvenTransport: ((String) -> Unit)? = null
    @Volatile var lastKnownFps: Float? = null
        private set
    @Volatile var lastKnownSdpAsKbps: Int? = null
        private set

    val createCount: Int get() = _ui.value.createCount
    val releaseCount: Int get() = _ui.value.releaseCount

    fun updateProvenTransport(value: String?) {
        provenTransport = value
    }

    @Synchronized
    fun start(
        settings: AppSettings,
        transport: RtspTransport = settings.rtspTransport,
        forceTcp: Boolean = _ui.value.forceTcpFallback,
    ) {
        val previous = lastSettings
        val running = player != null || robolectricSession
        val needsRestart = running && (
            lastTransport != transport ||
                previous?.rtspUrl != settings.rtspUrl ||
                previous?.bufferPreset != settings.bufferPreset ||
                previous?.decoderLowLatency != settings.decoderLowLatency ||
                _ui.value.forceTcpFallback != forceTcp
            )
        lastSettings = settings
        lastTransport = transport
        if (running && !needsRestart) {
            bindSurfaceLocked()
            _ui.value = _ui.value.copy(
                running = true,
                intentionalStop = false,
                surfaceAttached = textureView != null,
                surfaceWidth = textureView?.width ?: _ui.value.surfaceWidth,
                surfaceHeight = textureView?.height ?: _ui.value.surfaceHeight,
            )
            return
        }
        if (needsRestart) {
            LinkEventLog.record(
                "rtsp",
                "reconnect",
                "RTSP herstart transport=${transport.storageValue.uppercase()} forceTcp=$forceTcp",
            )
            stopRelease()
            fellBack = false
        }
        try {
            networkManager.refresh()
            if (!networkManager.droneTrafficAllowed()) {
                LinkEventLog.record("rtsp", "info", "RTSP start skipped: drone Wi-Fi not confirmed")
                return
            }
            val useTcp = AutoRtspStart.useTcp(transport, forceTcp, provenTransport)
            val rtp = if (useTcp) "TCP" else "UDP"
            val now = Clocks.elapsedRealtime()
            if (robolectricRuntime()) {
                robolectricSession = true
                _ui.value = _ui.value.copy(
                    playerState = FpvHudFormat.PLAYER_CONNECTING,
                    playerError = null,
                    lastReadyAt = now,
                    bufferingSince = 0L,
                    createCount = _ui.value.createCount + 1,
                    running = true,
                    intentionalStop = false,
                    surfaceAttached = textureView != null,
                    forceTcpFallback = forceTcp,
                    rtpTransport = rtp,
                    startedAt = now,
                    firstFrameRendered = false,
                    lastFrameAt = 0L,
                    surfaceWidth = textureView?.width ?: 0,
                    surfaceHeight = textureView?.height ?: 0,
                    frozen = false,
                    provenTransportTried = provenTransport,
                )
                return
            }
            StreamByteCounter.reset()
            lastSampleAtMs = 0L
            lastSampleBytes = 0L
            lastDecoderCount = 0
            lastDecoderAtMs = 0L
            val exo = ExoPlayer.Builder(
                appContext,
                LowLatencyPlayback.renderersFactory(appContext, settings.decoderLowLatency),
            )
                .setLoadControl(LowLatencyPlayback.loadControl(BufferPreset.fromStorage(settings.bufferPreset)))
                .build()
            val factory = RtspMediaSource.Factory()
                .setTimeoutMs(LowLatencyPlayback.RTSP_TIMEOUT_MS)
                .setUserAgent(RtspDiagnostics.userAgent())
                .setSocketFactory(CountingSocketFactory(networkManager.socketFactory()))
            factory.setForceUseRtpTcp(useTcp)
            val source = factory.createMediaSource(MediaItem.fromUri(settings.rtspUrl))
            val playListener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    runCatching {
                        val tick = Clocks.elapsedRealtime()
                        val current = _ui.value
                        val ready = playbackState == Player.STATE_READY
                        val connecting = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                        val mapped = when (playbackState) {
                            Player.STATE_IDLE -> FpvHudFormat.PLAYER_IDLE
                            Player.STATE_ENDED -> FpvHudFormat.PLAYER_ENDED
                            Player.STATE_BUFFERING, Player.STATE_READY -> VideoLiveState.phase(
                                running = true,
                                playbackReady = ready,
                                firstFrameRendered = current.firstFrameRendered,
                                frozen = current.frozen,
                                error = false,
                                connecting = connecting && !ready,
                            )
                            else -> FpvHudFormat.PLAYER_UNKNOWN
                        }
                        var next = current.copy(playerState = mapped)
                        if (ready) {
                            next = next.copy(
                                lastReadyAt = tick,
                                bufferingSince = 0L,
                                playerError = null,
                            )
                            transientErrorSince = 0L
                        }
                        if (playbackState == Player.STATE_BUFFERING && next.bufferingSince == 0L) {
                            next = next.copy(bufferingSince = tick)
                        }
                        val format = exo.videoFormat
                        if (format != null) {
                            next = applyDeclaredFormat(next, format)
                        }
                        _ui.value = next
                    }
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    runCatching {
                        if (videoSize.width > 0 && videoSize.height > 0) {
                            _ui.value = _ui.value.copy(
                                videoWidth = videoSize.width,
                                videoHeight = videoSize.height,
                                pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f,
                            )
                        }
                    }
                }

                override fun onRenderedFirstFrame() {
                    runCatching {
                        noteRenderedFrame()
                        markFirstFrameLocked()
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    runCatching {
                        val cause = generateSequence(error as Throwable?) { it.cause }
                            .joinToString(" ") { it.message ?: it.javaClass.simpleName }
                        val message = error.errorCodeName + ": " + (error.message ?: "playback error") + " " + cause
                        val tick = Clocks.elapsedRealtime()
                        if (transientErrorSince == 0L) transientErrorSince = tick
                        val fatal = tick - transientErrorSince >= LowLatencyPlayback.RTSP_TIMEOUT_MS
                        LinkEventLog.record("rtsp", "drop", message)
                        _ui.value = _ui.value.copy(
                            playerError = message,
                            playerState = if (fatal) FpvHudFormat.PLAYER_ERROR else FpvHudFormat.PLAYER_BUFFERING,
                        )
                    }
                }
            }
            val analyticsListener = object : AnalyticsListener {
                override fun onDroppedVideoFrames(
                    eventTime: AnalyticsListener.EventTime,
                    droppedFrames: Int,
                    elapsedMs: Long,
                ) {
                    runCatching {
                        _ui.value = _ui.value.copy(
                            droppedFrames = _ui.value.droppedFrames + droppedFrames,
                            decoderDroppedFrames = _ui.value.decoderDroppedFrames + droppedFrames,
                        )
                    }
                }

                override fun onVideoDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    runCatching {
                        _ui.value = _ui.value.copy(videoCodec = decoderName)
                    }
                }

                override fun onVideoInputFormatChanged(
                    eventTime: AnalyticsListener.EventTime,
                    format: Format,
                    decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
                ) {
                    runCatching {
                        _ui.value = applyDeclaredFormat(_ui.value, format)
                    }
                }
            }
            exo.addListener(playListener)
            exo.addAnalyticsListener(analyticsListener)
            exo.setMediaSource(source)
            textureView?.let { exo.setVideoTextureView(it) }
            exo.prepare()
            exo.playWhenReady = true
            player = exo
            listener = playListener
            analytics = analyticsListener
            bindSurfaceLocked()
            _ui.value = _ui.value.copy(
                playerState = FpvHudFormat.PLAYER_CONNECTING,
                playerError = null,
                lastReadyAt = now,
                bufferingSince = 0L,
                createCount = _ui.value.createCount + 1,
                running = true,
                intentionalStop = false,
                surfaceAttached = textureView != null,
                forceTcpFallback = forceTcp || (transport == RtspTransport.AUTO && useTcp && provenTransport == "TCP"),
                firstFrameRendered = false,
                surfaceWidth = textureView?.width ?: 0,
                surfaceHeight = textureView?.height ?: 0,
                rtpTransport = rtp,
                startedAt = now,
                frozen = false,
                lastFrameAt = 0L,
                timeToFirstFrameMs = null,
                provenTransportTried = if (transport == RtspTransport.AUTO) provenTransport else transport.name,
            )
        } catch (t: Throwable) {
            LinkEventLog.record("rtsp", "drop", "RTSP start ${t.javaClass.simpleName}: ${t.message ?: "—"}")
            runCatching { player?.release() }
            player = null
            listener = null
            analytics = null
            _ui.value = _ui.value.copy(
                running = false,
                playerError = t.javaClass.simpleName + ": " + (t.message ?: "RTSP start failed"),
                playerState = FpvHudFormat.PLAYER_ERROR,
            )
        }
    }

    fun lastRenderedFrameAt(): Long = lastRenderedFrameAtMs

    @Synchronized
    fun stopRelease(intentional: Boolean = false) {
        if (intentional) {
            lastRenderedFrameAtMs = 0L
        }
        if (robolectricSession) {
            robolectricSession = false
            _ui.value = _ui.value.copy(
                running = false,
                playerState = FpvHudFormat.PLAYER_IDLE,
                releaseCount = _ui.value.releaseCount + 1,
                surfaceAttached = false,
                firstFrameRendered = false,
                frozen = false,
                lastFrameAt = 0L,
                lastRenderedFrameAt = if (intentional) 0L else lastRenderedFrameAtMs,
                intentionalStop = intentional,
                wasLive = if (intentional) false else _ui.value.wasLive,
                videoWidth = null,
                videoHeight = null,
                videoFps = null,
                measuredFps = null,
                measuredBytesPerSec = null,
                sdpAsKbps = null,
            )
            return
        }
        val exo = player ?: run {
            _ui.value = _ui.value.copy(
                running = false,
                playerState = FpvHudFormat.PLAYER_IDLE,
                frozen = false,
                lastFrameAt = 0L,
                lastRenderedFrameAt = if (intentional) 0L else lastRenderedFrameAtMs,
                intentionalStop = intentional,
                wasLive = if (intentional) false else _ui.value.wasLive,
                firstFrameRendered = if (intentional) false else _ui.value.firstFrameRendered,
                videoWidth = null,
                videoHeight = null,
                videoFps = null,
                measuredFps = null,
                measuredBytesPerSec = null,
                sdpAsKbps = null,
            )
            return
        }
        listener?.let { exo.removeListener(it) }
        analytics?.let { exo.removeAnalyticsListener(it) }
        runCatching { exo.stop() }
        runCatching { exo.clearMediaItems() }
        runCatching { exo.release() }
        player = null
        listener = null
        analytics = null
        transientErrorSince = 0L
        lastFrameAtMs = 0L
        if (intentional) {
            lastRenderedFrameAtMs = 0L
        }
        frameTimeCount = 0
        frameTimeIndex = 0
        lastSampleAtMs = 0L
        lastSampleBytes = 0L
        lastDecoderCount = 0
        lastDecoderAtMs = 0L
        StreamByteCounter.reset()
        _ui.value = _ui.value.copy(
            running = false,
            playerState = FpvHudFormat.PLAYER_IDLE,
            releaseCount = _ui.value.releaseCount + 1,
            surfaceAttached = false,
            firstFrameRendered = false,
            frozen = false,
            lastFrameAt = 0L,
            lastRenderedFrameAt = if (intentional) 0L else lastRenderedFrameAtMs,
            intentionalStop = intentional,
            wasLive = if (intentional) false else _ui.value.wasLive,
            measuredFps = null,
            measuredBytesPerSec = null,
            videoWidth = null,
            videoHeight = null,
            videoFps = null,
            sdpAsKbps = null,
        )
    }

    @Synchronized
    fun attach(view: TextureView) {
        val width = view.width
        val height = view.height
        val sizeChanged = _ui.value.surfaceWidth != width || _ui.value.surfaceHeight != height
        val viewChanged = textureView !== view
        textureView = view
        if (player != null && (viewChanged || sizeChanged || !_ui.value.surfaceAttached || !_ui.value.firstFrameRendered)) {
            runCatching { player?.setVideoTextureView(view) }
        } else if (player == null && view.isAvailable) {
            // Player may start after the TextureView; start() rebinds.
        }
        _ui.value = _ui.value.copy(
            surfaceAttached = true,
            surfaceWidth = width,
            surfaceHeight = height,
        )
    }

    @Synchronized
    fun detach() {
        val view = textureView
        if (view != null) {
            runCatching { player?.clearVideoTextureView(view) }
        } else {
            runCatching { player?.setVideoTextureView(null as TextureView?) }
        }
        textureView = null
        _ui.value = _ui.value.copy(surfaceAttached = false, surfaceWidth = 0, surfaceHeight = 0)
    }

    fun noteRenderedFrame() {
        val now = Clocks.elapsedRealtime()
        lastFrameAtMs = now
        lastRenderedFrameAtMs = now
        _ui.value = _ui.value.copy(
            lastFrameAt = now,
            lastRenderedFrameAt = now,
            intentionalStop = false,
        )
        frameTimes[frameTimeIndex] = now
        frameTimeIndex = (frameTimeIndex + 1) % frameTimes.size
        if (frameTimeCount < frameTimes.size) frameTimeCount += 1
        if (!_ui.value.firstFrameRendered) {
            synchronized(this) { markFirstFrameLocked() }
        }
    }

    fun noteSdpAsKbps(asKbps: Int?) {
        if (asKbps == null || asKbps <= 0) return
        lastKnownSdpAsKbps = asKbps
        _ui.value = _ui.value.copy(sdpAsKbps = asKbps)
    }

    fun refreshMeasuredStats() {
        val counters: DecoderCounters? = player?.videoDecoderCounters
        counters?.ensureUpdated()
        val dropped = counters?.droppedBufferCount ?: _ui.value.decoderDroppedFrames
        val now = Clocks.elapsedRealtime()
        val textureFps = measuredFps()
        val rendered = counters?.renderedOutputBufferCount ?: 0
        val decoderFps = if (lastDecoderAtMs > 0L) {
            LiveStreamSampler.fpsFromDecoder(lastDecoderCount, rendered, now - lastDecoderAtMs)
        } else {
            null
        }
        if (rendered > 0) {
            lastDecoderCount = rendered
            lastDecoderAtMs = now
        }
        val measuredFps = textureFps ?: decoderFps ?: _ui.value.measuredFps
        val bytesNow = StreamByteCounter.snapshot()
        val sampledBytes = if (lastSampleAtMs > 0L) {
            LiveStreamSampler.bytesPerSec(lastSampleBytes, bytesNow, now - lastSampleAtMs)
        } else {
            null
        }
        if (bytesNow > 0L || lastSampleAtMs == 0L) {
            lastSampleBytes = bytesNow
            lastSampleAtMs = now
        }
        val measuredBytes = sampledBytes ?: _ui.value.measuredBytesPerSec
        val p95 = p95IntervalMs()
        val last = lastFrameAtMs
        val keptRenderedAt = lastRenderedFrameAtMs
        val current = _ui.value
        val gap = if (last > 0L) now - last else 0L
        var stallCount = current.stallCount
        var lastStallGap = current.lastStallGapMs
        if (current.firstFrameRendered && LiveEdgeCatchUp.isStallGap(gap) && gap != current.lastStallGapMs) {
            stallCount += 1
            lastStallGap = gap
            val kbps = LiveStreamSampler.bitrateBps(measuredBytes)?.div(1000) ?: "—"
            LinkEventLog.record(
                "rtsp",
                "drop",
                "RTSP stall gap=${gap} ms transport=${current.rtpTransport} fps=${measuredFps ?: "—"} kbps=$kbps b=AS=${current.sdpAsKbps ?: "—"} reconnects=${current.reconnectAttempt}",
            )
        }
        recordLiveBufferedDuration()
        val recovered = current.frozen && last > 0L && now - last <= VideoLiveState.FREEZE_MS
        if (measuredFps != null && measuredFps > 0f) lastKnownFps = measuredFps
        _ui.value = current.copy(
            measuredFps = measuredFps,
            p95IntervalMs = p95,
            decoderDroppedFrames = dropped,
            droppedFrames = dropped,
            measuredBytesPerSec = measuredBytes,
            lastFrameAt = last,
            lastRenderedFrameAt = keptRenderedAt,
            frozen = if (recovered) false else current.frozen,
            playerState = if (recovered) FpvHudFormat.PLAYER_LIVE else current.playerState,
            playerError = if (recovered) null else current.playerError,
            stallCount = stallCount,
            lastStallGapMs = lastStallGap,
        )
    }

    private fun recordLiveBufferedDuration() {
        val buffered = liveBufferedOverrideMs
            ?: player?.let { runCatching { it.totalBufferedDuration }.getOrNull() }
            ?: return
        lastBufferedDurationMs = buffered
        rtspPlaybackSpeed = 1.0f
    }

    fun checkFreeze(recordTransitioning: Boolean) {
        val ui = _ui.value
        val now = Clocks.elapsedRealtime()
        val last = lastFrameAtMs.takeIf { it > 0L } ?: ui.lastFrameAt
        val claims = ui.running && (ui.firstFrameRendered || ui.playerState == FpvHudFormat.PLAYER_DECODER_READY)
        if (VideoLiveState.isFrozen(now, last, claims && ui.firstFrameRendered, recordTransitioning, ui.firstFrameRendered)) {
            if (!ui.frozen) {
                LinkEventLog.record("rtsp", "drop", "RTSP bevroren > ${VideoLiveState.FREEZE_MS} ms zonder nieuw frame")
                _ui.value = ui.copy(
                    frozen = true,
                    playerState = FpvHudFormat.PLAYER_FROZEN,
                    playerError = "FROZEN",
                    wasLive = true,
                )
            }
        }
    }

    @Synchronized
    fun restartAfterError() {
        val settings = lastSettings ?: return
        val attempt = _ui.value.reconnectAttempt + 1
        var forceTcp = _ui.value.forceTcpFallback
        if (lastTransport == RtspTransport.AUTO && attempt > 0 && _ui.value.rtpTransport != "TCP") {
            forceTcp = true
        }
        recoveryStartedAt = Clocks.elapsedRealtime()
        try {
            stopRelease()
            _ui.value = _ui.value.copy(reconnectAttempt = attempt, forceTcpFallback = forceTcp)
            start(settings, lastTransport, forceTcp)
        } catch (t: Throwable) {
            LinkEventLog.record("rtsp", "drop", "RTSP restart ${t.javaClass.simpleName}: ${t.message ?: "—"}")
            _ui.value = _ui.value.copy(
                playerError = t.javaClass.simpleName + ": " + (t.message ?: "RTSP restart failed"),
                playerState = FpvHudFormat.PLAYER_ERROR,
            )
        }
    }

    @Synchronized
    fun fallbackTransport(reason: String) {
        if (_ui.value.firstFrameRendered) return
        if (lastTransport != RtspTransport.AUTO) return
        val settings = lastSettings ?: return
        val nextTcp = AutoRtspStart.fallbackTargetTcp(_ui.value.rtpTransport)
        LinkEventLog.record("rtsp", "drop", reason)
        recoveryStartedAt = Clocks.elapsedRealtime()
        try {
            stopRelease()
            fellBack = true
            _ui.value = _ui.value.copy(
                reconnectAttempt = _ui.value.reconnectAttempt + 1,
                forceTcpFallback = nextTcp,
            )
            start(settings, lastTransport, nextTcp)
        } catch (t: Throwable) {
            LinkEventLog.record("rtsp", "drop", "RTSP fallback ${t.javaClass.simpleName}: ${t.message ?: "—"}")
            _ui.value = _ui.value.copy(
                playerError = t.javaClass.simpleName + ": " + (t.message ?: "RTSP fallback failed"),
                playerState = FpvHudFormat.PLAYER_ERROR,
            )
        }
    }

    fun fallbackToTcp(reason: String) = fallbackTransport(reason)

    fun markStall(reason: String) {
        LinkEventLog.record("rtsp", "drop", reason)
        _ui.value = _ui.value.copy(playerError = reason, playerState = FpvHudFormat.PLAYER_ERROR)
    }

    fun checkConnectTimeout(
        recordTransitioning: Boolean,
        shouldRun: Boolean,
        now: Long = Clocks.elapsedRealtime(),
    ): Boolean {
        val ui = _ui.value
        val pendingFallback = shouldFallbackUdpToTcp(now)
        if (!RtspConnectWatchdog.shouldRecover(
                running = ui.running,
                firstFrameRendered = ui.firstFrameRendered,
                startedAtMs = ui.startedAt,
                nowMs = now,
                playerState = ui.playerState,
                playerError = ui.playerError,
                recordTransitioning = recordTransitioning,
                shouldRun = shouldRun,
                udpFallbackPending = pendingFallback,
            )
        ) {
            return false
        }
        val reason = RtspConnectWatchdog.reason(ui.playerState)
        LinkEventLog.record("rtsp", "drop", reason)
        _ui.value = ui.copy(playerError = reason, playerState = FpvHudFormat.PLAYER_ERROR)
        return true
    }

    @Synchronized
    fun recoverFrozen(reason: String) {
        if (!_ui.value.frozen) return
        LinkEventLog.record("rtsp", "drop", reason)
        recoveryStartedAt = Clocks.elapsedRealtime()
        val settings = lastSettings ?: return
        val transport = lastTransport
        val forceTcp = _ui.value.forceTcpFallback
        try {
            stopRelease()
            _ui.value = _ui.value.copy(
                frozen = true,
                playerState = FpvHudFormat.PLAYER_FROZEN,
                playerError = "FROZEN",
                wasLive = true,
                reconnectAttempt = _ui.value.reconnectAttempt + 1,
            )
            start(settings, transport, forceTcp)
        } catch (t: Throwable) {
            LinkEventLog.record("rtsp", "drop", "RTSP freeze recovery ${t.javaClass.simpleName}: ${t.message ?: "—"}")
            _ui.value = _ui.value.copy(
                playerError = t.javaClass.simpleName + ": " + (t.message ?: "RTSP freeze recovery failed"),
                playerState = FpvHudFormat.PLAYER_ERROR,
            )
        }
    }

    fun isLive(): Boolean = VideoLiveState.isLive(_ui.value.playerState, _ui.value.firstFrameRendered, _ui.value.frozen)

    fun shouldFallbackUdpToTcp(now: Long = Clocks.elapsedRealtime()): Boolean {
        val ui = _ui.value
        return AutoRtspStart.shouldFallback(
            transport = lastTransport,
            running = ui.running,
            firstFrameRendered = ui.firstFrameRendered,
            startedAtMs = ui.startedAt,
            nowMs = now,
            rtpTransport = ui.rtpTransport,
            alreadyFellBack = fellBack,
            fallbackMs = LinkHealth.RTSP_UDP_FALLBACK_MS,
        )
    }

    private fun markFirstFrameLocked() {
        val now = Clocks.elapsedRealtime()
        val current = _ui.value
        val ttff = if (current.startedAt > 0L) (now - current.startedAt).coerceAtLeast(0L) else null
        val recovery = if (recoveryStartedAt > 0L) (now - recoveryStartedAt).coerceAtLeast(0L) else current.recoveryDurationMs
        if (current.reconnectAttempt > 0 && VideoLiveState.reconnectSucceeded(true)) {
            LinkEventLog.record("rtsp", "reconnect", "RTSP weer Live na ${current.reconnectAttempt} poging(en)")
        }
        lastFrameAtMs = now
        lastRenderedFrameAtMs = now
        _ui.value = current.copy(
            firstFrameRendered = true,
            playerError = null,
            playerState = FpvHudFormat.PLAYER_LIVE,
            wasLive = true,
            reconnectAttempt = 0,
            frozen = false,
            lastFrameAt = now,
            lastRenderedFrameAt = now,
            intentionalStop = false,
            timeToFirstFrameMs = ttff ?: current.timeToFirstFrameMs,
            recoveryDurationMs = recovery,
        )
        recoveryStartedAt = 0L
        onProvenTransport?.invoke(current.rtpTransport)
    }

    private fun applyDeclaredFormat(state: RtspUiState, format: Format): RtspUiState {
        return state.copy(
            videoWidth = format.width.takeIf { it > 0 } ?: state.videoWidth,
            videoHeight = format.height.takeIf { it > 0 } ?: state.videoHeight,
            declaredFps = format.frameRate.takeIf { it > 0f } ?: state.declaredFps,
            declaredBitrateBps = format.bitrate.takeIf { it > 0 } ?: state.declaredBitrateBps,
            videoFps = format.frameRate.takeIf { it > 0f } ?: state.videoFps,
            observedBitrateBps = format.bitrate.takeIf { it > 0 } ?: state.observedBitrateBps,
            videoCodec = format.codecs ?: format.sampleMimeType ?: state.videoCodec,
            pixelWidthHeightRatio = format.pixelWidthHeightRatio.takeIf { it > 0f } ?: state.pixelWidthHeightRatio,
        )
    }

    private fun measuredFps(): Float? {
        if (frameTimeCount < 2) return null
        val times = LongArray(frameTimeCount) { idx ->
            val start = if (frameTimeCount < frameTimes.size) 0 else frameTimeIndex
            frameTimes[(start + idx) % frameTimes.size]
        }
        val span = (times.last() - times.first()).coerceAtLeast(1L)
        return ((frameTimeCount - 1) * 1000f) / span.toFloat()
    }

    private fun p95IntervalMs(): Long? {
        if (frameTimeCount < 3) return null
        val intervals = LongArray(frameTimeCount - 1)
        val start = if (frameTimeCount < frameTimes.size) 0 else frameTimeIndex
        var prev = frameTimes[start % frameTimes.size]
        for (i in 1 until frameTimeCount) {
            val next = frameTimes[(start + i) % frameTimes.size]
            intervals[i - 1] = (next - prev).coerceAtLeast(0L)
            prev = next
        }
        intervals.sort()
        val index = ((intervals.size - 1) * 0.95).toInt().coerceIn(0, intervals.lastIndex)
        return intervals[index]
    }

    private fun bindSurfaceLocked() {
        val view = textureView ?: return
        runCatching { player?.setVideoTextureView(view) }
        _ui.value = _ui.value.copy(
            surfaceAttached = true,
            surfaceWidth = view.width,
            surfaceHeight = view.height,
        )
    }

    companion object {
        fun robolectricRuntime(): Boolean {
            val fingerprint = android.os.Build.FINGERPRINT.orEmpty()
            return fingerprint.contains("robolectric", ignoreCase = true)
        }
    }
}
