package nl.xiro.xplorerv.net

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class NovatekCmdStatus(
    val cmd: String?,
    val status: String?,
    val value: String? = null,
    val stringValue: String? = null,
)

data class NovatekFileEntry(
    val name: String?,
    val fpath: String?,
    val size: String?,
    val time: String?,
    val timeCode: String?,
    val attr: String?,
    val extraTags: Map<String, String> = emptyMap(),
)

data class NovatekParseResult(
    val wellFormedXml: Boolean,
    val rootTag: String?,
    val commands: List<NovatekCmdStatus>,
    val files: List<NovatekFileEntry>,
    val leftoverText: String?,
    val parseNote: String?,
    val raw: String,
) {
    val looksEmpty: Boolean
        get() = commands.isEmpty() && files.isEmpty()
}

object NovatekXmlParser {
    fun parse(rawInput: String?): NovatekParseResult {
        val raw = rawInput.orEmpty()
        if (raw.isBlank()) {
            return NovatekParseResult(
                wellFormedXml = false,
                rootTag = null,
                commands = emptyList(),
                files = emptyList(),
                leftoverText = null,
                parseNote = t("Lege response.", "Empty response."),
                raw = raw,
            )
        }

        val xmlCandidate = extractXml(raw)
        val domResult = parseDom(xmlCandidate, raw)
        if (domResult != null && (domResult.commands.isNotEmpty() || domResult.files.isNotEmpty() || domResult.wellFormedXml)) {
            if (domResult.commands.isEmpty() && domResult.files.isEmpty()) {
                val fallback = parseFallback(raw)
                if (fallback.commands.isNotEmpty() || fallback.files.isNotEmpty()) {
                    return fallback.copy(
                        wellFormedXml = domResult.wellFormedXml,
                        rootTag = domResult.rootTag ?: fallback.rootTag,
                        parseNote = t("XML gelezen, bekende tags via fallback-parser.", "XML read; known tags via fallback parser."),
                    )
                }
            }
            return domResult
        }
        return parseFallback(raw)
    }

    private fun extractXml(raw: String): String {
        val start = raw.indexOf('<')
        return if (start >= 0) raw.substring(start) else raw
    }

    private fun parseDom(xml: String, raw: String): NovatekParseResult? {
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isValidating = false
                trySetFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                trySetFeature("http://xml.org/sax/features/external-general-entities", false)
                trySetFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
            val builder = factory.newDocumentBuilder()
            val document = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val root = document.documentElement ?: return null
            val commands = mutableListOf<NovatekCmdStatus>()
            val files = mutableListOf<NovatekFileEntry>()
            collect(root, commands, files)
            NovatekParseResult(
                wellFormedXml = true,
                rootTag = root.tagName,
                commands = commands,
                files = files,
                leftoverText = null,
                parseNote = if (commands.isEmpty() && files.isEmpty()) {
                    t("Geldige XML zonder bekende Novatek-tags.", "Valid XML without known Novatek tags.")
                } else {
                    null
                },
                raw = raw,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun DocumentBuilderFactory.trySetFeature(name: String, value: Boolean) {
        try {
            setFeature(name, value)
        } catch (_: Exception) {
            // Feature is optioneel per XML-implementatie.
        }
    }

    private fun collect(
        element: Element,
        commands: MutableList<NovatekCmdStatus>,
        files: MutableList<NovatekFileEntry>,
    ) {
        val tag = element.tagName
        if (tag.equals("File", ignoreCase = true) && hasChild(element, "NAME", "FPATH", "SIZE", "TIME")) {
            files += readFile(element)
        }
        if (tag.equals("Function", ignoreCase = true) || tag.equals("LIST", ignoreCase = true)) {
            commands += readFunctionCommands(element)
        } else if (tag.equals("Cmd", ignoreCase = true) && element.parentNode is Element) {
            val parent = element.parentNode as Element
            if (!parent.tagName.equals("Function", ignoreCase = true) &&
                !parent.tagName.equals("LIST", ignoreCase = true)
            ) {
                commands += NovatekCmdStatus(
                    cmd = textOf(element),
                    status = siblingText(element, "Status"),
                    value = siblingText(element, "Value"),
                    stringValue = siblingText(element, "String"),
                )
            }
        }

        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE) {
                collect(child as Element, commands, files)
            }
        }
    }

