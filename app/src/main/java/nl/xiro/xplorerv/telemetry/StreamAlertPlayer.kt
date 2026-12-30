package nl.xiro.xplorerv.telemetry

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class StreamAlertPlayer(private val context: Context) {
    fun play(beep: Boolean, vibrate: Boolean, volumePct: Int) {
        if (vibrate) vibrateShort()
        if (beep) playTone(volumePct)
    }

    private fun vibrateShort() {
        runCatching {
            val vibrator = vibrator() ?: return
            if (!vibrator.hasVibrator()) return
            vibrator.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun playTone(volumePct: Int) {
        try {
            val volume = volumePct.coerceIn(0, 100)
            if (volume <= 0) return
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
            android.os.Handler(context.mainLooper).postDelayed({ tone.release() }, 250)
        } catch (_: Exception) {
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
