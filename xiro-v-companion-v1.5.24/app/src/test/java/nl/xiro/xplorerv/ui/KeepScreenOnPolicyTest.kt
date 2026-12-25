package nl.xiro.xplorerv.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepScreenOnPolicyTest {
    @Test
    fun keepAwakeOnlyOnFlyForeground() {
        assertTrue(KeepScreenOnPolicy.shouldKeepAwake(0, foreground = true))
        assertFalse(KeepScreenOnPolicy.shouldKeepAwake(0, foreground = false))
        assertFalse(KeepScreenOnPolicy.shouldKeepAwake(1, foreground = true))
        assertFalse(KeepScreenOnPolicy.shouldKeepAwake(3, foreground = true))
    }
}
