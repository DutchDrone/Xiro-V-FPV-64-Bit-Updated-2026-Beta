package nl.xiro.xplorerv.net

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.io.InputStreamReader

/**
 * D2: streaming parser for cmd=3015. Reads File nodes from the response stream
 * without buffering the whole XML as one String.
 */
object NovatekFileListParser {
    data class Result(
        val files: List<NovatekFileEntry>,
        val status: String?,
        val wellFormed: Boolean,
        val error: String?,
    )

    fun parse(input: InputStream): Result {
        return try {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = false
            val parser = factory.newPullParser()
            parser.setInput(InputStreamReader(input, Charsets.UTF_8))
            val files = mutableListOf<NovatekFileEntry>()
            var status: String? = null
            var event = parser.eventType
            var inFile = false
            var sawList = false
            var name: String? = null
            var fpath: String? = null
            var size: String? = null
            var time: String? = null
            var timeCode: String? = null
            var attr: String? = null
            val extra = linkedMapOf<String, String>()
            var currentTag: String? = null
            var listClosed = false
            var limitReached = false
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty()
                        currentTag = tag
                        if (tag.equals("LIST", ignoreCase = true)) {
                            sawList = true
                        }
                        if (tag.equals("File", ignoreCase = true)) {
                            if (inFile) {
                                return Result(
                                    files,
                                    status,
                                    wellFormed = false,
                                    error = "nested File",
                                )
                            }
                            inFile = true
                            name = null
                            fpath = null
                            size = null
                            time = null
                            timeCode = null
                            attr = null
                            extra.clear()
                        }
                        if (tag.equals("LIST", ignoreCase = true) && sawList && parser.depth > 1) {
                            return Result(files, status, false, "nested LIST")
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            val tag = currentTag.orEmpty()
                            if (tag.equals("Status", ignoreCase = true) && status == null) {
                                status = text
                            }
                            if (inFile) {
                                when {
                                    tag.equals("NAME", true) -> name = text
                                    tag.equals("FPATH", true) -> fpath = text
                                    tag.equals("SIZE", true) -> size = text
                                    tag.equals("TIME", true) -> time = text
                                    tag.equals("TIMECODE", true) -> timeCode = text
                                    tag.equals("ATTR", true) -> attr = text
                                    tag.isNotBlank() && !tag.equals("File", true) -> extra[tag] = text
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("File", ignoreCase = true) && inFile) {
                            if (listOf(name, fpath, size, time, timeCode, attr).any { !it.isNullOrBlank() } || extra.isNotEmpty()) {
                                if (files.size >= 10_000) {
                                    limitReached = true
                                } else {
                                    files += NovatekFileEntry(name, fpath, size, time, timeCode, attr, extra.toMap())
                                }
                            }
                            inFile = false
                        }
                        if (parser.name.equals("LIST", ignoreCase = true)) {
                            listClosed = true
                        }
                        currentTag = null
                    }
                }
                event = parser.next()
            }
            if (limitReached) {
                return Result(files, status, wellFormed = false, error = "LIST exceeded 10000 files")
            }
            if (!sawList || !listClosed || inFile) {
                return Result(
                    files,
                    status,
                    wellFormed = false,
                    error = "truncated LIST",
                )
            }
            Result(files, status, wellFormed = true, error = null)
        } catch (t: Throwable) {
            Result(emptyList(), null, wellFormed = false, error = t.javaClass.simpleName + ": " + (t.message ?: "parse"))
        }
    }
}
