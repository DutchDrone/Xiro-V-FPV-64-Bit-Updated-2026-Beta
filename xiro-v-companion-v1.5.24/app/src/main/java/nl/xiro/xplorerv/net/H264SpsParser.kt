package nl.xiro.xplorerv.net

import android.util.Base64

data class H264SpsInfo(
    val width: Int?,
    val height: Int?,
    val profileIdc: Int?,
    val profileName: String,
    val levelIdc: Int?,
    val levelLabel: String,
    val maxNumRefFrames: Int?,
    val vuiPresent: Boolean,
    val vuiTimingPresent: Boolean?,
    val rawSpsBase64: String?,
    val parseNote: String?,
) {
    fun summary(): String {
        val size = if (width != null && height != null) "${width}×${height}" else "—"
        val vui = when {
            !vuiPresent -> "VUI absent"
            vuiTimingPresent == true -> "VUI timing: 1"
            vuiTimingPresent == false -> "VUI timing: 0"
            else -> "VUI present, timing unknown"
        }
        return "$size · $profileName · level $levelLabel · ref ${maxNumRefFrames ?: "—"} · $vui"
    }
}

object H264SpsParser {
    fun parseSdp(sdp: String?): H264SpsInfo {
        if (sdp.isNullOrBlank()) {
            return empty("No SDP")
        }
        val fmtp = sdp.lineSequence().firstOrNull { it.contains("sprop-parameter-sets", ignoreCase = true) }
            ?: return empty("SDP has no sprop-parameter-sets")
        val sets = Regex("sprop-parameter-sets=([^;\\s]+)", RegexOption.IGNORE_CASE)
            .find(fmtp)?.groupValues?.get(1)
            ?: return empty("Could not read sprop-parameter-sets")
        val spsB64 = sets.split(',').firstOrNull()?.trim().orEmpty()
        if (spsB64.isBlank()) return empty("Empty SPS")
        return parseSpsBase64(spsB64)
    }

    fun parseSpsBase64(spsB64: String): H264SpsInfo {
        return try {
            val raw = decodeBase64(spsB64)
            parseNal(raw, spsB64)
        } catch (e: Exception) {
            empty("SPS parse failed: ${e.javaClass.simpleName}: ${e.message}", spsB64)
        }
    }

    private fun parseNal(nal: ByteArray, rawB64: String): H264SpsInfo {
        if (nal.isEmpty()) return empty("Empty SPS NAL", rawB64)
        val nalType = nal[0].toInt() and 0x1F
        val payload = if (nalType == 7) nal.copyOfRange(1, nal.size) else nal
        val bits = BitReader(unescape(payload))
        val profileIdc = bits.u(8)
        bits.u(8) // constraint flags + reserved
        val levelIdc = bits.u(8)
        bits.ue() // seq_parameter_set_id
        var chroma = 1
        if (profileIdc in HIGH_PROFILES) {
            chroma = bits.ue()
            if (chroma == 3) bits.u(1)
            bits.ue()
            bits.ue()
            bits.u(1)
            if (bits.u(1) == 1) {
                val count = if (chroma != 3) 8 else 12
                repeat(count) {
                    if (bits.u(1) == 1) skipScalingList(bits, if (it < 6) 16 else 64)
                }
            }
        }
        bits.ue() // log2_max_frame_num_minus4
        val pocType = bits.ue()
        if (pocType == 0) {
            bits.ue()
        } else if (pocType == 1) {
            bits.u(1)
            bits.se()
            bits.se()
            repeat(bits.ue()) { bits.se() }
        }
        val maxRef = bits.ue()
        bits.u(1)
        val widthMbs = bits.ue() + 1
        val heightMap = bits.ue() + 1
        val frameMbsOnly = bits.u(1)
        if (frameMbsOnly == 0) bits.u(1)
        bits.u(1)
        var cropL = 0
        var cropR = 0
        var cropT = 0
        var cropB = 0
        if (bits.u(1) == 1) {
            cropL = bits.ue()
            cropR = bits.ue()
            cropT = bits.ue()
            cropB = bits.ue()
        }
        val vuiPresent = bits.remaining() > 0 && bits.u(1) == 1
        var timing: Boolean? = null
        if (vuiPresent) {
            timing = parseVuiTiming(bits)
        }
        val cropUnitX = if (chroma == 0) 1 else 2
        val cropUnitY = if (chroma == 0) 1 else 2 * (2 - frameMbsOnly)
        val width = widthMbs * 16 - (cropL + cropR) * cropUnitX
        val height = (2 - frameMbsOnly) * heightMap * 16 - (cropT + cropB) * cropUnitY
        return H264SpsInfo(
            width = width.takeIf { it > 0 },
            height = height.takeIf { it > 0 },
            profileIdc = profileIdc,
            profileName = profileName(profileIdc),
            levelIdc = levelIdc,
            levelLabel = levelLabel(levelIdc),
            maxNumRefFrames = maxRef,
            vuiPresent = vuiPresent,
            vuiTimingPresent = timing,
            rawSpsBase64 = rawB64,
            parseNote = null,
        )
    }

