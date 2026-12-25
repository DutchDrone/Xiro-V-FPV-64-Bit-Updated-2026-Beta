package nl.xiro.xplorerv.gps

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class FlightLogEntry(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val maxSpeedKmh: Double?,
    val lowestBatteryPct: Int?,
    val peakAlert: String,
    val gpsLostCount: Int,
    val linkLostCount: Int,
    val batteryLowCount: Int,
    val cameraErrorCount: Int,
)

class FlightLogStore(private val file: File) {
    fun readAll(): List<FlightLogEntry> {
        if (!file.isFile || file.length() == 0L) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        FlightLogEntry(
                            startMs = obj.optLong("startMs"),
                            endMs = obj.optLong("endMs"),
                            durationMs = obj.optLong("durationMs"),
                            maxSpeedKmh = obj.optDouble("maxSpeedKmh").takeIf { obj.has("maxSpeedKmh") && !obj.isNull("maxSpeedKmh") },
                            lowestBatteryPct = obj.optInt("lowestBatteryPct").takeIf { obj.has("lowestBatteryPct") && !obj.isNull("lowestBatteryPct") },
                            peakAlert = obj.optString("peakAlert", "NORMAL"),
                            gpsLostCount = obj.optInt("gpsLostCount"),
                            linkLostCount = obj.optInt("linkLostCount"),
                            batteryLowCount = obj.optInt("batteryLowCount"),
                            cameraErrorCount = obj.optInt("cameraErrorCount"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun append(entry: FlightLogEntry) {
        val current = readAll().toMutableList()
        current.add(0, entry)
        val trimmed = current.take(40)
        val array = JSONArray()
        trimmed.forEach { item ->
            array.put(
                JSONObject()
                    .put("startMs", item.startMs)
                    .put("endMs", item.endMs)
                    .put("durationMs", item.durationMs)
                    .put("maxSpeedKmh", item.maxSpeedKmh ?: JSONObject.NULL)
                    .put("lowestBatteryPct", item.lowestBatteryPct ?: JSONObject.NULL)
                    .put("peakAlert", item.peakAlert)
                    .put("gpsLostCount", item.gpsLostCount)
                    .put("linkLostCount", item.linkLostCount)
                    .put("batteryLowCount", item.batteryLowCount)
                    .put("cameraErrorCount", item.cameraErrorCount),
            )
        }
        file.parentFile?.mkdirs()
        file.writeText(array.toString())
    }

    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }

    companion object {
        const val FILE_NAME = "flight_log.json"
        const val MIN_DURATION_MS = 20_000L

        fun create(context: Context): FlightLogStore = FlightLogStore(File(context.filesDir, FILE_NAME))
    }
}

class FlightSessionTracker(
    private val minDurationMs: Long = FlightLogStore.MIN_DURATION_MS,
) {
    private var startMs: Long? = null
    private var lastLiveMs: Long = 0L
    private var maxSpeedKmh: Double? = null
    private var lowestBattery: Int? = null
    private var peakAlert: String = "NORMAL"
    private var gpsLost = 0
    private var linkLost = 0
    private var batteryLow = 0
    private var cameraError = 0
    private var gpsWasOk = false
    private var linkWasOk = false
    private var batteryWasOk = true

    fun onTick(
        nowMs: Long,
        live: Boolean,
        speedKmh: Double?,
        batteryPct: Int?,
        gpsOk: Boolean,
        linkOk: Boolean,
        cameraErrorNow: Boolean,
        peak: String,
    ): FlightLogEntry? {
        if (live) {
            if (startMs == null) startMs = nowMs
            lastLiveMs = nowMs
            if (speedKmh != null && speedKmh.isFinite()) {
                maxSpeedKmh = maxOf(maxSpeedKmh ?: speedKmh, speedKmh)
            }
            if (batteryPct != null && batteryPct in 0..100) {
                lowestBattery = minOf(lowestBattery ?: batteryPct, batteryPct)
                if (batteryPct <= 30 && batteryWasOk) batteryLow += 1
                batteryWasOk = batteryPct > 30
            }
            if (!gpsOk && gpsWasOk) gpsLost += 1
            gpsWasOk = gpsOk
            if (!linkOk && linkWasOk) linkLost += 1
            linkWasOk = linkOk
            if (cameraErrorNow) cameraError += 1
            peakAlert = worse(peakAlert, peak)
            return null
        }
        return finishIfNeeded(nowMs)
    }

    fun finishIfNeeded(nowMs: Long): FlightLogEntry? {
        val start = startMs ?: return null
        val end = lastLiveMs.takeIf { it > 0L } ?: nowMs
        val duration = (end - start).coerceAtLeast(0L)
        val entry = if (duration >= minDurationMs) {
            FlightLogEntry(
                startMs = start,
                endMs = end,
                durationMs = duration,
                maxSpeedKmh = maxSpeedKmh,
                lowestBatteryPct = lowestBattery,
                peakAlert = peakAlert,
                gpsLostCount = gpsLost,
                linkLostCount = linkLost,
                batteryLowCount = batteryLow,
                cameraErrorCount = cameraError,
            )
        } else {
            null
        }
        reset()
        return entry
    }

    private fun reset() {
        startMs = null
        lastLiveMs = 0L
        maxSpeedKmh = null
        lowestBattery = null
        peakAlert = "NORMAL"
        gpsLost = 0
        linkLost = 0
        batteryLow = 0
        cameraError = 0
        gpsWasOk = false
        linkWasOk = false
        batteryWasOk = true
    }

    private fun worse(current: String, next: String): String {
        val rank = mapOf("NORMAL" to 0, "WARNING" to 1, "CRITICAL" to 2)
        return if ((rank[next] ?: 0) > (rank[current] ?: 0)) next else current
    }
}
