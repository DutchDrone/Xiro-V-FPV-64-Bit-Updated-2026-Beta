package nl.xiro.xplorerv.firmware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareVersionCompareTest {
    @Test
    fun catalogKeepsVerifiedArchiveValues() {
        val camera = FirmwareReferenceCatalog.reference(FirmwareDevice.CAMERA)
        assertEquals("UG3300_C_FW_4.9.1_150827", camera.latestOfficialVersion)
        assertEquals("attac-UG3300EN_FW_4.9.1_150827.rar", camera.archiveFilename)
        assertEquals("2015-08-27 (build 2015-09-29)", camera.releaseDate)
        assertEquals(
            "https://web.archive.org/web/20220314020656id_/http://storow.xirodrone.com/attac-UG3300EN_FW_4.9.1_150827.rar",
            camera.verifiedUrl,
        )
        assertEquals("Available on Wayback (HTTP 200)", camera.archiveStatusEn)
        assertEquals("Beschikbaar in Wayback", camera.archiveStatusNl)

        val fc = FirmwareReferenceCatalog.reference(FirmwareDevice.FLIGHT_CONTROLLER)
        assertEquals("UA3500_FCU_FW_1.0.0_20160913", fc.latestOfficialVersion)
        assertEquals("UA3500_FCU_FW_1.0.0_20160913.bin", fc.archiveFilename)
        assertEquals("2016-09-13", fc.releaseDate)
        assertNull(fc.verifiedUrl)

        val gimbal = FirmwareReferenceCatalog.reference(FirmwareDevice.GIMBAL)
        assertEquals("UG3300 V_PTZ_FW_1.0.0_20150521", gimbal.latestOfficialVersion)
        assertEquals("UG3300 V_PTZ_FW_1.0.0_20150521.bin", gimbal.archiveFilename)
        assertEquals("2015-05-21", gimbal.releaseDate)

        val extender = FirmwareReferenceCatalog.reference(FirmwareDevice.RANGE_EXTENDER)
        assertNull(extender.latestOfficialVersion)
        assertNull(extender.releaseDate)
        assertEquals("None found in 2015–2020 catalogs", extender.archiveStatusEn)
        assertEquals("Geen in catalogi 2015–2020", extender.archiveStatusNl)
    }

    @Test
    fun cameraTrailingHIsUpToDateAndOlderUnknownStayHonest() {
        assertEquals(
            FirmwareBadge.UP_TO_DATE,
            FirmwareVersionCompare.badgeFor(FirmwareDevice.CAMERA, "UG3300_C_FW_4.9.1_150827_H"),
        )
        assertEquals("Up to date", FirmwareVersionCompare.badgeLabel(FirmwareBadge.UP_TO_DATE, dutch = false))
        assertEquals("Actueel", FirmwareVersionCompare.badgeLabel(FirmwareBadge.UP_TO_DATE, dutch = true))

        assertEquals(
            FirmwareBadge.OLDER,
            FirmwareVersionCompare.badgeFor(FirmwareDevice.FLIGHT_CONTROLLER, "UA3500_FCU_FW_1.0.0_20150710"),
        )
        assertEquals("Older", FirmwareVersionCompare.badgeLabel(FirmwareBadge.OLDER, dutch = false))
        assertEquals("Ouder", FirmwareVersionCompare.badgeLabel(FirmwareBadge.OLDER, dutch = true))

        assertEquals(
            FirmwareBadge.OLDER,
            FirmwareVersionCompare.badgeFor(FirmwareDevice.GIMBAL, "UG3300_PTZ_FW_1.0.0_150519(V)"),
        )

        assertEquals(FirmwareBadge.UNKNOWN, FirmwareVersionCompare.badgeFor(FirmwareDevice.CAMERA, null))
        assertEquals(FirmwareBadge.UNKNOWN, FirmwareVersionCompare.badgeFor(FirmwareDevice.CAMERA, ""))
        assertEquals(FirmwareBadge.UNKNOWN, FirmwareVersionCompare.badgeFor(FirmwareDevice.CAMERA, "   "))
        assertEquals(FirmwareBadge.UNKNOWN, FirmwareVersionCompare.badgeFor(FirmwareDevice.RANGE_EXTENDER, "UI2600"))
        assertEquals("Unknown", FirmwareVersionCompare.badgeLabel(FirmwareBadge.UNKNOWN, dutch = false))
        assertEquals("Onbekend", FirmwareVersionCompare.badgeLabel(FirmwareBadge.UNKNOWN, dutch = true))
        assertTrue(FirmwareReferenceCatalog.assistantFootnote(false).contains("no flashing"))
        assertTrue(FirmwareReferenceCatalog.CAMERA_URL.startsWith("https://web.archive.org/"))
    }
}
