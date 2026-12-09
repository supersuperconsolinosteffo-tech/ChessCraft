package com.chesscraft.app.render

/**
 * Shared camera math for the board view. Board space: 8x8 units, origin top-left,
 * white's first rank at the BOTTOM (rank 0 = a1..h1 displayed near the user).
 * The camera centers on the board and fits the 8.6-unit world into the viewport,
 * letterboxing the remainder with brick background.
 *
 * White is always rendered at the bottom (strict top-down, white-bottom layout).
 */
class BoardCamera {

    /** Half-height of the visible world in board units. */
    var halfH = 5.05f
        private set
    var halfW = halfH
        private set

    /** Camera center in world units (board center, plus shake offsets applied at draw time). */
    var centerX = 4.0f
    var centerY = 4.0f

    var viewportWidth = 1
        private set
    var viewportHeight = 1
        private set

    fun setViewport(width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        // Fit the 10.1-unit-tall world; on wide screens reveal more brick horizontally.
        halfH = 5.05f
        halfW = halfH * aspect
        if (halfW < 4.6f) { // very narrow: fit width instead, allow vertical letterbox
            halfW = 4.6f
            halfH = halfW / aspect
        }
    }

    /** world -> pixel */
    fun worldToScreenX(x: Float): Float = (x - centerX + halfW) / (2f * halfW) * viewportWidth
    fun worldToScreenY(y: Float): Float = (y - centerY + halfH) / (2f * halfH) * viewportHeight

    /** pixel -> world (shake-free; input is locked during animations anyway) */
    fun screenToWorld(px: Float, py: Float): Pair<Float, Float> {
        val x = (px / viewportWidth) * 2f * halfW - halfW + centerX
        val y = (py / viewportHeight) * 2f * halfH - halfH + centerY
        return Pair(x, y)
    }
}