    private fun parseVuiTiming(bits: BitReader): Boolean? {
        return try {
            if (bits.u(1) == 1) { // aspect_ratio_info_present
                val idc = bits.u(8)
                if (idc == 255) {
                    bits.u(16)
                    bits.u(16)
                }
            }
            if (bits.u(1) == 1) bits.u(1) // overscan
            if (bits.u(1) == 1) { // video_signal_type
                bits.u(3)
                bits.u(1)
                if (bits.u(1) == 1) {
                    bits.u(8); bits.u(8); bits.u(8)
                }
            }
            if (bits.u(1) == 1) { // chroma_loc
                bits.ue(); bits.ue()
            }
            bits.u(1) == 1 // timing_info_present_flag
        } catch (_: Exception) {
            null
        }
    }

    private fun skipScalingList(bits: BitReader, size: Int) {
        var last = 8
        var next = 8
        repeat(size) {
            if (next != 0) {
                next = (last + bits.se() + 256) % 256
            }
            last = if (next == 0) last else next
        }
    }

    private fun unescape(data: ByteArray): ByteArray {
        val out = ArrayList<Byte>(data.size)
        var i = 0
        while (i < data.size) {
            if (i + 2 < data.size && data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 3.toByte()) {
                out += 0
                out += 0
                i += 3
            } else {
                out += data[i]
                i++
            }
        }
        return out.toByteArray()
    }

    private fun decodeBase64(value: String): ByteArray {
        val padded = value + "=".repeat((4 - value.length % 4) % 4)
        return try {
            java.util.Base64.getDecoder().decode(padded)
        } catch (_: Throwable) {
            Base64.decode(padded, Base64.DEFAULT) ?: ByteArray(0)
        }
    }

    private fun profileName(idc: Int): String = when (idc) {
        66 -> "Baseline"
        77 -> "Main"
        88 -> "Extended"
        100 -> "High"
        else -> "profile_idc=$idc"
    }

    private fun levelLabel(idc: Int): String {
        val major = idc / 10
        val minor = idc % 10
        return "$major.$minor"
    }

    private fun empty(note: String, raw: String? = null) = H264SpsInfo(
        width = null,
        height = null,
        profileIdc = null,
        profileName = "—",
        levelIdc = null,
        levelLabel = "—",
        maxNumRefFrames = null,
        vuiPresent = false,
        vuiTimingPresent = null,
        rawSpsBase64 = raw,
        parseNote = note,
    )

    private val HIGH_PROFILES = setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)

    private class BitReader(private val data: ByteArray) {
        private var bitPos = 0

        fun remaining(): Int = data.size * 8 - bitPos

        fun u(n: Int): Int {
            var value = 0
            repeat(n) {
                value = (value shl 1) or bit()
            }
            return value
        }

        fun ue(): Int {
            var zeros = 0
            while (remaining() > 0 && bit() == 0) zeros++
            if (zeros == 0) return 0
            return ((1 shl zeros) - 1) + u(zeros)
        }

        fun se(): Int {
            val value = ue()
            val sign = if (value and 1 == 0) -1 else 1
            return sign * ((value + 1) / 2)
        }

        private fun bit(): Int {
            if (bitPos >= data.size * 8) throw IllegalStateException("SPS bitstream overrun")
            val b = data[bitPos / 8].toInt()
            val value = (b shr (7 - (bitPos % 8))) and 1
            bitPos++
            return value
        }
    }
}
