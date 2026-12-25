package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiLanguage

object NovatekCommands {
    const val TAKE_PHOTO = 1001
    const val CAPTURE_SIZE = 1002
    const val FREE_PIC_NUM = 1003
    const val START_MOVIE = 2001
    const val MOVIE_SIZE = 2002
    const val MOVIE_MAX_RECORD_TIME = 2009
    const val MOVIE_HDR = 2004
    const val MOVIE_EV = 2005
    const val LIVE_SIZE = 2010
    const val MOVIE_BITRATE_2013 = 2013
    const val LIVE_BITRATE = 2014
    const val LIVE_START = 2015
    const val RECORDING_TIME = 2016
    const val PHOTO_IN_MOVIE = 2017
    const val IMAGE_FLIP = 2023
    const val MOVIE_BITRATE = 2025
    const val ISO = 2030
    const val DIGITAL_ZOOM = 2031
    const val WHITE_BALANCE = 2032
    const val SHARPNESS = 2033
    const val METERING = 2034
    const val BURST = 2035
    const val PHOTO_FORMAT = 1020
    const val ANTI_FLICKER = 3080
    const val MODE_CHANGE = 3001
    const val QUERY_COMMANDS = 3002
    const val SET_DATE = 3005
    const val SET_TIME = 3006
    const val VERSION = 3012
    const val FORMAT_SD = 3010
    const val CURRENT_STATUS = 3014
    const val ALL_FILES = 3015
    const val HEARTBEAT = 3016
    const val DISK_FREE = 3017
    const val CAMERA_BATTERY = 3019
    const val THUMBNAIL = 4001
    const val SCREENNAIL = 4002
    const val DELETE_ONE = 4003
    const val NOVATEK_FORMAT_SD_PAR = 1

    val catalog: List<Pair<Int, String>> = listOf(
        TAKE_PHOTO to "Foto maken",
        CAPTURE_SIZE to "Fotoresolutie",
        FREE_PIC_NUM to "Resterende foto's",
        START_MOVIE to "Video-opname",
        MOVIE_SIZE to "Videoresolutie",
        MOVIE_MAX_RECORD_TIME to "Max. opnametijd (2009)",
        MOVIE_HDR to "HDR/WDR",
        MOVIE_EV to "Belichting/EV",
        LIVE_SIZE to "Streamresolutie",
        MOVIE_BITRATE_2013 to "Opname-bitrate (str, KB/s)",
        LIVE_BITRATE to "Stream-bitrate (str, KB/s)",
        LIVE_START to "Live view",
        RECORDING_TIME to "Opnametijd",
        PHOTO_IN_MOVIE to "Foto tijdens opname (2017)",
        DIGITAL_ZOOM to "Digitale zoom (2031)",
        ISO to "ISO (2030)",
        WHITE_BALANCE to "Witbalans (2032)",
        SHARPNESS to "Scherpte (2033)",
        METERING to "Lichtmeting (2034)",
        BURST to "Burst (2035)",
        PHOTO_FORMAT to "Fotoformaat (1020)",
        ANTI_FLICKER to "Anti-flicker (3080)",
        IMAGE_FLIP to "Beeld spiegelen/kantelen",
        MOVIE_BITRATE to "Bitrate cmd=2025 (niet in cmd=3002)",
        MODE_CHANGE to "Modus wisselen",
        QUERY_COMMANDS to "Ondersteunde commando's",
        SET_DATE to "Datum zetten",
        SET_TIME to "Tijd zetten",
        VERSION to "Firmwareversie",
        FORMAT_SD to "SD-kaart formatteren",
        CURRENT_STATUS to "Huidige status",
        ALL_FILES to "Bestandenlijst",
        HEARTBEAT to "Heartbeat",
        DISK_FREE to "Vrije SD-ruimte",
        CAMERA_BATTERY to "Novatek-accuregister",
        THUMBNAIL to "Thumbnail",
        SCREENNAIL to "Screennail",
        DELETE_ONE to "Bestand wissen",
    )

    fun label(cmd: Int, dutch: Boolean = UiLanguage.dutch): String {
        if (dutch) return catalog.firstOrNull { it.first == cmd }?.second ?: "Onbekend commando"
        return englishLabel(cmd)
    }

    private fun englishLabel(cmd: Int): String = when (cmd) {
        TAKE_PHOTO -> "Take photo"
        CAPTURE_SIZE -> "Photo resolution"
        FREE_PIC_NUM -> "Remaining photos"
        START_MOVIE -> "Video recording"
        MOVIE_SIZE -> "Video resolution"
        MOVIE_MAX_RECORD_TIME -> "Max recording time (2009)"
        MOVIE_HDR -> "HDR/WDR"
        MOVIE_EV -> "Exposure/EV"
        LIVE_SIZE -> "Stream resolution"
        MOVIE_BITRATE_2013 -> "Recording bitrate (str, KB/s)"
        LIVE_BITRATE -> "Stream bitrate (str, KB/s)"
        LIVE_START -> "Live view"
        RECORDING_TIME -> "Recording time"
        PHOTO_IN_MOVIE -> "Photo during recording (2017)"
        DIGITAL_ZOOM -> "Digital zoom (2031)"
        ISO -> "ISO (2030)"
        WHITE_BALANCE -> "White balance (2032)"
        SHARPNESS -> "Sharpness (2033)"
        METERING -> "Metering (2034)"
        BURST -> "Burst (2035)"
        PHOTO_FORMAT -> "Photo format (1020)"
        ANTI_FLICKER -> "Anti-flicker (3080)"
        IMAGE_FLIP -> "Mirror/flip image"
        MOVIE_BITRATE -> "Bitrate cmd=2025 (not in cmd=3002)"
        MODE_CHANGE -> "Switch mode"
        QUERY_COMMANDS -> "Supported commands"
        SET_DATE -> "Set date"
        SET_TIME -> "Set time"
        VERSION -> "Firmware version"
        FORMAT_SD -> "Format SD card"
        CURRENT_STATUS -> "Current status"
        ALL_FILES -> "File list"
        HEARTBEAT -> "Heartbeat"
        DISK_FREE -> "Free SD space"
        CAMERA_BATTERY -> "Novatek battery register"
        THUMBNAIL -> "Thumbnail"
        SCREENNAIL -> "Screennail"
        DELETE_ONE -> "Delete file"
        else -> "Unknown command"
    }
}
