package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy

object CameraCommandGuard {
    const val WIFI_SSID_WRITE = 3003
    const val WIFI_PASSWORD_WRITE = 3004

    fun forbiddenWifiCredential(cmd: Int): Boolean =
        cmd == WIFI_SSID_WRITE || cmd == WIFI_PASSWORD_WRITE

    fun wifiCredentialBlockedMessage(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        return UiCopy.t(
            "Wi-Fi-naam en wachtwoord van de camera worden nooit gewijzigd (cmd 3003/3004 geblokkeerd).",
            "Camera Wi-Fi name and password are never changed (commands 3003/3004 blocked).",
            dutch,
        )
    }

    val BLOCKED_WHILE_RECORDING_OR_TRANSITION: Set<Int> = setOf(
        NovatekCommands.TAKE_PHOTO,
        NovatekCommands.MOVIE_SIZE,
        NovatekCommands.MOVIE_HDR,
        NovatekCommands.MOVIE_EV,
        NovatekCommands.LIVE_SIZE,
        NovatekCommands.MOVIE_BITRATE_2013,
        NovatekCommands.LIVE_BITRATE,
        NovatekCommands.DIGITAL_ZOOM,
        NovatekCommands.MODE_CHANGE,
        NovatekCommands.FORMAT_SD,
        3011,
        NovatekCommands.SET_DATE,
        NovatekCommands.SET_TIME,
        NovatekCommands.CAPTURE_SIZE,
        NovatekCommands.ISO,
        NovatekCommands.WHITE_BALANCE,
        NovatekCommands.SHARPNESS,
        NovatekCommands.METERING,
        NovatekCommands.BURST,
        NovatekCommands.PHOTO_FORMAT,
        NovatekCommands.ANTI_FLICKER,
        NovatekCommands.MOVIE_BITRATE,
    )

    fun blocked(
        cmd: Int,
        recording: Boolean,
        transitioning: Boolean,
    ): Boolean {
        if (!recording && !transitioning) return false
        if (cmd == NovatekCommands.START_MOVIE) return transitioning
        if (cmd == NovatekCommands.PHOTO_IN_MOVIE) return transitioning
        return cmd in BLOCKED_WHILE_RECORDING_OR_TRANSITION
    }

    fun blockedMessage(cmd: Int, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        return UiCopy.t(
            "cmd=$cmd is geblokkeerd tijdens opname of opname-wissel. Stop eerst de opname.",
            "cmd=$cmd is blocked while recording or switching record state. Stop recording first.",
            dutch,
        )
    }

    fun photoDuringRecordUnsupported(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        return UiCopy.t(
            "Foto tijdens opname kan niet: camera meldt cmd=2017 niet. cmd=1001 wordt tijdens opname niet verstuurd.",
            "Photo during recording is unavailable: the camera does not list cmd=2017. cmd=1001 is not sent while recording.",
            dutch,
        )
    }
}
