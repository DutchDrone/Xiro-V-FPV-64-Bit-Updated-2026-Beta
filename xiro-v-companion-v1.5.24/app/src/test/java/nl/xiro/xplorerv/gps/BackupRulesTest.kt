package nl.xiro.xplorerv.gps

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BackupRulesTest {
    @Test
    fun backupXmlExcludesEncryptedGpsAndFlightLog() {
        val backup = readFirst("src/main/res/xml/backup_rules.xml", "app/src/main/res/xml/backup_rules.xml")
        val extraction = readFirst("src/main/res/xml/data_extraction_rules.xml", "app/src/main/res/xml/data_extraction_rules.xml")
        val manifest = readFirst("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
        listOf(backup, extraction).forEach { xml ->
            assertTrue(xml.contains("encrypted_gps.bin"))
            assertTrue(xml.contains("flight_log.json"))
            assertTrue(xml.contains("exclude"))
        }
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""))
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
    }

    private fun readFirst(vararg paths: String): String {
        val file = paths.map(::File).firstOrNull { it.isFile }
            ?: error("missing ${paths.joinToString()}")
        return file.readText()
    }
}
