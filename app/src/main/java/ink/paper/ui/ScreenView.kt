package ink.paper.ui

/** A screen can refresh clock/status without being rebuilt. */
interface ScreenView {
    fun onTick() {}
}
