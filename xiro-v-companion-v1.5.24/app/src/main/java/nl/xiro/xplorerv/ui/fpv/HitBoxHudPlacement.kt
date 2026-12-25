package nl.xiro.xplorerv.ui.fpv

import android.content.res.Configuration

/**
 * Portrait keeps the HitBox status chip in the dedicated slot under the top HUD.
 * Landscape / wide screens have room to park that chip in the top telemetry FlowRow.
 */
object HitBoxHudPlacement {
    fun inTopTelemetryBar(
        orientation: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Boolean {
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        if (orientation == Configuration.ORIENTATION_PORTRAIT) return false
        return screenWidthDp > screenHeightDp
    }
}
