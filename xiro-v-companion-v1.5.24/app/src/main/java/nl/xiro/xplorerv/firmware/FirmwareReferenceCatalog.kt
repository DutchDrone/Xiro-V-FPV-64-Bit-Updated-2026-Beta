package nl.xiro.xplorerv.firmware

enum class FirmwareDevice {
    CAMERA,
    FLIGHT_CONTROLLER,
    GIMBAL,
    RANGE_EXTENDER,
}

enum class FirmwareBadge {
    UP_TO_DATE,
    OLDER,
    UNKNOWN,
}

data class FirmwareReference(
    val device: FirmwareDevice,
    val model: String,
    val latestOfficialVersion: String?,
    val releaseDate: String?,
    val archiveFilename: String?,
    val archiveStatusEn: String,
    val archiveStatusNl: String,
    val verifiedUrl: String?,
    val noteEn: String,
    val noteNl: String,
) {
    fun archiveStatus(dutch: Boolean): String = if (dutch) archiveStatusNl else archiveStatusEn
    fun note(dutch: Boolean): String = if (dutch) noteNl else noteEn
}

/**
 * Single catalog for official archived XIRO Xplorer V firmware references.
 * Values come from the verified Wayback / catalog table. This app never flashes.
 */
object FirmwareReferenceCatalog {
    const val CAMERA_VERSION = "UG3300_C_FW_4.9.1_150827"
    const val CAMERA_ARCHIVE = "attac-UG3300EN_FW_4.9.1_150827.rar"
    const val CAMERA_URL =
        "https://web.archive.org/web/20220314020656id_/http://storow.xirodrone.com/attac-UG3300EN_FW_4.9.1_150827.rar"
    const val FC_VERSION = "UA3500_FCU_FW_1.0.0_20160913"
    const val GIMBAL_VERSION = "UG3300 V_PTZ_FW_1.0.0_20150521"
    const val ASSISTANT_FOOTNOTE_EN =
        "XIRO Assistant (v1.0): listed in Wayback CDX (attac-XIROAssistant_v1.0.exe, 63.3 MB), payload returns HTTP 404. Live storow.xirodrone.com is offline. Reference only — no flashing in this app."
    const val ASSISTANT_FOOTNOTE_NL =
        "XIRO Assistant (v1.0): vermeld in Wayback CDX (attac-XIROAssistant_v1.0.exe, 63,3 MB), payload geeft HTTP 404. Live storow.xirodrone.com is offline. Alleen ter referentie — deze app flasht niet."

    val entries: List<FirmwareReference> = listOf(
        FirmwareReference(
            device = FirmwareDevice.CAMERA,
            model = "UG3300",
            latestOfficialVersion = CAMERA_VERSION,
            releaseDate = "2015-08-27 (build 2015-09-29)",
            archiveFilename = CAMERA_ARCHIVE,
            archiveStatusEn = "Available on Wayback (HTTP 200)",
            archiveStatusNl = "Beschikbaar in Wayback",
            verifiedUrl = CAMERA_URL,
            noteEn = "Fixes darker light dot & 720p 30->60 fps. Official Xplorer V catalog unchanged through Sep 2020. Archive contains UG3300EN.bin, 3,219,469 B.",
            noteNl = "Lost donkerdere lichtstip op en 720p 30->60 fps. Officiële Xplorer V-catalogus ongewijzigd tot sep 2020. Archief bevat UG3300EN.bin, 3.219.469 B.",
        ),
        FirmwareReference(
            device = FirmwareDevice.FLIGHT_CONTROLLER,
            model = "UA3500",
            latestOfficialVersion = FC_VERSION,
            releaseDate = "2016-09-13",
            archiveFilename = "UA3500_FCU_FW_1.0.0_20160913.bin",
            archiveStatusEn = "Catalog only (file not archived)",
            archiveStatusNl = "Alleen in catalogus (niet gearchiveerd)",
            verifiedUrl = null,
            noteEn = "Dec 2016 catalog once typoed 20150913 for the same record; earlier versions 150613/150621/150702/20150710. Do NOT upload gimbal FW to FC. File ~178 KB.",
            noteNl = "Catalogus dec 2016 typte eenmaal 20150913 voor hetzelfde record; eerdere versies 150613/150621/150702/20150710. Upload geen gimbal-FW naar de FC. Bestand ~178 KB.",
        ),
        FirmwareReference(
            device = FirmwareDevice.GIMBAL,
            model = "UG3300 V",
            latestOfficialVersion = GIMBAL_VERSION,
            releaseDate = "2015-05-21",
            archiveFilename = "UG3300 V_PTZ_FW_1.0.0_20150521.bin",
            archiveStatusEn = "Catalog only (file not archived)",
            archiveStatusNl = "Alleen in catalogus (niet gearchiveerd)",
            verifiedUrl = null,
            noteEn = "Newer than 150519(V) and 150515; Softpedia noted FC 20150710 should be paired with gimbal 20150521. File ~66–68 KB.",
            noteNl = "Nieuwer dan 150519(V) en 150515; Softpedia noteerde dat FC 20150710 bij gimbal 20150521 hoort. Bestand ~66–68 KB.",
        ),
        FirmwareReference(
            device = FirmwareDevice.RANGE_EXTENDER,
            model = "UI2600",
            latestOfficialVersion = null,
            releaseDate = null,
            archiveFilename = null,
            archiveStatusEn = "None found in 2015–2020 catalogs",
            archiveStatusNl = "Geen in catalogi 2015–2020",
            verifiedUrl = null,
            noteEn = "Only pairing/reset manuals were published; keep badge neutral Unknown / No update.",
            noteNl = "Alleen pairing/reset-handleidingen zijn gepubliceerd; badge blijft neutraal Onbekend / Geen update.",
        ),
    )

