package nl.xiro.xplorerv.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object FlightHaptics {
    fun shutter(context: Context) = pulse(context, 18)
    fun record(context: Context) = pulse(context, 28)
    fun critical(context: Context) = pulse(context, 40)

    fun pulse(context: Context, durationMs: Long) {
        runCatching {
            val vibrator = vibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }

    private fun vibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= 31) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}

class CriticalHapticGate {
    private var armed = true

    fun onSeverity(critical: Boolean): Boolean {
        if (!critical) {
            armed = true
            return false
        }
        if (!armed) return false
        armed = false
        return true
    }
}
