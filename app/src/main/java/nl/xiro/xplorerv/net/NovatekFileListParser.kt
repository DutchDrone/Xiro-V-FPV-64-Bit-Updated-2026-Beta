package nl.xiro.xplorerv.net

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader

/**
 * D2: streaming parser for cmd=3015. Reads File nodes from the response stream
 * without buffering the whole XML as one String.
 */
object NovatekFileListParser {
    const val MAX_XML_BYTES = 8 * 1024 * 1024
    const val MAX_TAG_CHARS = 512
    const val MAX_FILES = 10_000

    data class Result(
        val files: List<NovatekFileEntry>,
        val status: String?,
        val wellFormed: Boolean,
        val error: String?,
    )

    fun parse(input: InputStream): Result {
        return try {
            val capped = CappedInputStream(input, MAX_XML_BYTES)
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = false
            val parser = factory.newPullParser()
            parser.setInput(InputStreamReader(capped, Charsets.UTF_8))
            val files = mutableListOf<NovatekFileEntry>()
            var status: String? = null
            var event = parser.eventType
            var inFile = false
            var name: String? = null
            var fpath: String? = null
            var size: String? = null
            var time: String? = null
            var timeCode: String? = null
            var attr: String? = null
            val extra = linkedMapOf<String, String>()
            var currentTag: String? = null
            var sawList = false
            var listClosed = false
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty()
                        currentTag = tag
                        if (tag.equals("LIST", ignoreCase = true)) {
                            if (sawList || parser.depth > 1) {
                                return fail(files, status, "nested LIST")
                            }
                            sawList = true
                        }
                        if (tag.equals("File", ignoreCase = true)) {
                            if (inFile) {
                                return fail(files, status, "nested File")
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
                    }
                    XmlPullParser.TEXT -> {
                        val raw = parser.text.orEmpty()
                        val text = capField(raw.trim())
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
                            if (!name.isNullOrBlank() || !fpath.isNullOrBlank()) {
                                if (files.size >= MAX_FILES) {
                                    return fail(files, status, "LIST exceeded 10000 files")
                                }
                                files += NovatekFileEntry(name, fpath, size, time, timeCode, attr, extra.toMap())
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
            if (!sawList) {
                return fail(files, status, "missing LIST root")
            }
            if (!listClosed || inFile) {
                return fail(files, status, "truncated LIST")
            }
            Result(files, status, wellFormed = true, error = null)
        } catch (t: Throwable) {
            Result(emptyList(), null, wellFormed = false, error = t.javaClass.simpleName + ": " + (t.message ?: "parse"))
        }
    }

    private fun capField(text: String): String {
        if (text.length <= MAX_TAG_CHARS) return text
        return text.take(MAX_TAG_CHARS)
    }

    private fun fail(files: List<NovatekFileEntry>, status: String?, error: String): Result {
        return Result(files, status, wellFormed = false, error = error)
    }

    private class CappedInputStream(
        private val inner: InputStream,
        private val maxBytes: Int,
    ) : InputStream() {
        private var count = 0

        override fun read(): Int {
            val value = inner.read()
            if (value >= 0) {
                count += 1
                if (count > maxBytes) throw IOException("XML input exceeds $maxBytes bytes")
            }
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len <= 0) return 0
            val remaining = maxBytes - count
            val toRead = if (remaining < 0) 1 else minOf(len, remaining + 1)
            val n = inner.read(b, off, toRead)
            if (n > 0) {
                count += n
                if (count > maxBytes) throw IOException("XML input exceeds $maxBytes bytes")
            }
            return n
        }

        override fun close() {
            inner.close()
        }
    }
}
