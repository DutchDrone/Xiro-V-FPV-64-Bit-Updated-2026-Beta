package nl.xiro.xplorerv.telemetry

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class StreamAlertPlayer(private val context: Context) {
    private var tone: ToneGenerator? = null
    private var toneVolume = -1

    fun play(beep: Boolean, vibrate: Boolean, volumePct: Int) {
        try {
            if (vibrate) vibrateShort()
            if (beep) playTone(volumePct)
        } catch (_: Throwable) {
        }
    }

    private fun vibrateShort() {
        runCatching {
            val vibrator = vibrator() ?: return
            if (!vibrator.hasVibrator()) return
            vibrator.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun playTone(volumePct: Int) {
        val volume = volumePct.coerceIn(0, 100)
        if (volume <= 0) return
        val generator = toneGenerator(volume) ?: return
        generator.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
    }

    private fun toneGenerator(volume: Int): ToneGenerator? {
        val existing = tone
        if (existing != null && toneVolume == volume) return existing
        runCatching { existing?.release() }
        tone = null
        toneVolume = volume
        return try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume).also { tone = it }
        } catch (_: Throwable) {
            null
        }
    }

    private fun vibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= 31) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
