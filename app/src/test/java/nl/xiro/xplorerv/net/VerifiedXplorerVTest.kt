package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerifiedXplorerVTest {
    @Test
    fun realCmd3002ListHas61CommandsWithout2023Or2025() {
        assertEquals(61, VerifiedXplorerV.SUPPORTED_COMMANDS.size)
        assertEquals(61, VerifiedXplorerV.SUPPORTED_COMMANDS.toSet().size)
        assertFalse(2023 in VerifiedXplorerV.SUPPORTED_COMMANDS)
        assertFalse(2025 in VerifiedXplorerV.SUPPORTED_COMMANDS)
        assertTrue(2013 in VerifiedXplorerV.SUPPORTED_COMMANDS)
        assertEquals("UG3300_C_FW_4.9.1_150827_H", VerifiedXplorerV.FIRMWARE)
    }

    @Test
    fun writeControlsFor2023And2025StayDisabledUntilFirmwareListsThem() {
        val verified = VerifiedXplorerV.SUPPORTED_COMMANDS.toSet()
        assertFalse(VerifiedXplorerV.writeControlEnabled(2023, verified))
        assertFalse(VerifiedXplorerV.writeControlEnabled(2025, verified))
        assertFalse(VerifiedXplorerV.writeControlEnabled(2023, null))
        assertTrue(VerifiedXplorerV.writeControlEnabled(2002, verified))
        assertTrue(VerifiedXplorerV.writeControlEnabled(2010, verified))
        assertTrue(VerifiedXplorerV.writeControlEnabled(2013, verified))
        assertTrue(VerifiedXplorerV.writeControlEnabled(2014, verified))
        assertFalse(VerifiedXplorerV.writeControlEnabled(2010, setOf(1001, 3014)))
        val note = NovatekInterpreter.unsupportedWriteNote(2023, verified)
        assertTrue(note!!.contains("uitgeschakeld"))
        assertTrue(note.contains("UG3300_C_FW_4.9.1_150827_H"))
    }
}
