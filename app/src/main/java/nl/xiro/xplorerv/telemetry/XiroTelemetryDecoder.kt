package nl.xiro.xplorerv.telemetry

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class UtcStamp(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
) {
    fun isoUtc(): String = "%04d-%02d-%02d %02d:%02d:%02d UTC".format(year, month, day, hour, minute, second)
}

data class UnconfirmedUdp6800Fields(
    val b23: Int,
    val b31to38: List<Int>,
    val b41to42: Int,
    val b49to50: Int,
    val b52: Int,
    val b54: Int,
    val b56: Int,
    val b57to62: List<Int>,
    val b69: Int,
    val b69to70: Int,
    val b71to72: Int,
    val b74: Int,
    val b79: Int,
    val b82: Int,
    val b83: Int,
    val b83to84: Int,
    val b92: Int,
    val b93to94: Int,
    val b95to96: List<Int>,
    val muxIndex: Int,
    val muxFloatA: Float,
    val muxFloatB: Float,
)

data class DecodedFlightState(
    val latitude: Float,
    val longitude: Float,
    val muxFloatA: Float,
    val muxFloatB: Float,
    val headingRad: Float,
    val headingDegRaw: Double,
    val headingDeg: Double,
    val headingCardinal: String,
    val headingDeltaDeg: Double,
    val utc: UtcStamp,
    val muxIndex: Int,
    val homeLatitude: Float?,
    val homeLongitude: Float?,
    val homeUpdated: Boolean,
    val distanceToHomeMeters: Double?,
    val rcInput: List<Int>,
    val rcOutput: List<Int>,
    val switchA: Int,
    val switchB: Int,
    val candidateBatteryPct: Int?,
    val candidateB69: Int,
    val candidateB69to70: Int,
    val b83: Int,
    val b83to84: Int,
    val unconfirmed: UnconfirmedUdp6800Fields,
)

sealed class DecodeResult {
    data class Ok(val frame: DecodedFlightState) : DecodeResult()
    data class Rejected(val reason: String) : DecodeResult()
}

/**
 * Passieve decoder voor geverifieerde UDP :6800 flight-state frames.
 * Alleen velden uit de live captures van 2026-12-25 worden als bevestigd behandeld.
 * b[54] en b[83..84] zijn geen vast paar. b[52] blijft ~%. b[69..70] is een u16-kandidaat, geen bevestigde volt.
 */
object XiroTelemetryDecoder {
    const val FRAME_LEN = 98
    const val HEADER_SYNC = 0x0A
    const val HEADER_LEN = 0x62
    const val HEADER_MSG = 0x01

    fun checksum(data: ByteArray): Int {
        var sum = 0
        for (i in 0 until data.size - 1) sum = (sum + (data[i].toInt() and 0xFF)) and 0xFF
        return sum
    }

