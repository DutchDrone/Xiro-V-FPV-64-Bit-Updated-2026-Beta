package nl.xiro.xplorerv.net

import android.content.Context
import android.media.MediaFormat
import android.os.Build
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import java.io.IOException

enum class BufferPreset(
    val storageValue: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackBufferMs: Int,
    val rebufferMs: Int,
) {
    ULTRA("ultra", 400, 1200, 200, 350),
    BALANCED("balanced", 1000, 2500, 250, 500),
    SMOOTH("smooth", 1500, 3500, 400, 800);

    companion object {
        fun fromStorage(value: String?): BufferPreset =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * Tuned for the user's LIVE555 v2013.07.03 H.264 stream:
 * 640×360, Main L3.1, 1 ref frame, b=AS:2000, VUI timing: 0.
 * Default Balanced avoids the 150/250 ms micro-rebuffer loop on jittery Wi-Fi.
 */
@UnstableApi
object LowLatencyPlayback {
    const val MIN_BUFFER_MS = 1000
    const val MAX_BUFFER_MS = 2500
    const val PLAYBACK_BUFFER_MS = 250
    const val REBUFFER_MS = 500
    const val RTSP_TIMEOUT_MS = 4_000L

    fun loadControl(preset: BufferPreset = BufferPreset.BALANCED): LoadControl {
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                preset.minBufferMs,
                preset.maxBufferMs,
                preset.playbackBufferMs,
                preset.rebufferMs,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(0, false)
            .build()
    }

    fun renderersFactory(context: Context, lowLatency: Boolean = false): DefaultRenderersFactory {
        val factory = object : DefaultRenderersFactory(context) {
            override fun getCodecAdapterFactory(): MediaCodecAdapter.Factory {
                return LowLatencyMediaCodecAdapterFactory(super.getCodecAdapterFactory(), lowLatency)
            }
        }
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(MediaCodecSelector.DEFAULT)
        if (Build.VERSION.SDK_INT >= 29) {
            factory.forceEnableMediaCodecAsynchronousQueueing()
        }
        return factory
    }
}

@UnstableApi
private class LowLatencyMediaCodecAdapterFactory(
    private val inner: MediaCodecAdapter.Factory,
    private val lowLatency: Boolean,
) : MediaCodecAdapter.Factory {
    @Throws(IOException::class)
    override fun createAdapter(configuration: MediaCodecAdapter.Configuration): MediaCodecAdapter {
        val format = configuration.mediaFormat
        if (lowLatency && Build.VERSION.SDK_INT >= 30) {
            format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        }
        format.setInteger(MediaFormat.KEY_PRIORITY, 0)
        return try {
            inner.createAdapter(configuration)
        } catch (first: IOException) {
            if (lowLatency && Build.VERSION.SDK_INT >= 30) {
                format.setInteger(MediaFormat.KEY_LOW_LATENCY, 0)
                inner.createAdapter(configuration)
            } else {
                throw first
            }
        }
    }
}
