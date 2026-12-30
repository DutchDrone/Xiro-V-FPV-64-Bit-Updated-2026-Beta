package nl.xiro.xplorerv.voice

import nl.xiro.xplorerv.telemetry.BatteryThresholds

enum class VoiceCategory { GPS, LINK, BATTERY, SD, CAMERA }

data class VoiceUtterance(
    val category: VoiceCategory,
    val phrase: String,
)

data class VoiceAlertSample(
    val nowMs: Long,
    val dutch: Boolean,
    val gpsListening: Boolean = false,
    val gpsStale: Boolean = true,
    val gpsHasFrame: Boolean = false,
    val gpsCoordsValid: Boolean = false,
    val gpsB23: Int? = null,
    val gpsSafe: Boolean = false,
    val wasLive: Boolean = false,
    val playerLive: Boolean = false,
    val playerLost: Boolean = false,
    val reconnecting: Boolean = false,
    val rssiDbm: Int? = null,
    val heartbeatOk: Boolean? = null,
    val udpStale: Boolean = true,
    val adaptiveSteppedDown: Boolean = false,
    val playerBuffering: Boolean = false,
    val batteryPct: Int? = null,
    val batteryFresh: Boolean = false,
    val freeSdBytes: Long? = null,
    val recording: Boolean = false,
    val recordingStoppedUnexpectedly: Boolean = false,
    val cameraWriteFailed: Boolean = false,
)

/**
 * Edge-triggered spoken alerts. Unknown/— states stay silent.
 * Each category has a cooldown; recovery resets that category.
 */