    fun decode(data: ByteArray, previousHomeLat: Float? = null, previousHomeLon: Float? = null): DecodeResult {
        if (data.size != FRAME_LEN) {
            return DecodeResult.Rejected("lengte ${data.size}, verwacht $FRAME_LEN")
        }
        if ((data[0].toInt() and 0xFF) != HEADER_SYNC ||
            (data[1].toInt() and 0xFF) != HEADER_LEN ||
            (data[2].toInt() and 0xFF) != HEADER_MSG
        ) {
            return DecodeResult.Rejected(
                "header %02x %02x %02x, verwacht 0a 62 01".format(
                    data[0].toInt() and 0xFF,
                    data[1].toInt() and 0xFF,
                    data[2].toInt() and 0xFF,
                ),
            )
        }
        val expected = checksum(data)
        val actual = data[97].toInt() and 0xFF
        if (expected != actual) {
            return DecodeResult.Rejected("checksum $actual, verwacht $expected")
        }

        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val latitude = buf.getFloat(3)
        val longitude = buf.getFloat(7)
        val muxA = buf.getFloat(11)
        val muxB = buf.getFloat(15)
        val headingRad = buf.getFloat(19)
        val headingCenti = buf.getShort(86).toInt()
        val headingDegRaw = headingCenti / 100.0
        val headingDeg = normalizeHeading(headingDegRaw)
        val headingFromRad = normalizeHeading(Math.toDegrees(headingRad.toDouble()))
        val utc = UtcStamp(
            year = 2000 + (data[24].toInt() and 0xFF),
            month = data[25].toInt() and 0xFF,
            day = data[26].toInt() and 0xFF,
            hour = data[27].toInt() and 0xFF,
            minute = data[28].toInt() and 0xFF,
            second = data[29].toInt() and 0xFF,
        )
        val muxIndex = data[43].toInt() and 0xFF
        val homeSlot = utc.second % 3 == 1 || utc.second % 3 == 2
        val candidateLat = muxB
        val candidateLon = muxA
        val homeOk = homeSlot && saneHome(candidateLat, candidateLon)
        val homeLat = if (homeOk) candidateLat else previousHomeLat
        val homeLon = if (homeOk) candidateLon else previousHomeLon
        val distance = if (saneAircraft(latitude, longitude) && homeLat != null && homeLon != null && saneHome(homeLat, homeLon)) {
            haversineMeters(latitude.toDouble(), longitude.toDouble(), homeLat.toDouble(), homeLon.toDouble())
        } else {
            null
        }
        val rcInput = (31..34).map { (data[it].toInt() and 0xFF) * 10 }
        val rcOutput = (35..37).map { (data[it].toInt() and 0xFF) * 10 }
        val switchA = data[54].toInt() and 0xFF
        val switchB = buf.getShort(83).toInt()
        val batteryRaw = data[52].toInt() and 0xFF
        val remainRaw = data[69].toInt() and 0xFF
        val remainU16 = buf.getShort(69).toInt() and 0xFFFF
        val stickActivity = data[92].toInt()
        val unconfirmed = UnconfirmedUdp6800Fields(
            b23 = data[23].toInt() and 0xFF,
            b31to38 = (31..38).map { data[it].toInt() and 0xFF },
            b41to42 = buf.getShort(41).toInt(),
            b49to50 = buf.getShort(49).toInt(),
            b52 = batteryRaw,
            b54 = switchA,
            b56 = data[56].toInt() and 0xFF,
            b57to62 = listOf(buf.getShort(57).toInt(), buf.getShort(59).toInt(), buf.getShort(61).toInt()),
            b69 = remainRaw,
            b69to70 = remainU16,
            b71to72 = buf.getShort(71).toInt() and 0xFFFF,
            b74 = data[74].toInt() and 0xFF,
            b79 = data[79].toInt() and 0xFF,
            b82 = data[82].toInt(),
            b83 = data[83].toInt() and 0xFF,
            b83to84 = switchB,
            b92 = stickActivity,
            b93to94 = buf.getShort(93).toInt(),
            b95to96 = listOf(data[95].toInt() and 0xFF, data[96].toInt() and 0xFF),
            muxIndex = muxIndex,
            muxFloatA = muxA,
            muxFloatB = muxB,
        )
        return DecodeResult.Ok(
            DecodedFlightState(
                latitude = latitude,
                longitude = longitude,
                muxFloatA = muxA,
                muxFloatB = muxB,
                headingRad = headingRad,
                headingDegRaw = headingDegRaw,
                headingDeg = headingDeg,
                headingCardinal = cardinal(headingDeg),
                headingDeltaDeg = headingDelta(headingDeg, headingFromRad),
                utc = utc,
                muxIndex = muxIndex,
                homeLatitude = homeLat,
                homeLongitude = homeLon,
                homeUpdated = homeOk,
                distanceToHomeMeters = distance,
                rcInput = rcInput,
                rcOutput = rcOutput,
                switchA = switchA,
                switchB = switchB,
                candidateBatteryPct = batteryRaw.takeIf { it in 0..100 },
                candidateB69 = remainRaw,
                candidateB69to70 = remainU16,
                b83 = data[83].toInt() and 0xFF,
                b83to84 = switchB,
                unconfirmed = unconfirmed,
            ),
        )
    }