    private fun readFunctionCommands(function: Element): List<NovatekCmdStatus> {
        val result = mutableListOf<NovatekCmdStatus>()
        var pendingCmd: String? = null
        var pendingStatus: String? = null
        var pendingValue: String? = null
        var pendingString: String? = null

        fun flush() {
            if (pendingCmd != null || pendingStatus != null || pendingValue != null || pendingString != null) {
                result += NovatekCmdStatus(pendingCmd, pendingStatus, pendingValue, pendingString)
            }
            pendingCmd = null
            pendingStatus = null
            pendingValue = null
            pendingString = null
        }

        val children = function.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val el = child as Element
            when {
                el.tagName.equals("Cmd", ignoreCase = true) -> {
                    if (pendingCmd != null) flush()
                    pendingCmd = textOf(el)
                }
                el.tagName.equals("Status", ignoreCase = true) -> pendingStatus = textOf(el)
                el.tagName.equals("Value", ignoreCase = true) -> pendingValue = textOf(el)
                el.tagName.equals("String", ignoreCase = true) -> pendingString = textOf(el)
            }
        }
        flush()
        return result
    }

    private fun readFile(file: Element): NovatekFileEntry {
        val known = setOf("NAME", "FPATH", "SIZE", "TIME", "TIMECODE", "ATTR")
        val extra = linkedMapOf<String, String>()
        val children = file.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val el = child as Element
            if (known.none { it.equals(el.tagName, ignoreCase = true) }) {
                extra[el.tagName] = textOf(el).orEmpty()
            }
        }
        return NovatekFileEntry(
            name = childText(file, "NAME"),
            fpath = childText(file, "FPATH"),
            size = childText(file, "SIZE"),
            time = childText(file, "TIME"),
            timeCode = childText(file, "TIMECODE"),
            attr = childText(file, "ATTR"),
            extraTags = extra,
        )
    }

    private fun parseFallback(raw: String): NovatekParseResult {
        val commands = mutableListOf<NovatekCmdStatus>()
        val cmdRegex = Regex(
            "<Cmd>\\s*([^<]*)\\s*</Cmd>\\s*(?:<Status>\\s*([^<]*)\\s*</Status>)?",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        cmdRegex.findAll(raw).forEach { match ->
            commands += NovatekCmdStatus(
                cmd = match.groupValues[1].trim().ifBlank { null },
                status = match.groupValues.getOrNull(2)?.trim()?.ifBlank { null },
            )
        }
        val stringMatch = Regex("<String>\\s*([^<]*)\\s*</String>", RegexOption.IGNORE_CASE).find(raw)
        if (stringMatch != null && commands.isNotEmpty()) {
            val last = commands.last()
            commands[commands.lastIndex] = last.copy(stringValue = stringMatch.groupValues[1].trim())
        }

        val files = mutableListOf<NovatekFileEntry>()
        val fileRegex = Regex("<File>(.*?)</File>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        fileRegex.findAll(raw).forEach { match ->
            val block = match.groupValues[1]
            files += NovatekFileEntry(
                name = tagValue(block, "NAME"),
                fpath = tagValue(block, "FPATH"),
                size = tagValue(block, "SIZE"),
                time = tagValue(block, "TIME"),
                timeCode = tagValue(block, "TIMECODE"),
                attr = tagValue(block, "ATTR"),
            )
        }

        val note = when {
            commands.isEmpty() && files.isEmpty() ->
                t("Geen herkenbare Novatek-XML. Ruwe tekst wordt getoond.", "No recognizable Novatek XML. Raw text is shown.")
            else -> t("XML was niet volledig well-formed; defensieve fallback-parser gebruikt.", "XML was not fully well-formed; defensive fallback parser used.")
        }
        return NovatekParseResult(
            wellFormedXml = false,
            rootTag = Regex("<([A-Za-z0-9_]+)", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.get(1),
            commands = commands,
            files = files,
            leftoverText = raw.take(4000),
            parseNote = note,
            raw = raw,
        )
    }

    private fun tagValue(block: String, tag: String): String? {
        val regex = Regex("<$tag>\\s*([^<]*)\\s*</$tag>", RegexOption.IGNORE_CASE)
        return regex.find(block)?.groupValues?.get(1)?.trim()?.ifBlank { null }
    }

    private fun hasChild(element: Element, vararg names: String): Boolean {
        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE) {
                val tag = (child as Element).tagName
                if (names.any { it.equals(tag, ignoreCase = true) }) return true
            }
        }
        return false
    }

    private fun childText(parent: Element, tag: String): String? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE && (child as Element).tagName.equals(tag, ignoreCase = true)) {
                return textOf(child)
            }
        }
        return null
    }

    private fun siblingText(element: Element, tag: String): String? {
        var sibling = element.nextSibling
        while (sibling != null) {
            if (sibling.nodeType == Node.ELEMENT_NODE && (sibling as Element).tagName.equals(tag, ignoreCase = true)) {
                return textOf(sibling)
            }
            if (sibling.nodeType == Node.ELEMENT_NODE && (sibling as Element).tagName.equals("Cmd", ignoreCase = true)) {
                break
            }
            sibling = sibling.nextSibling
        }
        return null
    }

    private fun textOf(node: Node): String? = node.textContent?.trim()?.ifBlank { null }

    private fun t(dutch: String, english: String): String =
        nl.xiro.xplorerv.data.UiCopy.t(dutch, english)
}
