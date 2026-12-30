package nl.xiro.xplorerv.telemetry

/**
 * Conservatieve GPS/Home-veiligheidscheck voor de D-indicator.
 *
 * b[23] is nog niet buiten geverifieerd als satelliet- of fix-enum. Tot die tijd
 * geldt een voorzichtige drempel: alleen b[23] >= 5, eindige verse GPS+Home,
 * en geen grote sprong of indoor-drift telt als veilig.
 */
object GpsFixSafety {
    const val MIN_B23 = 5
    const val MAX_SPEED_MPS = 15.0
    const val MAX_JUMP_M = 20.0
    const val MAX_SPREAD_M = 25.0
    const val STATIONARY_MPS = 2.5
    const val WINDOW_MS = 20_000L
    const val MAX_SAMPLES = 64

    const val NOTE =
        "Groene duim: drone-GPS én Home geldig, eindig en vers, b[23]≥5, recente sprong ≤15 m/s. " +
            "Rood kruis: b[23]<5, ontbrekende/stale/NaN GPS of Home, sprong >20 m, of indoor-drift >25 m. " +
            "De b[23]-drempel is voorzichtig en voorlopig tot een buitentest."

    const val NOTE_EN =
        "Green thumb: drone GPS and Home valid, finite and fresh, b[23]≥5, recent jump ≤15 m/s. " +
            "Red cross: b[23]<5, missing/stale/NaN GPS or Home, jump >20 m, or indoor drift >25 m. " +
            "The b[23] threshold is conservative and tentative until an outdoor test."

    fun note(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String =
        if (dutch) NOTE else NOTE_EN

    fun instantOk(live: Udp6800LiveSnapshot?): Boolean {
        if (live == null || !live.listening || live.stale) return false
        val frame = live.lastFrame ?: return false
        return instantOk(frame)
    }

    fun instantOk(frame: DecodedFlightState): Boolean {
        if (frame.unconfirmed.b23 < MIN_B23) return false
        if (!frame.latitude.isFinite() || !frame.longitude.isFinite()) return false
        if (!XiroTelemetryDecoder.saneAircraft(frame.latitude, frame.longitude)) return false
        val homeLat = frame.homeLatitude ?: return false
        val homeLon = frame.homeLongitude ?: return false
        if (!homeLat.isFinite() || !homeLon.isFinite()) return false
        if (!XiroTelemetryDecoder.saneHome(homeLat, homeLon)) return false
        return true
    }
}

data class GpsFixSample(
    val lat: Double,
    val lon: Double,
    val homeLat: Double,
    val homeLon: Double,
    val atMs: Long,
    val key: String,
)

class GpsFixSafetyTracker {
    private val samples = ArrayDeque<GpsFixSample>()
    private var lastKey: String? = null
    private var lastSafe: Boolean = false

    @Synchronized
    fun evaluate(live: Udp6800LiveSnapshot?, nowMs: Long = nl.xiro.xplorerv.time.Clocks.elapsedRealtime()): Boolean {
        if (!GpsFixSafety.instantOk(live)) {
            samples.clear()
            lastKey = null
            lastSafe = false
            return false
        }
        val frame = live?.lastFrame ?: return false
        val homeLat = frame.homeLatitude ?: return false
        val homeLon = frame.homeLongitude ?: return false
        val atMs = nowMs - (live.ageMs ?: 0L).coerceAtLeast(0L)
        val key = sampleKey(live, frame)
        if (key == lastKey) return lastSafe
        val sample = GpsFixSample(
            lat = frame.latitude.toDouble(),
            lon = frame.longitude.toDouble(),
            homeLat = homeLat.toDouble(),
            homeLon = homeLon.toDouble(),
            atMs = atMs,
            key = key,
        )
        val previous = samples.lastOrNull()
        if (previous != null) {
            val dtSec = ((sample.atMs - previous.atMs).coerceAtLeast(1L)) / 1000.0
            val gpsJump = XiroTelemetryDecoder.haversineMeters(previous.lat, previous.lon, sample.lat, sample.lon)
            val homeJump = XiroTelemetryDecoder.haversineMeters(
                previous.homeLat,
                previous.homeLon,
                sample.homeLat,
                sample.homeLon,
            )
            val jump = maxOf(gpsJump, homeJump)
            val speed = jump / dtSec
            if (jump > GpsFixSafety.MAX_JUMP_M || speed > GpsFixSafety.MAX_SPEED_MPS) {
                remember(sample, nowMs)
                lastSafe = false
                return false
            }
        }
        remember(sample, nowMs)
        lastSafe = !stationaryDrift()
        return lastSafe
    }

    @Synchronized
    fun lastSafe(): Boolean = lastSafe

    @Synchronized
    fun reset() {
        samples.clear()
        lastKey = null
        lastSafe = false
    }

    private fun remember(sample: GpsFixSample, nowMs: Long) {
        samples.addLast(sample)
        lastKey = sample.key
        while (samples.size > GpsFixSafety.MAX_SAMPLES) samples.removeFirst()
        while (samples.isNotEmpty() && nowMs - samples.first().atMs > GpsFixSafety.WINDOW_MS) {
            samples.removeFirst()
        }
    }

    private fun stationaryDrift(): Boolean {
        if (samples.size < 4) return false
        val list = samples.toList()
        var maxSpeed = 0.0
        for (i in 1 until list.size) {
            val dtSec = ((list[i].atMs - list[i - 1].atMs).coerceAtLeast(1L)) / 1000.0
            val jump = XiroTelemetryDecoder.haversineMeters(
                list[i - 1].lat,
                list[i - 1].lon,
                list[i].lat,
                list[i].lon,
            )
            maxSpeed = maxOf(maxSpeed, jump / dtSec)
        }
        if (maxSpeed > GpsFixSafety.STATIONARY_MPS) return false
        var spread = 0.0
        for (i in list.indices) {
            for (j in i + 1 until list.size) {
                spread = maxOf(
                    spread,
                    XiroTelemetryDecoder.haversineMeters(list[i].lat, list[i].lon, list[j].lat, list[j].lon),
                )
            }
        }
        return spread > GpsFixSafety.MAX_SPREAD_M
    }

    private fun sampleKey(live: Udp6800LiveSnapshot, frame: DecodedFlightState): String {
        if (live.lastHex.isNotBlank()) return "${live.validPackets}|${live.lastHex}"
        return listOf(
            live.validPackets,
            frame.utc.isoUtc(),
            frame.latitude,
            frame.longitude,
            frame.homeLatitude,
            frame.homeLongitude,
            frame.unconfirmed.b23,
        ).joinToString("|")
    }
}
