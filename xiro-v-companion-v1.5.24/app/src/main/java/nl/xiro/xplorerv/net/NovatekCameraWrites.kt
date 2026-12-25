package nl.xiro.xplorerv.net

/**
 * Novatek write URLs for stream and recording settings.
 * 2010/2002/1002 use `par`. 2013/2014 use `str` (KB/s according to Novatek docs).
 * Firmware may reject a value; the real XML stays leading.
 * Draft `par` indices are firmware-dependent and unconfirmed on XIRO.
 */
data class ResolutionPreset(
    val par: String,
    val labelEn: String,
    val labelNl: String,
) {
    fun label(dutch: Boolean): String = if (dutch) labelNl else labelEn
}

object NovatekCameraWrites {
    val LIVE_SIZE_PRESETS = listOf("0", "1", "2", "3")
    val MOVIE_SIZE_PRESETS = listOf("0", "1", "2", "3")
    val PHOTO_SIZE_PRESETS = listOf("0", "1", "2")
    val BITRATE_KBPS_PRESETS = listOf(
        StreamQuickPresets.RANGE_KBPS,
        StreamQuickPresets.BALANCED_KBPS,
        StreamQuickPresets.SHARP_KBPS,
        "800",
        "1200",
    )
    val MOVIE_BITRATE_KBPS_PRESETS = MovieBitratePresets.ALL.map { it.kbPerSec }

    val MOVIE_SIZE_LABELED_PRESETS = listOf(
        ResolutionPreset("0", "1080p 30 fps (par=0?)", "1080p 30 fps (par=0?)"),
        ResolutionPreset("1", "720p 60 fps (par=1?)", "720p 60 fps (par=1?)"),
        ResolutionPreset("2", "720p 30 fps (par=2?)", "720p 30 fps (par=2?)"),
        ResolutionPreset("3", "480p 120 fps (Slow-Mo) (par=3?)", "480p 120 fps (Slow-Mo) (par=3?)"),
    )

    val LIVE_SIZE_LABELED_PRESETS = listOf(
        ResolutionPreset("0", "1280×720 (2010=0, confirmed)", "1280×720 (2010=0, bevestigd)"),
        ResolutionPreset("1", "Live-view par=1 (unconfirmed)", "Live-view par=1 (nog te testen)"),
        ResolutionPreset("2", "Live-view par=2 (unconfirmed)", "Live-view par=2 (nog te testen)"),
        ResolutionPreset("3", "640×360 (2010=3, confirmed)", "640×360 (2010=3, bevestigd)"),
    )

    fun liveSizeUrl(cameraIp: String, par: String): String =
        NovatekUrlBuilder.commandUrl(cameraIp, NovatekCommands.LIVE_SIZE, par = par)

    fun movieSizeUrl(cameraIp: String, par: String): String =
        NovatekUrlBuilder.commandUrl(cameraIp, NovatekCommands.MOVIE_SIZE, par = par)

    fun photoSizeUrl(cameraIp: String, par: String): String =
        NovatekUrlBuilder.commandUrl(cameraIp, NovatekCommands.CAPTURE_SIZE, par = par)

    fun liveBitrateUrl(cameraIp: String, kbPerSec: String): String =
        NovatekUrlBuilder.commandUrl(cameraIp, NovatekCommands.LIVE_BITRATE, str = kbPerSec)

    fun movieBitrateUrl(cameraIp: String, kbPerSec: String): String =
        NovatekUrlBuilder.commandUrl(cameraIp, NovatekCommands.MOVIE_BITRATE_2013, str = kbPerSec)

    fun usesStringParam(cmd: Int): Boolean =
        cmd == NovatekCommands.LIVE_BITRATE || cmd == NovatekCommands.MOVIE_BITRATE_2013
}
