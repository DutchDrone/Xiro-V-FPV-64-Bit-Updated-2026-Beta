package nl.xiro.xplorerv.net

/**
 * Combined live-view presets for cmd=2010 + cmd=2014.
 * 2010=0 is 1280×720 and 2010=3 is 640×360 on UG3300_C_FW_4.9.1_150827_H.
 * cmd=2014 str is KB/s. Targets: Range 1.5 Mbps (188 KB/s), Balanced 3.0 Mbps
 * (375 KB/s), Sharp 4.5 Mbps (563 KB/s). 2010=2 stays unconfirmed and falls
 * back to 2010=0 when the camera rejects it.
 */
data class StreamQuickPreset(
    val id: String,
    val labelEn: String,
    val labelNl: String,
    val liveSizePar: String,
    val liveBitrateKbps: String,
    val fallbackLiveSizePar: String? = null,
) {
    fun label(dutch: Boolean): String = if (dutch) labelNl else labelEn
}

object StreamQuickPresets {
    const val RANGE_KBPS = "188"
    const val BALANCED_KBPS = "375"
    const val SHARP_KBPS = "563"

    val ALL = listOf(
        StreamQuickPreset(
            "range",
            "Range (2010=3 · 640×360 · 2014 188 KB/s · 1.5 Mbps)",
            "Bereik (2010=3 · 640×360 · 2014 188 KB/s · 1,5 Mbps)",
            "3",
            RANGE_KBPS,
        ),
        StreamQuickPreset(
            "balanced",
            "Balanced (2010=2 unconfirmed, fallback 2010=0 · 2014 375 KB/s · 3.0 Mbps)",
            "Gebalanceerd (2010=2 onbevestigd, fallback 2010=0 · 2014 375 KB/s · 3,0 Mbps)",
            "2",
            BALANCED_KBPS,
            fallbackLiveSizePar = "0",
        ),
        StreamQuickPreset(
            "sharp",
            "Sharp (2010=0 · 1280×720 · 2014 563 KB/s · 4.5 Mbps)",
            "Scherp (2010=0 · 1280×720 · 2014 563 KB/s · 4,5 Mbps)",
            "0",
            SHARP_KBPS,
        ),
    )

    fun byId(id: String): StreamQuickPreset? = ALL.firstOrNull { it.id == id }
}
