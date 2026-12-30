package nl.xiro.xplorerv.net

enum class SyncMark {
    CONFIRMED,
    MISMATCH,
    UNCONFIRMED,
}

data class CameraSyncRow(
    val cmd: Int,
    val expected: String?,
    val reported: String?,
    val mark: SyncMark,
) {
    fun badge(): String = when (mark) {
        SyncMark.CONFIRMED -> "✓"
        SyncMark.MISMATCH -> "!= ${reported ?: "—"}"
        SyncMark.UNCONFIRMED -> "?"
    }
}

object CameraSyncCompare {
    val CAMERA_CMDS = listOf(
        NovatekCommands.CAPTURE_SIZE,
        NovatekCommands.MOVIE_SIZE,
        NovatekCommands.MOVIE_BITRATE_2013,
        NovatekCommands.LIVE_SIZE,
        NovatekCommands.LIVE_BITRATE,
        NovatekCommands.ANTI_FLICKER,
        NovatekCommands.DIGITAL_ZOOM,
        NovatekCommands.SHARPNESS,
        NovatekCommands.ISO,
        NovatekCommands.WHITE_BALANCE,
        NovatekCommands.METERING,
        NovatekCommands.BURST,
        NovatekCommands.PHOTO_FORMAT,
        NovatekCommands.MOVIE_EV,
        NovatekCommands.MOVIE_HDR,
    )

    fun mark(expected: String?, reported: String?): SyncMark {
        if (reported.isNullOrBlank()) return SyncMark.UNCONFIRMED
        if (expected.isNullOrBlank()) return SyncMark.UNCONFIRMED
        return if (expected.trim() == reported.trim()) SyncMark.CONFIRMED else SyncMark.MISMATCH
    }

    fun compare(
        expected: Map<Int, String?>,
        readback3014: Map<Int, String?>,
        extraReadback: Map<Int, String?> = emptyMap(),
    ): List<CameraSyncRow> {
        return CAMERA_CMDS.map { cmd ->
            val reported = if (cmd == NovatekCommands.MOVIE_BITRATE_2013 || cmd == NovatekCommands.LIVE_BITRATE) {
                extraReadback[cmd] ?: readback3014[cmd]
            } else {
                readback3014[cmd] ?: extraReadback[cmd]
            }
            CameraSyncRow(
                cmd = cmd,
                expected = expected[cmd],
                reported = reported,
                mark = mark(expected[cmd], reported),
            )
        }
    }

    fun chipsToMap(chips: List<String>): Map<Int, String> {
        return chips.mapNotNull { chip ->
            val cmd = chip.substringBefore("=").toIntOrNull() ?: return@mapNotNull null
            val value = chip.substringAfter("=", missingDelimiterValue = "")
            if (value.isBlank()) null else cmd to value
        }.toMap()
    }
}
