package nl.xiro.xplorerv.telemetry

/**
 * Battery candidate `b[52]` (`~%`) thresholds.
 *
 * Beep, vibration, and HUD use [WARN] and [CRITICAL].
 * Voice also speaks [VOICE_SEVERE] and [VOICE_CRITICAL]; that extra pair is intended.
 * A level re-arms only after the reading rises above threshold + [HYSTERESIS_PCT].
 * A rise above [SWAP_REARM_ABOVE] is treated as a battery swap and re-arms every level.
 */
object BatteryThresholds {
    const val WARN = 30
    const val CRITICAL = 20
    const val VOICE_SEVERE = 15
    const val VOICE_CRITICAL = 10
    const val HYSTERESIS_PCT = 5
    const val SWAP_REARM_ABOVE = WARN + HYSTERESIS_PCT
}
