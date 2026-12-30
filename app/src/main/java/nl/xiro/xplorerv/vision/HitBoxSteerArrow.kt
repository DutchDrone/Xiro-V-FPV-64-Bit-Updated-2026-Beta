package nl.xiro.xplorerv.vision

/**
 * Visual-only steering hint. Never sends a command.
 * Deadzone is the central 15% of width and height.
 */
object HitBoxSteerArrow {
    const val DEADZONE = 0.15f

    enum class Direction { LEFT, RIGHT, UP, DOWN }

    fun direction(centerX: Float, centerY: Float): Direction? {
        val dx = centerX - 0.5f
        val dy = centerY - 0.5f
        val half = DEADZONE / 2f
        val outX = kotlin.math.abs(dx) > half
        val outY = kotlin.math.abs(dy) > half
        if (!outX && !outY) return null
        return if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
            if (dx < 0f) Direction.LEFT else Direction.RIGHT
        } else {
            if (dy < 0f) Direction.UP else Direction.DOWN
        }
    }

    fun directionFor(box: DetectionBox?): Direction? {
        if (box == null) return null
        val cx = (box.left + box.right) / 2f
        val cy = (box.top + box.bottom) / 2f
        return direction(cx, cy)
    }
}
