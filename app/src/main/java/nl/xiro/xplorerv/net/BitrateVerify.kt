package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.data.UiLanguage

enum class BitrateVerifyOutcome {
    DROPPED,
    UNCHANGED_OR_CAPPED,
    INCREASED,
    UNKNOWN,
}

data class RecordTimeDelta(
    val beforeSeconds: Long?,
    val afterSeconds: Long?,
    val deltaSeconds: Long?,
    val outcome: BitrateVerifyOutcome,
)

/**
 * cmd=2013 can return Status=0 while the firmware silently caps bitrate.
 * A proportional drop in cmd=2009 max record time is the honest check.
 */
object BitrateVerify {
    fun parseSeconds(raw: String?): Long? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return trimmed.toLongOrNull()
    }

    fun delta(
        beforeSeconds: Long?,
        afterSeconds: Long?,
        requestedKbPerSec: String? = null,
        previousKbPerSec: String? = null,
    ): RecordTimeDelta {
        if (beforeSeconds == null || afterSeconds == null) {
            return RecordTimeDelta(beforeSeconds, afterSeconds, null, BitrateVerifyOutcome.UNKNOWN)
        }
        val delta = afterSeconds - beforeSeconds
        val requested = BitrateMath.parseKbPerSec(requestedKbPerSec)
        val previous = BitrateMath.parseKbPerSec(previousKbPerSec)
        val askedHigher = requested != null && previous != null && requested > previous
        val askedLower = requested != null && previous != null && requested < previous
        val outcome = when {
            delta < 0L -> BitrateVerifyOutcome.DROPPED
            delta > 0L -> BitrateVerifyOutcome.INCREASED
            askedHigher || askedLower || delta == 0L -> BitrateVerifyOutcome.UNCHANGED_OR_CAPPED
            else -> BitrateVerifyOutcome.UNCHANGED_OR_CAPPED
        }
        return RecordTimeDelta(beforeSeconds, afterSeconds, delta, outcome)
    }

    fun note(
        requestedKbPerSec: String,
        writeError: String?,
        writeStatus: String?,
        previousKbPerSec: String?,
        reportedKbPerSec: String?,
        beforeError: String?,
        afterError: String?,
        delta: RecordTimeDelta,
        dutch: Boolean = UiLanguage.dutch,
    ): String {
        val requestedMbps = BitrateMath.formatMbps(requestedKbPerSec) ?: "—"
        val writeRejected = writeStatus?.toIntOrNull()?.let { it < 0 } == true
        return buildString {
            append(
                UiCopy.t(
                    "Verstuurd cmd=2013&str=$requestedKbPerSec ($requestedMbps Mbps). ",
                    "Sent cmd=2013&str=$requestedKbPerSec ($requestedMbps Mbps). ",
                    dutch,
                ),
            )
            when {
                writeError != null -> append(
                    UiCopy.t("Schrijven mislukt: $writeError. ", "Write failed: $writeError. ", dutch),
                )
                writeRejected -> append(
                    UiCopy.t(
                        "Camera gaf Status=$writeStatus. Geen succes aangenomen. ",
                        "Camera returned Status=$writeStatus. Success is not assumed. ",
                        dutch,
                    ),
                )
                writeStatus != null -> append("Status=$writeStatus. ")
            }
            if (previousKbPerSec != null) {
                append("cmd=2013 before=$previousKbPerSec KB/s. ")
            }
            if (reportedKbPerSec != null) {
                append("cmd=2013 after=$reportedKbPerSec KB/s. ")
                if (reportedKbPerSec != requestedKbPerSec && !writeRejected && writeError == null) {
                    append(
                        UiCopy.t(
                            "Camera meldt $reportedKbPerSec KB/s, niet de gevraagde $requestedKbPerSec. ",
                            "Camera reports $reportedKbPerSec KB/s, not the requested $requestedKbPerSec. ",
                            dutch,
                        ),
                    )
                }
            }
            when {
                beforeError != null || afterError != null -> append(
                    UiCopy.t(
                        "cmd=2009 voor/na mislukt: ${beforeError ?: "—"} / ${afterError ?: "—"}.",
                        "cmd=2009 before/after failed: ${beforeError ?: "—"} / ${afterError ?: "—"}.",
                        dutch,
                    ),
                )
                delta.beforeSeconds != null && delta.afterSeconds != null -> {
                    append(
                        "cmd=2009 before=${delta.beforeSeconds} s, after=${delta.afterSeconds} s, delta=${delta.deltaSeconds} s. ",
                    )
                    append(
                        when (delta.outcome) {
                            BitrateVerifyOutcome.DROPPED -> UiCopy.t(
                                "Max. opnametijd daalde; de hogere bitrate lijkt effect te hebben.",
                                "Max record time dropped; the higher bitrate appears to have taken effect.",
                                dutch,
                            )
                            BitrateVerifyOutcome.UNCHANGED_OR_CAPPED -> UiCopy.t(
                                "Geen wijziging — firmware kan de bitrate hebben begrensd of genegeerd.",
                                "No change — firmware may have capped or ignored the bitrate.",
                                dutch,
                            )
                            BitrateVerifyOutcome.INCREASED -> UiCopy.t(
                                "Max. opnametijd steeg; controleer of de gevraagde bitrate lager was.",
                                "Max record time rose; check whether the requested bitrate was lower.",
                                dutch,
                            )
                            BitrateVerifyOutcome.UNKNOWN -> UiCopy.t(
                                "cmd=2009-delta onbekend.",
                                "cmd=2009 delta unknown.",
                                dutch,
                            )
                        },
                    )
                }
                else -> append(
                    UiCopy.t("cmd=2009 gaf geen bruikbare voor/na-waarden.", "cmd=2009 returned no usable before/after values.", dutch),
                )
            }
        }.trim()
    }
}
