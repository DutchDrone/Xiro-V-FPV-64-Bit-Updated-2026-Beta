package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.media.DownloadResume
import nl.xiro.xplorerv.media.HttpRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhotoSdSafetyMatrixTest {
    @Test
    fun photoAutoModeSwitchDefaultsOffAndIdlePhotoUses1001() {
        assertFalse(AppSettings.defaults().photoAutoModeSwitch)
        assertEquals(1001, PhotoCapture.command(recording = false, transitioning = false))
        assertEquals(2017, PhotoCapture.command(recording = true, transitioning = false))
        assertEquals(1001, PhotoCapture.command(recording = true, transitioning = true))
        assertFalse(
            PhotoCapture.shouldFallbackTo2017(
                attemptedCmd = 1001,
                recording = false,
                supported = setOf(2017),
                failed = true,
            ),
        )
        assertTrue(
            PhotoCapture.shouldFallbackTo2017(
                attemptedCmd = 1001,
                recording = true,
                supported = setOf(2017),
                failed = true,
            ),
        )
    }

    @Test
    fun formatSdUrlAcceptsOnlyPar1AndRejectsPar0() {
        val url = NovatekUrlBuilder.buildFormatSdUrl("192.168.1.254")
        assertTrue(url.contains("cmd=3010"))
        assertTrue(url.contains("par=1"))
        assertFalse(url.contains("par=0"))
        try {
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3010, par = "0")
            fail("par=0 must be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("par=1"))
        }
        try {
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3010, par = "2")
            fail("par=2 must be rejected")
        } catch (_: IllegalArgumentException) {
        }
        assertEquals(1, NovatekCommands.NOVATEK_FORMAT_SD_PAR)
        assertTrue(SdFormat.succeeded(0))
        assertFalse(SdFormat.succeeded(-1))
        assertFalse(SdFormat.canStart(connected = true, recording = true, busy = false))
    }

    @Test
    fun appSourcesNeverEmitWifiCredentialWritesOrFormatPar0() {
        val roots = listOf(
            File("src/main"),
            File("app/src/main"),
        ).filter { it.exists() }
        assertTrue(roots.isNotEmpty())
        val hits = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml") }.forEach { file ->
                val text = file.readText()
                if (text.contains("cmd=3003") || text.contains("cmd=3004")) {
                    hits += "${file.path}: wifi credential write"
                }
                if (Regex("""3010[^\n]{0,40}par=0""").containsMatchIn(text) ||
                    text.contains("cmd=3010&par=0")
                ) {
                    hits += "${file.path}: format par=0"
                }
            }
        }
        assertTrue(hits.joinToString(), hits.isEmpty())
        val cameraVm = File(roots.first(), "java/nl/xiro/xplorerv/ui/camera/CameraViewModel.kt").readText()
        val cameraUi = File(roots.first(), "java/nl/xiro/xplorerv/ui/camera/CameraScreen.kt").readText()
        val builder = File(roots.first(), "java/nl/xiro/xplorerv/net/NovatekUrlBuilder.kt")
        val builderText = builder.readText()
        assertTrue(cameraVm.contains("forbiddenWifiCredential"))
        assertTrue(cameraUi.contains("forbiddenWifiCredential"))
        assertTrue(builderText.contains("forbiddenWifiCredential"))
        try {
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3003)
            fail("dynamic 3003 send path must be blocked")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("blocked"))
        }
        try {
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3004)
            fail("dynamic 3004 send path must be blocked")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("blocked"))
        }
        assertTrue(builderText.contains("NOVATEK_FORMAT_SD_PAR"))
        assertFalse(builderText.contains("par=0"))
    }

    @Test
    fun streamingFileListParserHandlesLargeAndMalformedCatalogs() {
        val large = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" ?><LIST>""")
            repeat(250) { i ->
                append("<ALLFile><File>")
                append("<NAME>CLIP_%03d.MOV</NAME>".format(i))
                append("<FPATH>A:\\DCIM\\MOVIE\\CLIP_%03d.MOV</FPATH>".format(i))
                append("<SIZE>${1000 + i}</SIZE>")
                append("<TIME>2026/12/25 10:00:00</TIME>")
                append("<ATTR>32</ATTR></File></ALLFile>")
            }
            append("</LIST>")
        }
        val parsed = NovatekFileListParser.parse(ByteArrayInputStream(large.toByteArray()))
        assertTrue(parsed.wellFormed)
        assertEquals(250, parsed.files.size)
        assertEquals("CLIP_000.MOV", parsed.files.first().name)
        assertEquals("CLIP_249.MOV", parsed.files.last().name)

        val malformed = NovatekFileListParser.parse(
            ByteArrayInputStream("<LIST><ALLFile><File><NAME>BROKEN.MOV</NAME>".toByteArray()),
        )
        assertFalse(malformed.wellFormed)
        assertEquals("truncated LIST", malformed.error)
        assertNotEmptyOrError(malformed)

        val empty = NovatekFileListParser.parse(ByteArrayInputStream("<LIST></LIST>".toByteArray()))
        assertTrue(empty.wellFormed)
        assertTrue(empty.files.isEmpty())
    }

    @Test
    fun resumeValidatorsAbortOnEtagChangeRangeMismatchAndZeroByte() {
        val stored = DownloadResume.Validators(etag = "\"v1\"", lastModified = "Fri, 25 Dec 2026 08:00:00 GMT")
        assertEquals(
            DownloadResume.Decision.APPEND,
            DownloadResume.decide(0, 200, null, stored, "\"v1\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.APPEND,
            DownloadResume.decide(
                40,
                206,
                "bytes 40-99/100",
                stored,
                "\"v1\"",
                stored.lastModified,
            ),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(40, 206, "bytes 40-99/100", stored, "\"v2\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(
                40,
                206,
                "bytes 40-99/100",
                stored,
                "\"v1\"",
                "Sat, 26 Dec 2026 08:00:00 GMT",
            ),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(40, 200, null, stored, "\"v1\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(40, 206, "bytes 0-99/100", stored, "\"v1\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.RANGE_NOT_SATISFIABLE,
            DownloadResume.decide(40, 416, null, stored, "\"v1\"", stored.lastModified),
        )
        assertNull(HttpRange.parse("bytes */100"))
        assertNull(HttpRange.parse(null))
        assertTrue(HttpRange.matchesOffset("bytes 0-0/1", 0))
        val zero = HttpRange.parse("bytes 0-0/0")
        assertEquals(0L, zero!!.start)
        assertEquals(0L, zero.total)
    }

    private fun assertNotEmptyOrError(result: NovatekFileListParser.Result) {
        assertTrue(result.error != null || result.files.isNotEmpty() || !result.wellFormed)
    }
}