    fun normalizeHeading(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    fun cardinal(deg: Double): String {
        val dirs = listOf("N", "NO", "O", "ZO", "Z", "ZW", "W", "NW")
        if (!deg.isFinite()) return "—"
        val idx = (((normalizeHeading(deg) + 22.5) / 45.0).toInt()).mod(8)
        return dirs[idx]
    }

    fun headingDelta(a: Double, b: Double): Double {
        val d = abs(normalizeHeading(a) - normalizeHeading(b))
        return min(d, 360.0 - d)
    }

    fun saneHome(lat: Float, lon: Float): Boolean {
        if (!lat.isFinite() || !lon.isFinite()) return false
        if (abs(lat) !in 0.001f..90.0f) return false
        if (abs(lon) !in 0.001f..180.0f) return false
        if (lat == 1.0f || lon == 1.0f) return false
        if (lat == -83.5f || lon == -83.5f) return false
        return true
    }

    fun saneAircraft(lat: Float, lon: Float): Boolean {
        if (!lat.isFinite() || !lon.isFinite()) return false
        return abs(lat) in 0.001f..90.0f && abs(lon) in 0.001f..180.0f
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dLam = Math.toRadians(lon2 - lon1)
        val y = sin(dLam) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dLam)
        return normalizeHeading(Math.toDegrees(atan2(y, x)))
    }

    fun homeRelativeBearingDeg(frame: DecodedFlightState?): Double? {
        if (frame == null) return null
        val homeLat = frame.homeLatitude ?: return null
        val homeLon = frame.homeLongitude ?: return null
        if (!saneAircraft(frame.latitude, frame.longitude) || !saneHome(homeLat, homeLon)) return null
        if (!frame.headingDeg.isFinite()) return null
        val distance = frame.distanceToHomeMeters ?: return null
        if (distance < 1.0) return null
        val bearing = bearingDegrees(
            frame.latitude.toDouble(),
            frame.longitude.toDouble(),
            homeLat.toDouble(),
            homeLon.toDouble(),
        )
        val relative = normalizeHeading(bearing - frame.headingDeg)
        return relative.takeIf { it.isFinite() }
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLam = Math.toRadians(lon2 - lon1)
        val a = sin(dPhi / 2) * sin(dPhi / 2) + cos(p1) * cos(p2) * sin(dLam / 2) * sin(dLam / 2)
        return 2 * r * asin(min(1.0, sqrt(a)))
    }

    fun headingLabel(frame: DecodedFlightState?): String {
        if (frame == null) return "—"
        if (!frame.headingDeg.isFinite()) return "—"
        return "${kotlin.math.round(frame.headingDeg).toInt()}° ${frame.headingCardinal}"
    }

    fun formatCoord(value: Float?, privacy: Boolean): String {
        if (value == null || !value.isFinite()) return "—"
        if (privacy) return maskCoord(value)
        return String.format(java.util.Locale.US, "%.5f", value)
    }

    fun maskCoord(value: Float): String {
        return if (value < 0f) "-••.•••" else "••.•••"
    }

    fun maskedLocationLabel(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String =
        if (dutch) "Verborgen" else "Hidden"

    fun switchLabel(frame: DecodedFlightState?): String {
        if (frame == null) return "—"
        return "M${frame.switchA}"
    }

    fun candidateBatteryLabel(frame: DecodedFlightState?): String {
        val pct = frame?.candidateBatteryPct ?: return "—"
        return "~$pct%"
    }

    fun candidateRemainLabel(frame: DecodedFlightState?): String {
        if (frame == null) return "—"
        val raw = frame.candidateB69to70
        val volts = raw / 200.0
        val voltsText = String.format(java.util.Locale.forLanguageTag("nl-NL"), "%.2f", volts)
        return "b[69..70]: $raw (~$voltsText V?)"
    }

    fun formatMuxFloat(value: Float): String {
        if (!value.isFinite()) return "—"
        return value.toString()
    }

    fun candidateB83Label(frame: DecodedFlightState?): String {
        if (frame == null) return "—"
        return "b[83..84]: ${frame.b83to84}"
    }
}
