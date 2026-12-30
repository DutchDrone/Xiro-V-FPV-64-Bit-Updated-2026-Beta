package nl.xiro.xplorerv.telemetry

import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

data class HjHint(val name: String, val value: Double, val tolerance: Double)

data class HjAnalysis(
    val fileName: String,
    val size: Int,
    val sha256Prefix: String,
    val hexHead: String,
    val report: String,
)

object HjAnalyzer {
    fun analyze(
        fileName: String,
        bytes: ByteArray,
        hints: List<HjHint> = emptyList(),
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): HjAnalysis {
        val sha = sha256(bytes)
        val hexHead = bytes.take(64).joinToString("") { "%02x".format(it) }
        val report = buildString {
            appendLine(t("XIRO .hj analyse — offline, alleen lezen", "XIRO .hj analysis — offline, read-only", dutch))
            appendLine(t("Bestand: $fileName", "File: $fileName", dutch))
            appendLine(t("Grootte: ${bytes.size} bytes", "Size: ${bytes.size} bytes", dutch))
            appendLine("SHA-256 prefix: ${sha.take(16)}")
            appendLine("SHA-256: $sha")
            appendLine(t("Hex-kop (max 64 bytes): ${if (hexHead.isBlank()) "(leeg)" else hexHead}", "Hex head (max 64 bytes): ${if (hexHead.isBlank()) "(empty)" else hexHead}", dutch))
            appendLine()
            if (bytes.isEmpty()) {
                appendLine(t("Bestand is leeg. Geen framingcontrole mogelijk.", "File is empty. Framing cannot be checked.", dutch))
                appendLine()
                appendLine(FlightConstants.offsetsNotice(dutch))
                return@buildString
            }
            if (bytes.size < FlightConstants.FLIGHT_STATE_DATA_LEN) {
                appendLine(t("Bestand is korter dan 98 bytes. Framing blijft onzeker.", "File is shorter than 98 bytes. Framing stays uncertain.", dutch))
            }
            appendLine(t("== Kandidaat-framing (hypotheses, geen protocolfeit) ==", "== Candidate framing (hypotheses, not a protocol fact) ==", dutch))
            appendLine(framingReport(t("Ruwe 98-byte chunks", "Raw 98-byte chunks", dutch), chunk(bytes, 0, FlightConstants.FLIGHT_STATE_DATA_LEN), dutch))
            val hypothesisRecords = chunk(bytes, FlightConstants.HJ_HYPOTHESIS_OFFSET, FlightConstants.HJ_HYPOTHESIS_SKIP)
            appendLine(
                framingReport(
                    t(
                        "Hypothese offset=${FlightConstants.HJ_HYPOTHESIS_OFFSET}, skip=${FlightConstants.HJ_HYPOTHESIS_SKIP}",
                        "Hypothesis offset=${FlightConstants.HJ_HYPOTHESIS_OFFSET}, skip=${FlightConstants.HJ_HYPOTHESIS_SKIP}",
                        dutch,
                    ),
                    hypothesisRecords,
                    dutch,
                ),
            )
            val payloads = hypothesisRecords.mapNotNull { record ->
                if (record.size > 1) record.copyOfRange(1, record.size) else null
            }
            appendLine(
                framingReport(
                    t(
                        "Hypothese-payload na 1 prefixbyte (98 bytes als skip=99)",
                        "Hypothesis payload after 1 prefix byte (98 bytes if skip=99)",
                        dutch,
                    ),
                    payloads,
                    dutch,
                ),
            )
            appendLine()
            appendLine(t("Lengte 98 komt overeen met FLIGHT_STATE_DATA_LEN.", "Length 98 matches FLIGHT_STATE_DATA_LEN.", dutch))
            appendLine(t("Skip 99 / offset 1 is alleen een hypothese uit DroneParamsDealUtils.", "Skip 99 / offset 1 is only a hypothesis from DroneParamsDealUtils.", dutch))
            if (hints.isNotEmpty()) {
                appendLine()
                appendLine(t("== Hint-scan (ruwe kandidaten, handmatig controleren) ==", "== Hint scan (raw candidates, check by hand) ==", dutch))
                hints.forEach { hint ->
                    appendLine(scanHint(bytes, hint, dutch))
                }
                appendLine(t("Toevallige treffers zijn gebruikelijk. Een echt veld moet herhaaldelijk op dezelfde offset staan.", "Chance hits are common. A real field must repeat at the same offset.", dutch))
            } else {
                appendLine()
                appendLine(t("Geen hints opgegeven. Vul optioneel lat/lon/alt/voltage/battery in voor een ruwe scan.", "No hints given. Optionally fill lat/lon/alt/voltage/battery for a raw scan.", dutch))
            }
            appendLine()
            appendLine(FlightConstants.offsetsNotice(dutch))
        }
        return HjAnalysis(fileName, bytes.size, sha.take(16), hexHead, report.trimEnd())
    }

    fun parseHint(name: String, raw: String): HjHint? {
        val value = raw.trim().replace(',', '.').toDoubleOrNull() ?: return null
        val tol = when (name.lowercase()) {
            "lat", "lon", "latitude", "longitude" -> 0.01
            "alt", "altitude", "height" -> 5.0
            "voltage", "volt" -> 1.0
            "percent", "battery" -> 5.0
            else -> maxOf(abs(value) * 0.05, 0.5)
        }
        return HjHint(name.lowercase(), value, tol)
    }

