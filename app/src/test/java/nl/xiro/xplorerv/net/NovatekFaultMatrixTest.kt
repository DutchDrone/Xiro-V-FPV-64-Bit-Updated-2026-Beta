package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

class NovatekFaultMatrixTest {
    @Test
    fun namedNovatekErrorCodesStayNamedAndUnknownStayNumeric() {
        val named = mapOf(
            -1 to "WIFIAPP_RET_NOFILE",
            -2 to "WIFIAPP_RET_EXIF_ERR",
            -3 to "WIFIAPP_RET_NOBUF",
            -4 to "WIFIAPP_RET_FILE_LOCKED",
            -5 to "WIFIAPP_RET_FILE_ERROR",
            -11 to "WIFIAPP_RET_STORAGE_FULL",
            -12 to "WIFIAPP_RET_FOLDER_FULL",
            -13 to "WIFIAPP_RET_FAIL",
            -14 to null,
            -21 to "WIFIAPP_RET_PAR_ERR",
            -256 to "WIFIAPP_RET_CMD_NOTFOUND",
        )
        named.forEach { (code, name) ->
            assertEquals(name, NovatekStatusNames.name(code))
            val formatted = NovatekStatusNames.format(code.toString(), dutch = false)
            if (name == null) {
                assertEquals("Status=$code", formatted)
            } else {
                assertTrue(formatted.contains(name))
                assertTrue(formatted.contains(code.toString()))
            }
        }
        val fileErrorHint = NovatekStatusNames.photoHint("-5", dutch = false)!!
        assertTrue(fileErrorHint.contains("Do not format with par=0"))
        assertFalse(fileErrorHint.contains("cmd=3010&par=0"))
        assertTrue(NovatekStatusNames.photoHint("-13", dutch = true)!!.contains("-13"))
        assertNull(NovatekStatusNames.photoHint("0", dutch = false))
    }

    @Test
    fun malformedTruncatedHtmlAndEmptyBodiesNeverCrashOrInventSuccess() {
        val bodies = listOf(
            null,
            "",
            "   ",
            "<Function><Cmd>1001</Cmd><Status>-5</Status>",
            "<Function><Cmd>2014</Cmd><Status>6</Status>",
            "<html><body>404 not found</body></html>",
            "<html>camera busy</html>",
            "HTTP 500 Internal Server Error",
            "<?xml version=\"1.0\"?><Function><Cmd>3014</Cmd>",
            "<LIST><ALLFile><File><NAME>A.MOV</NAME>",
            "not xml at all",
            "<Function><Cmd></Cmd><Status></Status></Function>",
        )
        bodies.forEach { body ->
            val parsed = NovatekXmlParser.parse(body)
            assertEquals(body.orEmpty(), parsed.raw)
            PhotoCapture.succeeded(
                HttpProbeResult("u", false, 200, body, "text/xml", 12, null),
                parsed.commands.firstOrNull()?.status,
            )
        }
        val html = NovatekXmlParser.parse("<html><body>Camera offline</body></html>")
        assertTrue(html.looksEmpty)
        val empty = NovatekXmlParser.parse("")
        assertFalse(empty.wellFormedXml)
        assertTrue(empty.looksEmpty)
    }

    @Test
    fun httpTimeoutConnectAndServerErrorsAreNeverPhotoSuccess() {
        val cases = listOf(
            HttpProbeResult("u", false, null, null, null, 2000, "timeout"),
            HttpProbeResult("u", false, null, null, null, 40, "ConnectException: failed to connect"),
            HttpProbeResult("u", false, 404, "missing", "text/plain", 8, null),
            HttpProbeResult("u", false, 500, "boom", "text/plain", 8, null),
            HttpProbeResult("u", false, 503, "unavailable", "text/plain", 8, null),
            HttpProbeResult("u", true, 200, "<Function><Cmd>1001</Cmd></Function>", "text/xml", 8, null),
            HttpProbeResult("u", true, 200, "<Function><Cmd>1001</Cmd><Status>-5</Status></Function>", "text/xml", 8, null),
            HttpProbeResult("u", true, 200, "<Function><Cmd>1001</Cmd><Status>-13</Status></Function>", "text/xml", 8, null),
        )
        cases.forEach { result ->
            val status = PhotoModeSwitch.statusOf(result, 1001)
            assertFalse(PhotoCapture.succeeded(result, status))
            val message = PhotoCapture.resultMessage(1001, result, status, dutch = false)
            assertTrue(message.contains("1001"))
            assertFalse(message.contains("OK:"))
        }
        val ok = HttpProbeResult(
            "u",
            true,
            200,
            "<Function><Cmd>1001</Cmd><Status>0</Status></Function>",
            "text/xml",
            8,
            null,
        )
        assertTrue(PhotoCapture.succeeded(ok, "0"))
    }

