package com.chesscraft.core.anim

/**
 * A drawable sprite entity owned by an [AnimationTimeline]. Positions are in board
 * units (1 unit = one square); height is the visual altitude above the board used for
 * shadow and scale illusions. The renderer maps [sprite] to an atlas region.
 */
class AnimatedSprite(
    val id: String,
    var sprite: String,
    var x: Float,
    var y: Float,
) {
    var scaleX: Float = 1f
    var scaleY: Float = 1f
    /** Clockwise rotation in degrees. Top-down "spin" uses this for flat rotation. */
    var rotation: Float = 0f
    var alpha: Float = 1f
    /** Altitude above the board in board units. */
    var height: Float = 0f
    var visible: Boolean = true
    var flipX: Boolean = false

    fun snapshot(): String = buildString {
        append(id).append('[').append(sprite).append("] x=").append(fmt(x))
            .append(" y=").append(fmt(y))
            .append(" sx=").append(fmt(scaleX)).append(" sy=").append(fmt(scaleY))
            .append(" rot=").append(fmt(rotation))
            .append(" a=").append(fmt(alpha)).append(" h=").append(fmt(height))
            .append(" vis=").append(visible).append(" flip=").append(flipX)
    }

    private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.4f", v)
}