    private fun framingReport(label: String, frames: List<ByteArray>, dutch: Boolean): String {
        if (frames.isEmpty()) return "$label: ${t("geen frames.", "no frames.", dutch)}"
        val lengths = frames.groupingBy { it.size }.eachCount()
        val prefixes = frames.filter { it.isNotEmpty() }.groupingBy { "%02x".format(it[0]) }.eachCount()
        return buildString {
            append("$label: ${frames.size} frame(s); ${t("lengtes", "lengths", dutch)} ")
            append(lengths.entries.joinToString { "${it.key} x${it.value}" })
            if (prefixes.isNotEmpty()) {
                append("; prefixes ")
                append(prefixes.entries.sortedByDescending { it.value }.take(4).joinToString { "${it.key} x${it.value}" })
            }
        }
    }

    private fun chunk(bytes: ByteArray, offset: Int, size: Int): List<ByteArray> {
        if (size <= 0 || offset < 0 || offset >= bytes.size) return emptyList()
        val out = mutableListOf<ByteArray>()
        var i = offset
        while (i + size <= bytes.size) {
            out += bytes.copyOfRange(i, i + size)
            i += size
        }
        return out
    }

    private fun scanHint(bytes: ByteArray, hint: HjHint, dutch: Boolean): String {
        val hits = mutableListOf<String>()
        val geo = hint.name in setOf("lat", "lon", "latitude", "longitude")
        val scales = if (geo) listOf(1.0, 10.0, 100.0, 1000.0, 1e5, 1e6, 1e7) else listOf(1.0, 10.0, 100.0, 1000.0)
        for (off in bytes.indices) {
            candidates(bytes, off).forEach { (typ, raw) ->
                scales.forEach { scale ->
                    if (typ.startsWith("f") && scale != 1.0) return@forEach
                    val decoded = raw / scale
                    if (abs(decoded - hint.value) <= hint.tolerance) {
                        if (hits.size < 12) {
                            hits += "off=$off $typ scale=$scale value=${"%.7f".format(decoded)}"
                        }
                    }
                }
            }
        }
        return if (hits.isEmpty()) {
            "hint ${hint.name}=${hint.value}: ${t("geen kandidaten", "no candidates", dutch)}"
        } else {
            "hint ${hint.name}=${hint.value} (±${hint.tolerance}): ${hits.joinToString("; ")}"
        }
    }

    private fun candidates(buf: ByteArray, off: Int): List<Pair<String, Double>> {
        val out = mutableListOf<Pair<String, Double>>()
        if (off < buf.size) {
            out += "u8" to (buf[off].toInt() and 0xFF).toDouble()
            out += "i8" to buf[off].toDouble()
        }
        if (off + 2 <= buf.size) {
            out += "u16le" to u16(buf, off, ByteOrder.LITTLE_ENDIAN).toDouble()
            out += "u16be" to u16(buf, off, ByteOrder.BIG_ENDIAN).toDouble()
            out += "i16le" to i16(buf, off, ByteOrder.LITTLE_ENDIAN).toDouble()
            out += "i16be" to i16(buf, off, ByteOrder.BIG_ENDIAN).toDouble()
        }
        if (off + 4 <= buf.size) {
            out += "i32le" to i32(buf, off, ByteOrder.LITTLE_ENDIAN).toDouble()
            out += "i32be" to i32(buf, off, ByteOrder.BIG_ENDIAN).toDouble()
            val fLe = f32(buf, off, ByteOrder.LITTLE_ENDIAN)
            val fBe = f32(buf, off, ByteOrder.BIG_ENDIAN)
            if (fLe.isFinite()) out += "f32le" to fLe.toDouble()
            if (fBe.isFinite()) out += "f32be" to fBe.toDouble()
        }
        if (off + 8 <= buf.size) {
            val dLe = f64(buf, off, ByteOrder.LITTLE_ENDIAN)
            val dBe = f64(buf, off, ByteOrder.BIG_ENDIAN)
            if (dLe.isFinite()) out += "f64le" to dLe
            if (dBe.isFinite()) out += "f64be" to dBe
        }
        return out
    }

    private fun u16(buf: ByteArray, off: Int, order: ByteOrder): Int =
        ByteBuffer.wrap(buf, off, 2).order(order).short.toInt() and 0xFFFF

    private fun i16(buf: ByteArray, off: Int, order: ByteOrder): Int =
        ByteBuffer.wrap(buf, off, 2).order(order).short.toInt()

    private fun i32(buf: ByteArray, off: Int, order: ByteOrder): Int =
        ByteBuffer.wrap(buf, off, 4).order(order).int

    private fun f32(buf: ByteArray, off: Int, order: ByteOrder): Float =
        ByteBuffer.wrap(buf, off, 4).order(order).float

    private fun f64(buf: ByteArray, off: Int, order: ByteOrder): Double =
        ByteBuffer.wrap(buf, off, 8).order(order).double

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun t(dutchText: String, english: String, dutch: Boolean): String =
        nl.xiro.xplorerv.data.UiCopy.t(dutchText, english, dutch)
}