class VoiceAlertMachine(
    private val cooldownMs: Long = COOLDOWN_MS,
) {
    private var gpsWasLocked = false
    private var lastGps: GpsLevel = GpsLevel.UNKNOWN
    private var lastLink: LinkLevel = LinkLevel.UNKNOWN
    private var lastBatteryBand: Int? = null
    private var firedBattery30 = false
    private var firedBattery20 = false
    private var firedBattery15 = false
    private var firedBattery10 = false
    private var lastSpokenBatterySeverity = 0
    private var lastSd: SdLevel = SdLevel.UNKNOWN
    private var lastCameraFail = false
    private var lastUnexpectedStop = false
    private val lastSpokenAt = mutableMapOf<VoiceCategory, Long>()

    fun reset() {
        gpsWasLocked = false
        lastGps = GpsLevel.UNKNOWN
        lastLink = LinkLevel.UNKNOWN
        lastBatteryBand = null
        firedBattery30 = false
        firedBattery20 = false
        firedBattery15 = false
        firedBattery10 = false
        lastSpokenBatterySeverity = 0
        lastSd = SdLevel.UNKNOWN
        lastCameraFail = false
        lastUnexpectedStop = false
        lastSpokenAt.clear()
    }

    fun onSample(sample: VoiceAlertSample): List<VoiceUtterance> {
        val out = mutableListOf<VoiceUtterance>()
        speakGps(sample)?.let { out += it }
        speakLink(sample)?.let { out += it }
        speakBattery(sample)?.let { out += it }
        speakSd(sample)?.let { out += it }
        speakCamera(sample)?.let { out += it }
        return out
    }

    private fun speakGps(sample: VoiceAlertSample): VoiceUtterance? {
        val level = gpsLevel(sample)
        if (level == GpsLevel.OK) gpsWasLocked = true
        val previous = lastGps
        lastGps = level
        if (level == GpsLevel.UNKNOWN) return null
        if (level == previous) return null
        if (level == GpsLevel.OK) {
            if (previous == GpsLevel.UNKNOWN) return null
            lastSpokenAt.remove(VoiceCategory.GPS)
            return utter(sample, VoiceCategory.GPS, sample.dutch, "GPS-signaal hersteld", "GPS signal restored")
        }
        val phrase = when (level) {
            GpsLevel.MODERATE -> if (sample.dutch) "GPS-signaal matig" else "GPS signal moderate"
            GpsLevel.POOR -> if (sample.dutch) "GPS-signaal slecht" else "GPS signal poor"
            GpsLevel.LOST -> if (sample.dutch) "GPS-signaal weg" else "GPS signal lost"
            else -> return null
        }
        return cooled(sample, VoiceCategory.GPS, phrase)
    }

    private fun gpsLevel(sample: VoiceAlertSample): GpsLevel {
        val live = sample.gpsListening && !sample.gpsStale && sample.gpsHasFrame
        if (!live || !sample.gpsCoordsValid) {
            return if (gpsWasLocked) GpsLevel.LOST else GpsLevel.UNKNOWN
        }
        val b23 = sample.gpsB23 ?: return if (gpsWasLocked) GpsLevel.LOST else GpsLevel.UNKNOWN
        if (sample.gpsSafe && b23 >= 5) return GpsLevel.OK
        if (b23 >= 5) return GpsLevel.MODERATE
        if (b23 >= 1) return GpsLevel.POOR
        return if (gpsWasLocked) GpsLevel.LOST else GpsLevel.UNKNOWN
    }

    private fun speakLink(sample: VoiceAlertSample): VoiceUtterance? {
        val level = linkLevel(sample)
        val previous = lastLink
        lastLink = level
        if (level == LinkLevel.UNKNOWN) return null
        if (level == previous) return null
        if (level == LinkLevel.OK) {
            if (previous == LinkLevel.UNKNOWN) return null
            lastSpokenAt.remove(VoiceCategory.LINK)
            return utter(sample, VoiceCategory.LINK, sample.dutch, "Verbinding hersteld", "Connection restored")
        }
        val phrase = when (level) {
            LinkLevel.MODERATE -> if (sample.dutch) "Verbinding matig" else "Connection moderate"
            LinkLevel.POOR -> if (sample.dutch) "Verbinding slecht" else "Connection poor"
            LinkLevel.RECONNECTING -> if (sample.dutch) "Verbinding opnieuw verbinden" else "Connection reconnecting"
            LinkLevel.LOST -> if (sample.dutch) "Verbinding verbroken" else "Connection lost"
            else -> return null
        }
        return cooled(sample, VoiceCategory.LINK, phrase)
    }

    private fun linkLevel(sample: VoiceAlertSample): LinkLevel {
        if (!sample.wasLive) return LinkLevel.UNKNOWN
        val lost = sample.playerLost || sample.heartbeatOk == false || (sample.udpStale && sample.wasLive && !sample.playerLive)
        if (lost) return LinkLevel.LOST
        if (sample.reconnecting && !sample.playerLive) return LinkLevel.RECONNECTING
        val rssi = sample.rssiDbm
        if (rssi != null && rssi <= -80) return LinkLevel.POOR
        if (sample.adaptiveSteppedDown || sample.playerBuffering || (rssi != null && rssi <= -70)) {
            return LinkLevel.MODERATE
        }
        if (sample.playerLive) return LinkLevel.OK
        return LinkLevel.UNKNOWN
    }

    private fun speakBattery(sample: VoiceAlertSample): VoiceUtterance? {
        if (!sample.batteryFresh) return null
        val pct = sample.batteryPct ?: return null
        if (pct !in 0..100) return null
        rearmBatteryLevels(pct)
        val previous = lastBatteryBand
        lastBatteryBand = pct
        if (previous == null) return null
        val phrase = when {
            !firedBattery10 && previous > BatteryThresholds.VOICE_CRITICAL &&
                pct <= BatteryThresholds.VOICE_CRITICAL -> {
                markBatteryFiredThrough(BatteryThresholds.VOICE_CRITICAL)
                if (sample.dutch) "Let op, accu kritiek" else "Warning, battery critical"
            }
            !firedBattery15 && previous > BatteryThresholds.VOICE_SEVERE &&
                pct <= BatteryThresholds.VOICE_SEVERE -> {
                markBatteryFiredThrough(BatteryThresholds.VOICE_SEVERE)
                if (sample.dutch) "Let op, accu kritiek" else "Warning, battery critical"
            }
            !firedBattery20 && previous > BatteryThresholds.CRITICAL &&
                pct <= BatteryThresholds.CRITICAL -> {
                markBatteryFiredThrough(BatteryThresholds.CRITICAL)
                if (sample.dutch) "Accu 20 procent" else "Battery 20 percent"
            }
            !firedBattery30 && previous > BatteryThresholds.WARN &&
                pct <= BatteryThresholds.WARN -> {
                markBatteryFiredThrough(BatteryThresholds.WARN)
                if (sample.dutch) "Accu 30 procent" else "Battery 30 percent"
            }
            else -> return null
        }
        val severity = batterySeverity(pct)
        val last = lastSpokenAt[VoiceCategory.BATTERY]
        val cooledDown = last == null || sample.nowMs - last >= cooldownMs
        if (!cooledDown && severity <= lastSpokenBatterySeverity) return null
        lastSpokenAt[VoiceCategory.BATTERY] = sample.nowMs
        lastSpokenBatterySeverity = severity
        return VoiceUtterance(VoiceCategory.BATTERY, phrase)
    }

    private fun rearmBatteryLevels(pct: Int) {
        val hysteresis = BatteryThresholds.HYSTERESIS_PCT
        if (pct > BatteryThresholds.SWAP_REARM_ABOVE) {
            firedBattery30 = false
            firedBattery20 = false
            firedBattery15 = false
            firedBattery10 = false
            lastSpokenAt.remove(VoiceCategory.BATTERY)
            lastSpokenBatterySeverity = 0
            return
        }
        if (pct > BatteryThresholds.WARN + hysteresis) firedBattery30 = false
        if (pct > BatteryThresholds.CRITICAL + hysteresis) firedBattery20 = false
        if (pct > BatteryThresholds.VOICE_SEVERE + hysteresis) firedBattery15 = false
        if (pct > BatteryThresholds.VOICE_CRITICAL + hysteresis) firedBattery10 = false
    }

    private fun markBatteryFiredThrough(level: Int) {
        if (level <= BatteryThresholds.WARN) firedBattery30 = true
        if (level <= BatteryThresholds.CRITICAL) firedBattery20 = true
        if (level <= BatteryThresholds.VOICE_SEVERE) firedBattery15 = true
        if (level <= BatteryThresholds.VOICE_CRITICAL) firedBattery10 = true
    }

    private fun batterySeverity(pct: Int): Int = when {
        pct <= BatteryThresholds.VOICE_CRITICAL -> 4
        pct <= BatteryThresholds.VOICE_SEVERE -> 3
        pct <= BatteryThresholds.CRITICAL -> 2
        pct <= BatteryThresholds.WARN -> 1
        else -> 0
    }

    private fun speakSd(sample: VoiceAlertSample): VoiceUtterance? {
        val level = sdLevel(sample)
        val previous = lastSd
        lastSd = level
        if (level == SdLevel.UNKNOWN) return null
        if (level == previous) return null
        if (level == SdLevel.OK) {
            if (previous == SdLevel.UNKNOWN) return null
            lastSpokenAt.remove(VoiceCategory.SD)
            return null
        }
        val phrase = when (level) {
            SdLevel.LOW -> if (sample.dutch) "SD-kaart bijna vol" else "SD card almost full"
            SdLevel.CRITICAL -> if (sample.dutch) "SD-kaart kritiek laag" else "SD card critically low"
            SdLevel.MISSING -> if (sample.dutch) "SD-kaart vol of ontbreekt" else "SD card full or missing"
            else -> return null
        }
        return cooled(sample, VoiceCategory.SD, phrase)
    }

    private fun sdLevel(sample: VoiceAlertSample): SdLevel {
        val bytes = sample.freeSdBytes ?: return SdLevel.UNKNOWN
        if (bytes < 0L || (sample.recording && bytes == 0L)) return SdLevel.MISSING
        if (bytes < 524_288_000L) return SdLevel.CRITICAL
        if (bytes < 1_610_612_736L) return SdLevel.LOW
        return SdLevel.OK
    }

    private fun speakCamera(sample: VoiceAlertSample): VoiceUtterance? {
        val fail = sample.cameraWriteFailed
        val unexpected = sample.recordingStoppedUnexpectedly
        val failEdge = fail && !lastCameraFail
        val stopEdge = unexpected && !lastUnexpectedStop
        lastCameraFail = fail
        lastUnexpectedStop = unexpected
        if (!fail && !unexpected) {
            lastSpokenAt.remove(VoiceCategory.CAMERA)
            return null
        }
        val phrase = when {
            failEdge -> if (sample.dutch) "Camerafout" else "Camera error"
            stopEdge -> if (sample.dutch) "Opname onverwacht gestopt" else "Recording stopped unexpectedly"
            else -> return null
        }
        return cooled(sample, VoiceCategory.CAMERA, phrase)
    }

    private fun cooled(sample: VoiceAlertSample, category: VoiceCategory, phrase: String): VoiceUtterance? {
        val last = lastSpokenAt[category]
        if (last != null && sample.nowMs - last < cooldownMs) return null
        lastSpokenAt[category] = sample.nowMs
        return VoiceUtterance(category, phrase)
    }

    private fun utter(
        sample: VoiceAlertSample,
        category: VoiceCategory,
        dutch: Boolean,
        nl: String,
        en: String,
    ): VoiceUtterance? {
        lastSpokenAt[category] = sample.nowMs
        return VoiceUtterance(category, if (dutch) nl else en)
    }

    private enum class GpsLevel { UNKNOWN, OK, MODERATE, POOR, LOST }
    private enum class LinkLevel { UNKNOWN, OK, MODERATE, POOR, RECONNECTING, LOST }
    private enum class SdLevel { UNKNOWN, OK, LOW, CRITICAL, MISSING }

    companion object {
        const val COOLDOWN_MS = 18_000L
    }
}
