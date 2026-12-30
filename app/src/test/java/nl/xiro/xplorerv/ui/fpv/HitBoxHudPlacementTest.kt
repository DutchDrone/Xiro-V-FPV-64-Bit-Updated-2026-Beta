package nl.xiro.xplorerv.ui.fpv

import android.content.res.Configuration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HitBoxHudPlacementTest {
    @Test
    fun portraitKeepsDedicatedSlotAndLandscapeUsesTopBar() {
        assertFalse(
            HitBoxHudPlacement.inTopTelemetryBar(
                orientation = Configuration.ORIENTATION_PORTRAIT,
                screenWidthDp = 411,
                screenHeightDp = 891,
            ),
        )
        assertTrue(
            HitBoxHudPlacement.inTopTelemetryBar(
                orientation = Configuration.ORIENTATION_LANDSCAPE,
                screenWidthDp = 891,
                screenHeightDp = 411,
            ),
        )
        assertTrue(
            HitBoxHudPlacement.inTopTelemetryBar(
                orientation = Configuration.ORIENTATION_UNDEFINED,
                screenWidthDp = 891,
                screenHeightDp = 411,
            ),
        )
        assertFalse(
            HitBoxHudPlacement.inTopTelemetryBar(
                orientation = Configuration.ORIENTATION_UNDEFINED,
                screenWidthDp = 411,
                screenHeightDp = 891,
            ),
        )
    }
}
