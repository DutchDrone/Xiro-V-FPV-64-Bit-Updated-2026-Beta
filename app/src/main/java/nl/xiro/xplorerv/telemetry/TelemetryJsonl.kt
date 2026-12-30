package nl.xiro.xplorerv.telemetry

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

data class TelemetryPacket(
    val ts: String,
    val t: Double,
    val proto: String,
    val endpoint: String,
    val dir: String,
    val src: String,
    val sport: Int,
    val dst: String,
    val dport: Int,
    val data: ByteArray,
) {
    val hex: String get() = data.joinToString("") { "%02x".format(it) }
    val length: Int get() = data.size
}

object TelemetryJsonl {
    fun packetLine(packet: TelemetryPacket): String {
        return buildString {
            append('{')
            appendJson("ts", packet.ts)
            append(',')
            append("\"t\":").append(packet.t)
            append(',')
            appendJson("proto", packet.proto)
            append(',')
            appendJson("endpoint", packet.endpoint)
            append(',')
            appendJson("dir", packet.dir)
            append(',')
            appendJson("src", packet.src)
            append(',')
            append("\"sport\":").append(packet.sport)
            append(',')
            appendJson("dst", packet.dst)
            append(',')
            append("\"dport\":").append(packet.dport)
            append(',')
            append("\"len\":").append(packet.length)
            append(',')
            appendJson("hex", packet.hex)
            append('}')
        }
    }

    fun eventLine(ts: String, t: Double, event: String, endpoint: String, extra: Map<String, String> = emptyMap()): String {
        return buildString {
            append('{')
            appendJson("ts", ts)
            append(',')
            append("\"t\":").append(t)
            append(',')
            appendJson("event", event)
            append(',')
            appendJson("endpoint", endpoint)
            extra.forEach { (k, v) ->
                append(',')
                appendJson(k, v)
            }
            append('}')
        }
    }

    fun nowIso(): String =
        OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    fun hexPreview(data: ByteArray, max: Int = 32): String {
        val slice = if (data.size <= max) data else data.copyOf(max)
        val hex = slice.joinToString("") { "%02x".format(it) }
        return if (data.size > max) "$hex..." else hex
    }

    fun frameHints(data: ByteArray): List<String> {
        val hints = mutableListOf<String>()
        if (data.size == FlightConstants.FLIGHT_STATE_DATA_LEN) {
            hints += "lengte 98 (FLIGHT_STATE_DATA_LEN)"
        }
        if (data.size == FlightConstants.HJ_HYPOTHESIS_SKIP) {
            hints += "lengte 99 (HJ-hypothese skip=99, niet bevestigd)"
        }
        if (data.size == FlightConstants.FLIGHT_INFO_DATA_LEN) {
            hints += "lengte 21 (FLIGHT_INFO_DATA_LEN)"
        }
        if (data.size == FlightConstants.SERIAL_NUMBER_DATA_LEN) {
            hints += "lengte 25 (SERIAL_NUMBER_DATA_LEN)"
        }
        if (data.size == 5) {
            hints += "lengte 5 (ACK-kandidaat)"
        }
        if (data.isNotEmpty()) {
            hints += "prefix %02x".format(data[0])
        }
        if (data.size >= 2) {
            val sum = data.dropLast(1).sumOf { it.toInt() and 0xFF } and 0xFF
            if (sum == (data.last().toInt() and 0xFF)) {
                hints += "laatste byte == sum8 (hypothese)"
            }
            var xor = 0
            for (i in 0 until data.size - 1) xor = xor xor (data[i].toInt() and 0xFF)
            if (xor == (data.last().toInt() and 0xFF)) {
                hints += "laatste byte == xor8 (hypothese)"
            }
        }
        return hints
    }

    private fun StringBuilder.appendJson(key: String, value: String) {
        append('"').append(escape(key)).append("\":\"").append(escape(value)).append('"')
    }

    private fun escape(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}
