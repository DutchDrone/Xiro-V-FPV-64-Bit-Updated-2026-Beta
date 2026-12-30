package nl.xiro.xplorerv.telemetry

/**
 * Horizontal GPS ground speed from consecutive verified UDP :6800 lat/lon (b[3..10]).
 * No dedicated FC speed offset is confirmed. Speed leaks no coordinates.
 */
class GpsSpeedCalculator(
    private val emaAlpha: Double = 0.35,
    private val maxSpeedMps: Double = 25.0,
    private val minDtMs: Long = 150L,
    private val staleMs: Long = 2_000L,
) {
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastAtMs: Long? = null
    private var lastKey: String? = null
    private var emaMps: Double? = null
    private var lastLabel: String = UNKNOWN

    fun reset() {
        lastLat = null
        lastLon = null
        lastAtMs = null
        lastKey = null
        emaMps = null
        lastLabel = UNKNOWN
    }

    fun update(live: Udp6800LiveSnapshot?, nowMs: Long = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()): String {
        if (!usable(live)) {
            reset()
            return UNKNOWN
        }
        val snapshot = live!!
        val frame = snapshot.lastFrame!!
        val atMs = nowMs - (snapshot.ageMs ?: 0L).coerceAtLeast(0L)
        val key = sampleKey(snapshot, frame)
        if (key == lastKey) return lastLabel
        val lat = frame.latitude.toDouble()
        val lon = frame.longitude.toDouble()
        val previousLat = lastLat
        val previousLon = lastLon
        val previousAt = lastAtMs
        lastLat = lat
        lastLon = lon
        lastAtMs = atMs
        lastKey = key
        if (previousLat == null || previousLon == null || previousAt == null) {
            lastLabel = UNKNOWN
            return lastLabel
        }
        val dtMs = atMs - previousAt
        if (dtMs < minDtMs) {
            return lastLabel
        }
        if (dtMs > staleMs) {
            emaMps = null
            lastLabel = UNKNOWN
            return lastLabel
        }
        val meters = XiroTelemetryDecoder.haversineMeters(previousLat, previousLon, lat, lon)
        val mps = meters / (dtMs / 1000.0)
        if (!mps.isFinite() || mps > maxSpeedMps) {
            return lastLabel
        }
        val smoothed = emaMps?.let { it + emaAlpha * (mps - it) } ?: mps
        emaMps = smoothed
        lastLabel = formatKmh(smoothed * 3.6)
        return lastLabel
    }

    fun lastSpeedKmh(): Double? = emaMps?.times(3.6)

    companion object {
        const val UNKNOWN = "—"

        fun formatKmh(kmh: Double): String {
            if (!kmh.isFinite() || kmh < 0.0) return UNKNOWN
            val rounded = if (kmh < 0.15) 0.0 else kmh
            return String.format(java.util.Locale.US, "%.1f km/h", rounded)
        }

        private fun sampleKey(live: Udp6800LiveSnapshot, frame: DecodedFlightState): String {
            if (live.lastHex.isNotBlank()) return "${live.validPackets}|${live.lastHex}"
            return listOf(live.validPackets, frame.latitude, frame.longitude, frame.unconfirmed.b23).joinToString("|")
        }

        fun usable(live: Udp6800LiveSnapshot?): Boolean {
            if (live == null || !live.listening || live.stale) return false
            val age = live.ageMs
            if (age != null && age > 2_000L) return false
            val frame = live.lastFrame ?: return false
            if (frame.unconfirmed.b23 == 0) return false
            if (!frame.latitude.isFinite() || !frame.longitude.isFinite()) return false
            if (!XiroTelemetryDecoder.saneAircraft(frame.latitude, frame.longitude)) return false
            return GpsFixSafety.instantOk(frame)
        }
    }
}
