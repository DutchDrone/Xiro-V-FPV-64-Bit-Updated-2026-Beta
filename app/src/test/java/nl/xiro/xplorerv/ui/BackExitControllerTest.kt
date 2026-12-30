package nl.xiro.xplorerv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackExitControllerTest {
    @Test
    fun firstPressHintsAndSecondWithinWindowExits() {
        val controller = BackExitController()
        assertEquals(BackExitController.RootBackResult.HINT, controller.onRootBack(1_000L))
        assertEquals(BackExitController.RootBackResult.EXIT, controller.onRootBack(2_500L))
        assertNull(controller.lastPressAtMs)
    }

    @Test
    fun secondPressAfterWindowHintsAgain() {
        val controller = BackExitController()
        assertEquals(BackExitController.RootBackResult.HINT, controller.onRootBack(1_000L))
        assertEquals(BackExitController.RootBackResult.HINT, controller.onRootBack(3_001L))
        assertEquals(3_001L, controller.lastPressAtMs)
    }

    @Test
    fun resetClearsTheExitWindow() {
        val controller = BackExitController()
        controller.onRootBack(1_000L)
        controller.reset()
        assertEquals(BackExitController.RootBackResult.HINT, controller.onRootBack(1_200L))
    }
}
