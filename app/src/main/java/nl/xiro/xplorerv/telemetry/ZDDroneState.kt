package nl.xiro.xplorerv.telemetry

/**
 * Velden uit ZDDroneState in de originele APK. Waarden blijven null tot
 * protocol-offsets bevestigd zijn. De UI toont dan overal "—".
 */
data class GpsFix(
    val latitude: Double? = null,
    val longitude: Double? = null,
)

data class ZDDroneState(
    val currentLocation: GpsFix = GpsFix(),
    val startingPosition: GpsFix = GpsFix(),
    val targetLocation: GpsFix = GpsFix(),
    val gpsQuality: Int? = null,
    val searchStarNum: Int? = null,
    val gpsVelX: Int? = null,
    val gpsVelY: Int? = null,
    val barometricAltitude: Int? = null,
    val targetHeight: Int? = null,
    val distance: Int? = null,
    val headingAngle: Float? = null,
    val pitchAngle: Int? = null,
    val rollAngle: Int? = null,
    val xSpeed: Int? = null,
    val ySpeed: Int? = null,
    val dSpeed: Int? = null,
    val nextAcceleration: Int? = null,
    val backAcceleration: Int? = null,
    val rightAcceleration: Int? = null,
    val downAcceleration: Int? = null,
    val power: Int? = null,
    val voltage: Double? = null,
    val temperature: Int? = null,
    val ptzState: Int? = null,
    val ptzRadius: Int? = null,
    val flightGear: Int? = null,
    val currentControlState: Int? = null,
    val remoteControlAlarm: Int? = null,
    val motorLocked: Boolean? = null,
    val shake: Int? = null,
    val shock: Int? = null,
    val startTime: Int? = null,
    val takeoffTime: Int? = null,
    val totalFlightTime: Int? = null,
    val taskNum: Int? = null,
    val uploadRouteNum: Int? = null,
    val version: Int? = null,
    val offsetsConfirmed: Boolean = false,
) {
    fun displayRows(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): List<Pair<String, String>> {
        fun l(nl: String, en: String) = if (dutch) nl else en
        return listOf(
            l("Huidige GPS lat", "Current GPS lat") to show(currentLocation.latitude),
            l("Huidige GPS lon", "Current GPS lon") to show(currentLocation.longitude),
            l("Start GPS lat", "Start GPS lat") to show(startingPosition.latitude),
            l("Start GPS lon", "Start GPS lon") to show(startingPosition.longitude),
            l("Doel GPS lat", "Target GPS lat") to show(targetLocation.latitude),
            l("Doel GPS lon", "Target GPS lon") to show(targetLocation.longitude),
            l("GPS-kwaliteit", "GPS quality") to show(gpsQuality),
            l("Satellieten", "Satellites") to show(searchStarNum),
            l("GPS-snelheid X", "GPS speed X") to show(gpsVelX),
            l("GPS-snelheid Y", "GPS speed Y") to show(gpsVelY),
            l("Barometrische hoogte boven grond", "Barometric height above ground") to show(barometricAltitude),
            l("Doelhoogte", "Target height") to show(targetHeight),
            l("Afstand tot vliegpunt", "Distance to waypoint") to show(distance),
            l("Koers / heading", "Course / heading") to show(headingAngle),
            "Pitch" to show(pitchAngle),
            "Roll" to show(rollAngle),
            l("Gefilterde X-snelheid", "Filtered X speed") to show(xSpeed),
            l("Gefilterde Y-snelheid", "Filtered Y speed") to show(ySpeed),
            l("Gefilterde D-snelheid", "Filtered D speed") to show(dSpeed),
            l("Versnelling vooruit", "Forward acceleration") to show(nextAcceleration),
            l("Versnelling achteruit", "Backward acceleration") to show(backAcceleration),
            l("Versnelling rechts", "Right acceleration") to show(rightAcceleration),
            l("Versnelling omlaag", "Down acceleration") to show(downAcceleration),
            l("Acculading", "Battery charge") to show(power),
            l("Flightcontroller-spanning", "Flight controller voltage") to show(voltage),
            l("Temperatuur", "Temperature") to show(temperature),
            l("Gimbalstatus", "Gimbal status") to show(ptzState),
            l("Gimbal-cirkelradius", "Gimbal circle radius") to show(ptzRadius),
            l("Vliegstand / gear", "Flight gear") to show(flightGear),
            l("Huidige controlestatus", "Current control status") to show(currentControlState),
            l("Remote-alarm", "Remote alarm") to show(remoteControlAlarm),
            l("Motor-lock", "Motor lock") to show(motorLocked),
            l("Trilling shake", "Shake") to show(shake),
            l("Trilling shock", "Shock") to show(shock),
            l("Opstarttijd", "Startup time") to show(startTime),
            l("Opstijgtijd", "Takeoff time") to show(takeoffTime),
            l("Totale vliegtijd", "Total flight time") to show(totalFlightTime),
            l("Taaknummer", "Task number") to show(taskNum),
            l("Geüploade waypoints", "Uploaded waypoints") to show(uploadRouteNum),
            l("Versie", "Version") to show(version),
        )
    }

    companion object {
        const val UNKNOWN = "—"

        fun unconfirmed(): ZDDroneState = ZDDroneState()

        private fun show(value: Any?): String {
            // Zelfs als een ruwe waarde later binnenkomt, blijft de UI "—"
            // tot offsetsConfirmed waar is. Deze factory zet die vlag nooit.
            return UNKNOWN
        }
    }
}
