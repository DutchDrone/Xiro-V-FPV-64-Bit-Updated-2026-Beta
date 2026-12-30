package nl.xiro.xplorerv.net

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object NovatekUrlBuilder {
    fun commandUrl(
        cameraIp: String,
        cmd: Int,
        par: String? = null,
        str: String? = null,
    ): String {
        if (nl.xiro.xplorerv.net.CameraCommandGuard.forbiddenWifiCredential(cmd)) {
            throw IllegalArgumentException("Wi-Fi credential writes are blocked")
        }
        val host = cameraIp.trim()
        val builder = StringBuilder("http://")
            .append(host)
            .append("/?custom=1&cmd=")
            .append(cmd)
        if (cmd == NovatekCommands.FORMAT_SD) {
            val requested = par?.trim().orEmpty()
            if (requested.isNotEmpty() && requested != NovatekCommands.NOVATEK_FORMAT_SD_PAR.toString()) {
                throw IllegalArgumentException("cmd=3010 only accepts par=${NovatekCommands.NOVATEK_FORMAT_SD_PAR}")
            }
            builder.append("&par=").append(NovatekCommands.NOVATEK_FORMAT_SD_PAR)
        } else if (!par.isNullOrBlank()) {
            builder.append("&par=").append(encode(par.trim()))
        }
        if (!str.isNullOrBlank()) {
            builder.append("&str=").append(encode(str.trim()))
        }
        return builder.toString()
    }

    fun buildFormatSdUrl(cameraIp: String): String =
        commandUrl(cameraIp, NovatekCommands.FORMAT_SD, par = NovatekCommands.NOVATEK_FORMAT_SD_PAR.toString())

    fun rootUrl(ip: String): String = "http://${ip.trim()}/"

    fun indexHtmUrl(ip: String): String = "http://${ip.trim()}/index.htm"

    fun repeaterVersionUrl(repeaterIp: String): String =
        "http://${repeaterIp.trim()}/get_xplorer_4k_zhongji_version.json"

    fun movieFolderUrl(cameraIp: String): String = "http://${cameraIp.trim()}/DCIM/MOVIE/"

    fun photoFolderUrl(cameraIp: String): String = "http://${cameraIp.trim()}/DCIM/PHOTO/"

    /**
     * Zet een Novatek FPATH (bijv. A:\DCIM\MOVIE\FILE.MOV) om naar een HTTP-URL.
     * Onbekende paden vallen terug op DCIM-mappen op basis van de bestandsextensie.
     */
    fun fileHttpUrl(cameraIp: String, fpath: String?, name: String?): String {
        if (!nl.xiro.xplorerv.media.SdFiles.isSafeCameraPath(fpath, name)) return ""
        val host = cameraIp.trim()
        val converted = fpathToHttpPath(fpath)
        if (converted != null) {
            return "http://$host$converted"
        }
        val fileName = name?.trim().orEmpty()
        if (!nl.xiro.xplorerv.media.SdFiles.isSafeCameraToken(fileName)) return ""
        val folder = if (fileName.endsWith(".mov", ignoreCase = true) ||
            fileName.endsWith(".mp4", ignoreCase = true)
        ) {
            "/DCIM/MOVIE/"
        } else {
            "/DCIM/PHOTO/"
        }
        return "http://$host$folder${encodePathSegment(fileName)}"
    }

    fun thumbnailUrl(cameraIp: String, fpath: String?, name: String?, cmd: Int = NovatekCommands.THUMBNAIL): String {
        val base = fileHttpUrl(cameraIp, fpath, name)
        if (base.isBlank()) return ""
        return "$base?custom=1&cmd=$cmd"
    }

    fun fpathToHttpPath(fpath: String?): String? {
        if (fpath.isNullOrBlank()) return null
        if (!nl.xiro.xplorerv.media.SdFiles.isSafeCameraToken(fpath)) return null
        var path = fpath.trim().replace('\\', '/')
        if (path.length >= 2 && path[1] == ':') {
            path = path.substring(2)
        }
        if (!path.startsWith("/")) {
            path = "/$path"
        }
        if (path.contains("..")) return null
        val encoded = path.split('/').joinToString("/") { segment ->
            if (segment.isEmpty()) "" else encodePathSegment(segment)
        }
        return encoded
    }

    internal fun encodePathSegment(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
    }

    /**
     * Novatek verwacht datum/tijd vaak als `YYYY-MM-DD` en `HH:MM:SS`.
     * Dubbele punt en streepje blijven daarom staan; spaties en backslashes worden wel gecodeerd.
     */
    internal fun encode(value: String): String {
        val encoded = URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return encoded.replace("%3A", ":").replace("%3a", ":")
    }
}
