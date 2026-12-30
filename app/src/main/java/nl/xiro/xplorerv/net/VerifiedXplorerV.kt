package nl.xiro.xplorerv.net

/**
 * Feiten uit de echte Xplorer V-diagnose van 2026-12-25.
 * Geen vluchtprotocol-offsets, alleen camera/FC-eindpunten die de log bevestigde.
 */
object VerifiedXplorerV {
    const val FIRMWARE = "UG3300_C_FW_4.9.1_150827_H"
    const val CAMERA_IP = "192.168.1.254"
    const val FLIGHT_CONTROLLER_IP = "192.168.2.254"
    const val FOUR_K_REPEATER_IP = "192.168.1.3"

    val SUPPORTED_COMMANDS: List<Int> = listOf(
        1001, 1002, 1003, 2016, 2017, 2018, 2001, 2002, 2003, 2004, 2005,
        2030, 2031, 2032, 2033, 2034, 2035, 2036, 3080, 3081, 1020,
        2006, 2007, 2008, 2009, 2010, 2011, 2012, 2013, 2014, 2015,
        3001, 3002, 3003, 3004, 3005, 3006, 3007, 3008, 3009, 3010, 3011,
        3012, 3013, 3014, 3015, 3016, 3017, 3018, 3019,
        3021, 3022, 3023, 3024, 3025, 3026, 3028,
        4001, 4002, 4003, 4004,
    )

    val CONFIRMED_TCP_PORTS: List<Int> = listOf(6666, 6662, 6660)

    fun writeControlEnabled(cmd: Int, supported: Set<Int>?): Boolean {
        if (cmd == NovatekCommands.IMAGE_FLIP || cmd == NovatekCommands.MOVIE_BITRATE) {
            return supported != null && cmd in supported
        }
        if (supported != null && cmd !in supported) return false
        return true
    }
}
