package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovatekUrlBuilderTest {
    @Test
    fun defaultCameraCommandUsesCustomQuery() {
        val url = NovatekUrlBuilder.commandUrl("192.168.1.254", 3014)
        assertEquals("http://192.168.1.254/?custom=1&cmd=3014", url)
    }

    @Test
    fun customIpCmdParAndStrAreEncoded() {
        val url = NovatekUrlBuilder.commandUrl(
            cameraIp = "10.0.0.8",
            cmd = 3001,
            par = "2",
            str = "A:\\DCIM\\PHOTO\\FILE 1.JPG",
        )
        assertTrue(url.startsWith("http://10.0.0.8/?custom=1&cmd=3001&par=2&str="))
        assertTrue(url.contains("FILE%201.JPG"))
        assertTrue(url.contains("%5C") || url.contains("A%3A"))
    }

    @Test
    fun blankOptionalParamsAreOmitted() {
        val url = NovatekUrlBuilder.commandUrl("192.168.1.254", 2001, par = "  ", str = "")
        assertEquals("http://192.168.1.254/?custom=1&cmd=2001", url)
    }

    @Test
    fun fpathConvertsToHttpAndThumbnail() {
        val http = NovatekUrlBuilder.fileHttpUrl(
            "192.168.1.254",
            "A:\\DCIM\\MOVIE\\FILE0001.MOV",
            "FILE0001.MOV",
        )
        assertEquals("http://192.168.1.254/DCIM/MOVIE/FILE0001.MOV", http)
        val thumb = NovatekUrlBuilder.thumbnailUrl(
            "192.168.1.254",
            "A:\\DCIM\\MOVIE\\FILE0001.MOV",
            "FILE0001.MOV",
        )
        assertEquals("http://192.168.1.254/DCIM/MOVIE/FILE0001.MOV?custom=1&cmd=4001", thumb)
        val screennail = NovatekUrlBuilder.thumbnailUrl(
            "192.168.1.254",
            "A:\\DCIM\\MOVIE\\FILE0001.MOV",
            "FILE0001.MOV",
            4002,
        )
        assertEquals("http://192.168.1.254/DCIM/MOVIE/FILE0001.MOV?custom=1&cmd=4002", screennail)
        val photoThumb = NovatekUrlBuilder.thumbnailUrl(
            "192.168.1.254",
            "A:\\DCIM\\PHOTO\\FILE0001.JPG",
            "FILE0001.JPG",
        )
        assertEquals("http://192.168.1.254/DCIM/PHOTO/FILE0001.JPG?custom=1&cmd=4001", photoThumb)
    }

    @Test
    fun rootAndMediaFolders() {
        assertEquals("http://192.168.2.254/", NovatekUrlBuilder.rootUrl("192.168.2.254"))
        assertEquals("http://192.168.2.254/index.htm", NovatekUrlBuilder.indexHtmUrl("192.168.2.254"))
        assertEquals("http://192.168.1.254/DCIM/MOVIE/", NovatekUrlBuilder.movieFolderUrl("192.168.1.254"))
        assertEquals("http://192.168.1.254/DCIM/PHOTO/", NovatekUrlBuilder.photoFolderUrl("192.168.1.254"))
    }

    @Test
    fun dateAndTimeKeepColonsAndDashes() {
        assertEquals(
            "http://192.168.1.254/?custom=1&cmd=3005&str=2026-12-25",
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3005, str = "2026-12-25"),
        )
        assertEquals(
            "http://192.168.1.254/?custom=1&cmd=3006&str=17:10:30",
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3006, str = "17:10:30"),
        )
    }

    @Test
    fun formatSdUrlIsHardcodedToPar1() {
        assertEquals(
            "http://192.168.1.254/?custom=1&cmd=3010&par=1",
            NovatekUrlBuilder.buildFormatSdUrl("192.168.1.254"),
        )
        assertFalse(NovatekUrlBuilder.buildFormatSdUrl("192.168.1.254").contains("par=0"))
    }

    @Test
    fun repeaterVersionUrl() {
        assertEquals(
            "http://192.168.1.3/get_xplorer_4k_zhongji_version.json",
            NovatekUrlBuilder.repeaterVersionUrl("192.168.1.3"),
        )
    }

    @Test
    fun liveSizeAndBitrateUrlsUseParAndStr() {
        assertEquals(
            "http://192.168.1.254/?custom=1&cmd=2010&par=3",
            NovatekCameraWrites.liveSizeUrl("192.168.1.254", "3"),
        )
        assertEquals(
            "http://192.168.1.254/?custom=1&cmd=2014&str=800",
            NovatekCameraWrites.liveBitrateUrl("192.168.1.254", "800"),
        )
        StreamQuickPresets.ALL.forEach { preset ->
            assertEquals(
                "http://192.168.1.254/?custom=1&cmd=2014&str=${preset.liveBitrateKbps}",
                NovatekCameraWrites.liveBitrateUrl("192.168.1.254", preset.liveBitrateKbps),
            )
        }
        assertEquals("188", StreamQuickPresets.RANGE_KBPS)
        assertEquals("375", StreamQuickPresets.BALANCED_KBPS)
        assertEquals("563", StreamQuickPresets.SHARP_KBPS)
        assertEquals(
            "http://192.168.1.254/?custom=1&cmd=2013&str=600",
            NovatekCameraWrites.movieBitrateUrl("192.168.1.254", "600"),
        )
        assertTrue(NovatekCameraWrites.usesStringParam(2013))
        assertTrue(NovatekCameraWrites.usesStringParam(2014))
        assertFalse(NovatekCameraWrites.usesStringParam(2010))
    }
}