    fun reference(device: FirmwareDevice): FirmwareReference =
        entries.first { it.device == device }

    fun assistantFootnote(dutch: Boolean): String =
        if (dutch) ASSISTANT_FOOTNOTE_NL else ASSISTANT_FOOTNOTE_EN
}

object FirmwareVersionCompare {
    fun normalize(raw: String?): String? {
        var trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "—") return null
        trimmed = trimmed.replace(Regex("""\([^)]*\)\s*$"""), "").trim()
        trimmed = trimmed.removeSuffix("_H").removeSuffix("_h")
        return trimmed.ifBlank { null }
    }

    fun badge(installed: String?, reference: String?): FirmwareBadge {
        val left = normalize(installed) ?: return FirmwareBadge.UNKNOWN
        val right = normalize(reference) ?: return FirmwareBadge.UNKNOWN
        if (left.equals(right, ignoreCase = true)) return FirmwareBadge.UP_TO_DATE
        val installedKey = parseComparable(left) ?: return FirmwareBadge.UNKNOWN
        val referenceKey = parseComparable(right) ?: return FirmwareBadge.UNKNOWN
        return if (installedKey < referenceKey) FirmwareBadge.OLDER else FirmwareBadge.UNKNOWN
    }

    fun badgeFor(device: FirmwareDevice, installed: String?): FirmwareBadge =
        badge(installed, FirmwareReferenceCatalog.reference(device).latestOfficialVersion)

    fun badgeLabel(badge: FirmwareBadge, dutch: Boolean): String = when (badge) {
        FirmwareBadge.UP_TO_DATE -> if (dutch) "Actueel" else "Up to date"
        FirmwareBadge.OLDER -> if (dutch) "Ouder" else "Older"
        FirmwareBadge.UNKNOWN -> if (dutch) "Onbekend" else "Unknown"
    }

    internal fun parseComparable(normalized: String): Long? {
        val date8 = Regex("""_(\d{8})(?:\D|$)""").findAll(normalized).lastOrNull()?.groupValues?.get(1)
        val date6 = if (date8 == null) {
            Regex("""_(\d{6})(?:\D|$)""").findAll(normalized).lastOrNull()?.groupValues?.get(1)
        } else {
            null
        }
        val yyyymmdd = when {
            date8 != null -> date8.toLongOrNull()
            date6 != null -> expandYyMmDd(date6)
            else -> null
        }
        val semver = Regex("""(\d+)\.(\d+)\.(\d+)""").find(normalized)
        if (yyyymmdd == null && semver == null) return null
        val datePart = yyyymmdd ?: 0L
        val major = semver?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val minor = semver?.groupValues?.get(2)?.toLongOrNull() ?: 0L
        val patch = semver?.groupValues?.get(3)?.toLongOrNull() ?: 0L
        return datePart * 1_000_000_000L + major * 1_000_000L + minor * 1_000L + patch
    }

    private fun expandYyMmDd(raw: String): Long? {
        if (raw.length != 6) return null
        val yy = raw.substring(0, 2).toIntOrNull() ?: return null
        val rest = raw.substring(2)
        val year = if (yy >= 70) 1900 + yy else 2000 + yy
        return (year.toString() + rest).toLongOrNull()
    }
}
