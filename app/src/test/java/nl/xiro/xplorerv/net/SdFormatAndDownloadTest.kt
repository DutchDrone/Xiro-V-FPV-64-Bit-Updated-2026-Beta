package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.media.MediaStoreSaver
import nl.xiro.xplorerv.media.SdFileFilter
import nl.xiro.xplorerv.media.SdFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SdFormatAndDownloadTest {
    @Test
    fun buildFormatSdUrlAlwaysUsesPar1AndNeverPar0() {
        val url = NovatekUrlBuilder.buildFormatSdUrl("192.168.1.254")
        assertEquals("http://192.168.1.254/?custom=1&cmd=3010&par=1", url)
        assertFalse(url.contains("par=0"))
        assertEquals(1, NovatekCommands.NOVATEK_FORMAT_SD_PAR)
        assertEquals(url, NovatekUrlBuilder.commandUrl("192.168.1.254", 3010))
        try {
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3010, par = "0")
            fail("par=0 must be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("par=1"))
        }
        try {
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3010, par = "2")
            fail("custom par must be rejected")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun formatIsBlockedWhenDisconnectedRecordingOrBusy() {
        assertTrue(SdFormat.canStart(connected = true, recording = false, busy = false))
        assertFalse(SdFormat.canStart(connected = false, recording = false, busy = false))
        assertFalse(SdFormat.canStart(connected = true, recording = true, busy = false))
        assertFalse(SdFormat.canStart(connected = true, recording = false, busy = true))
        assertTrue(SdFormat.recordingFromStatus(listOf("2016=12")))
        assertFalse(SdFormat.recordingFromStatus(listOf("2016=0")))
        assertTrue(SdFormat.recordingFromStatus(emptyList(), recordingGuess = true))
        assertFalse(SdFormat.recordingFromStatus(listOf("2016=0"), recordingGuess = true))
        assertEquals(0, SdFormat.parseStatus("<Function><Cmd>3010</Cmd><Status>0</Status></Function>"))
        assertEquals(-5, SdFormat.parseStatus("<Function><Cmd>3010</Cmd><Status>-5</Status></Function>"))
        assertTrue(SdFormat.succeeded(0))
        assertFalse(SdFormat.succeeded(-1))
        assertFalse(SdFormat.succeeded(null))
        assertEquals(30_000, SdFormat.TIMEOUT_MS)
    }

    @Test
    fun fileFiltersCountsSizesAndGalleryPaths() {
        val files = listOf(
            NovatekFileEntry("CLIP.MOV", "A:\\DCIM\\MOVIE\\CLIP.MOV", "351035857", "2014/01/01 00:05:36", null, "32"),
            NovatekFileEntry("SHOT.JPG", "A:\\DCIM\\PHOTO\\SHOT.JPG", "2048000", "2014/01/01 00:06:00", null, "32"),
            NovatekFileEntry("CLIP.MP4", "A:\\DCIM\\MOVIE\\CLIP.MP4", "1000", "2014/01/01 00:07:00", null, "32"),
        )
        assertEquals(Triple(3, 2, 1), SdFiles.counts(files))
        assertEquals(2, files.count { SdFiles.matches(it, SdFileFilter.VIDEOS) })
        assertEquals(1, files.count { SdFiles.matches(it, SdFileFilter.PHOTOS) })
        assertEquals("334.77 MB", SdFiles.sizeMbLabel("351035857", dutch = false))
        val progress = SdFiles.progressLabel(1_048_576, 2_097_152, 512_000, dutch = false)
        assertTrue(progress.contains("1.00 MB"))
        assertTrue(progress.contains("2.00 MB"))
        assertTrue(progress.contains("50%"))
        assertTrue(progress.contains("KB/s") || progress.contains("MB/s"))
        assertTrue(progress.contains("~2s"))
        assertEquals("1.00 / 2.00 MB", SdFiles.pausedLabel(1_048_576, 2_097_152, dutch = false))
        assertEquals("Movies/XIRO V", MediaStoreSaver.relativePath("CLIP.MOV"))
        assertEquals("Pictures/XIRO V", MediaStoreSaver.relativePath("SHOT.JPG"))
        assertEquals("video/quicktime", MediaStoreSaver.mimeType("CLIP.MOV"))
        assertEquals("image/jpeg", MediaStoreSaver.mimeType("SHOT.JPG"))
    }
}
