package nl.xiro.xplorerv.ui

object KeepScreenOnPolicy {
    const val FLY_TAB = 0

    fun shouldKeepAwake(tab: Int, foreground: Boolean): Boolean {
        return tab == FLY_TAB && foreground
    }
}
