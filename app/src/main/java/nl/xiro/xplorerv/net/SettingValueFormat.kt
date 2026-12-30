package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.ui.fpv.SharpeningLevel

/**
 * Honest setting labels. Pixel dimensions are shown only for named recording
 * presets already used by the app; unconfirmed UG3300 par maps stay in the info sheet.
 */
object SettingValueFormat {
    const val UNCONFIRMED_UG3300_EN = "exact mapping unconfirmed on UG3300"
    const val UNCONFIRMED_UG3300_NL = "exacte mapping niet bevestigd op UG3300"

    fun photoSize(par: String?): String {
        val value = par?.ifBlank { null } ?: return "—"
        return "par=$value"
    }

    fun video(par: String?): String = when (par) {
        "0" -> "1920×1080 @ 30 fps · 16:9"
        "1" -> "1280×720 @ 60 fps · 16:9"
        "2" -> "1280×720 @ 30 fps · 16:9"
        "3" -> "640×480 @ 120 fps · 4:3"
        null, "" -> "—"
        else -> "par=$par"
    }

    fun bitrate(kbPerSec: String?): String {
        val kb = kbPerSec?.ifBlank { null } ?: return "—"
        val mbps = BitrateMath.formatMbps(kb) ?: return "$kb KB/s"
        return "$mbps Mbps · $kb KB/s"
    }

    fun bitrateWithRate(kbPerSec: String?): String {
        val base = bitrate(kbPerSec)
        val mbPerMin = mbPerMin(kbPerSec) ?: return base
        return "$base · ~$mbPerMin MB/min"
    }

    fun mbPerMin(kbPerSec: String?): String? {
        val kb = BitrateMath.parseKbPerSec(kbPerSec) ?: return null
        val mbps = BitrateMath.kbPerSecToMbps(kb)
        val value = mbps * 60.0 / 8.0
        return if (value >= 10.0) value.toInt().toString() else String.format(java.util.Locale.US, "%.1f", value)
    }

    fun streamPreset(
        id: String,
        autoRung: AdaptiveRung = AdaptiveRung.BALANCED,
        dutch: Boolean = false,
    ): String {
        if (id == "auto") {
            return AdaptiveStreamMachine.displayLabel(autoRung, dutch) + " · " + streamNumbers(autoRung.liveSizePar, autoRung.bitrateKbps)
        }
        val preset = StreamQuickPresets.ALL.firstOrNull { it.id == id }
            ?: StreamQuickPresets.ALL.first { it.id == "balanced" }
        val name = if (dutch) preset.labelNl.substringBefore(" (") else preset.labelEn.substringBefore(" (")
        return "$name · ${streamNumbers(preset.liveSizePar, preset.liveBitrateKbps)}"
    }

    fun streamNumbers(liveSizePar: String, kbPerSec: String): String {
        return "2010 par=$liveSizePar · ${bitrate(kbPerSec)}"
    }

    fun buffer(preset: BufferPreset): String {
        return "${preset.minBufferMs} / ${preset.maxBufferMs} / ${preset.playbackBufferMs} / ${preset.rebufferMs} ms"
    }

    fun flicker(par: String?, dutch: Boolean = false): String = when (par) {
        "0" -> if (dutch) "50 Hz (EU)" else "50 Hz (EU)"
        "1" -> if (dutch) "60 Hz (US)" else "60 Hz (US)"
        null, "" -> "—"
        else -> "par=$par"
    }

    fun sharpening(level: SharpeningLevel, dutch: Boolean = false): String = when (level) {
        SharpeningLevel.OFF -> if (dutch) "Uit / 0" else "Off / 0"
        SharpeningLevel.LOW -> if (dutch) "Laag / 1" else "Low / 1"
        SharpeningLevel.MEDIUM -> if (dutch) "Middel / 2" else "Medium / 2"
    }

    fun cameraZoom(par: String?): String = when (par) {
        "0" -> "1.0×"
        "1" -> "2.0×"
        "2" -> "3.0×"
        "3" -> "4.0×"
        null, "" -> "—"
        else -> "par=$par"
    }

    fun previewZoom(value: Float): String = String.format(java.util.Locale.US, "%.1f×", value)

    fun proImage(par: String?): String {
        val value = par?.ifBlank { null } ?: return "—"
        return "par=$value"
    }

    fun onOff(enabled: Boolean, dutch: Boolean): String =
        if (enabled) UiCopy.t("Aan", "On", dutch) else UiCopy.t("Uit", "Off", dutch)

    fun batteryAlert(enabled: Boolean, dutch: Boolean): String =
        if (enabled) UiCopy.t("Aan · 30%/20%", "On · 30%/20%", dutch) else onOff(false, dutch)

    fun timeSync(enabled: Boolean, dutch: Boolean): String =
        if (enabled) UiCopy.t("Aan (3005/3006)", "On (3005/3006)", dutch) else onOff(false, dutch)

    fun keepAlive(dutch: Boolean): String =
        UiCopy.t("Aan tijdens Live · cmd=3016", "On while Live · cmd=3016", dutch)

    fun transport(label: String): String = label
}
