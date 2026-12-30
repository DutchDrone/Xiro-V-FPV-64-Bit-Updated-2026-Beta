package nl.xiro.xplorerv.telemetry

/**
 * Geverifieerde framelengtes uit FlightConstants in de originele APK.
 * UDP :6800 flight-state frames zijn 98 bytes met header 0a 62 01 en sum8-checksum.
 * Overige ZDDroneState-offsets blijven onbevestigd.
 */
object FlightConstants {
    const val FLIGHT_STATE_DATA_LEN = 98
    const val FLIGHT_INFO_DATA_LEN = 21
    const val SERIAL_NUMBER_DATA_LEN = 25
    const val NAVI_ACK_DATA_LEN = 5
    const val REMOTE_CONTROL_ACK_DATA_LEN = 5
    const val PTZ_FPV_ACK_DATA_LEN = 5

    /** Hypothese uit DroneParamsDealUtils, niet bewezen. */
    const val HJ_HYPOTHESIS_OFFSET = 1
    const val HJ_HYPOTHESIS_SKIP = 99

    const val OFFSETS_UNCONFIRMED_NOTICE =
        "UDP 6800: heading, GPS, home, UTC, CH1..CH4 en OUT1..OUT3 zijn geverifieerd. b[54] wordt neutraal getoond. Accu ~% (b[52]) en b[69..70] (~V?) blijven kandidaat. b[83..84], b[74], b[82], b[92], hoogte, satellieten, pitch/roll en snelheid blijven — of debug."

    const val OFFSETS_UNCONFIRMED_NOTICE_EN =
        "UDP 6800: heading, GPS, home, UTC, CH1..CH4 and OUT1..OUT3 are verified. b[54] is shown neutrally. Battery ~% (b[52]) and b[69..70] (~V?) stay candidates. b[83..84], b[74], b[82], b[92], altitude, satellites, pitch/roll and speed stay — or debug."

    fun offsetsNotice(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String =
        if (dutch) OFFSETS_UNCONFIRMED_NOTICE else OFFSETS_UNCONFIRMED_NOTICE_EN

    val KNOWN_FRAME_LENGTHS = listOf(
        FLIGHT_STATE_DATA_LEN,
        FLIGHT_INFO_DATA_LEN,
        SERIAL_NUMBER_DATA_LEN,
        NAVI_ACK_DATA_LEN,
        HJ_HYPOTHESIS_SKIP,
    )
}