    @Test
    fun statusSixIsNeverReadAsBitrateFor2013Or2014Or3014() {
        listOf(2013, 2014).forEach { cmd ->
            val statusOnly = """
                <Function>
                  <Cmd>$cmd</Cmd>
                  <Status>6</Status>
                </Function>
            """.trimIndent()
            val parsed = NovatekXmlParser.parse(statusOnly)
            assertNull(BitrateReadback.kbPerSec(parsed, cmd))
            assertEquals("6", MovieResolutionVerify.cmdValue(parsed, cmd))
            assertEquals("6", MovieResolutionVerify.cmdValuePreferValue(parsed, cmd))
            assertEquals("6", parsed.commands.first().status)
            assertNull(parsed.commands.first().stringValue)
            assertNull(parsed.commands.first().value)

            val withString = """
                <Function>
                  <Cmd>$cmd</Cmd>
                  <Status>6</Status>
                  <String>563</String>
                </Function>
            """.trimIndent()
            assertEquals("563", BitrateReadback.kbPerSec(NovatekXmlParser.parse(withString), cmd))

            val withValue = """
                <Function>
                  <Cmd>$cmd</Cmd>
                  <Status>6</Status>
                  <Value>375</Value>
                </Function>
            """.trimIndent()
            assertEquals("375", BitrateReadback.kbPerSec(NovatekXmlParser.parse(withValue), cmd))
        }
        val status3014 = """
            <Function>
              <Cmd>2014</Cmd>
              <Status>6</Status>
              <Cmd>2013</Cmd>
              <Status>6</Status>
            </Function>
        """.trimIndent()
        val parsed3014 = NovatekXmlParser.parse(status3014)
        assertNull(BitrateReadback.kbPerSec(parsed3014, 2014))
        assertNull(BitrateReadback.kbPerSec(parsed3014, 2013))
        assertEquals("6", MovieResolutionVerify.cmdValue(parsed3014, 2014))
    }

    @Test
    fun cmd3002CapabilityFilterDropsUnknownWritesAndKeepsVerifiedList() {
        val xml = buildString {
            append("<Function>")
            VerifiedXplorerV.SUPPORTED_COMMANDS.forEach { append("<Cmd>$it</Cmd>") }
            append("</Function>")
        }
        val ids = NovatekInterpreter.supportedCommandIds(NovatekXmlParser.parse(xml))
        assertEquals(61, ids.size)
        assertFalse(2023 in ids)
        assertFalse(2025 in ids)
        assertTrue(2013 in ids)
        assertTrue(2014 in ids)
        assertTrue(3001 in ids)
        val filtered = ids.toSet()
        assertFalse(VerifiedXplorerV.writeControlEnabled(2023, filtered))
        assertFalse(VerifiedXplorerV.writeControlEnabled(2014, setOf(1001, 3014)))
        assertTrue(VerifiedXplorerV.writeControlEnabled(2014, filtered))
        val empty = NovatekInterpreter.supportedCommandIds(NovatekXmlParser.parse("<html>nope</html>"))
        assertTrue(empty.isEmpty())
    }
}

@RunWith(Parameterized::class)
class NovatekErrorCodePhotoMatrixTest(
    private val status: String,
) {
    @Test
    fun photoNeverSucceedsOnNegativeNovatekStatus() {
        val xml = "<Function><Cmd>1001</Cmd><Status>$status</Status></Function>"
        val result = HttpProbeResult("u", true, 200, xml, "text/xml", 5, null)
        val parsed = PhotoModeSwitch.statusOf(result, 1001)
        assertEquals(status, parsed)
        if (status.toInt() < 0) {
            assertFalse(PhotoCapture.succeeded(result, parsed))
            assertTrue(PhotoCapture.resultMessage(1001, result, parsed, dutch = false).contains("rejected"))
        } else {
            assertTrue(PhotoCapture.succeeded(result, parsed))
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "status={0}")
        fun codes(): List<Array<String>> =
            listOf("-1", "-2", "-3", "-4", "-5", "-11", "-12", "-13", "-14", "-21", "-256", "0", "1")
                .map { arrayOf(it) }
    }
}
