package com.chesscraft.core.anim

import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic camera-shake controller. Strength is measured in board units; the offset
 * decays quadratically and uses layered sines so it never looks mechanical. Disabled
 * via settings with zero behavioral change to the chess state.
 */
class ScreenShake(var enabled: Boolean = true) {

    var amplitude: Float = 0f
        private set

    var offsetX: Float = 0f
        private set

    var offsetY: Float = 0f
        private set

    private var duration: Float = 0f
    private var elapsed: Float = 0f

    fun shake(strength: Float, durationSeconds: Float) {
        if (!enabled || strength <= 0f || durationSeconds <= 0f) return
        // Strongest source wins; a new weaker shake never restarts a big one.
        if (strength >= amplitude || !isShaking()) {
            amplitude = strength
            duration = durationSeconds
            elapsed = 0f
        }
    }

    fun update(dt: Float) {
        if (!isShaking()) {
            offsetX = 0f
            offsetY = 0f
            amplitude = 0f
            return
        }
        elapsed += dt
        val progress = (elapsed / duration).coerceIn(0f, 1f)
        val decay = (1f - progress) * (1f - progress)
        val t = elapsed * 41f
        offsetX = amplitude * decay * (sin(t * 1.7f) * 0.62f + sin(t * 3.3f + 1.3f) * 0.38f)
        offsetY = amplitude * decay * (cos(t * 2.2f + 0.7f) * 0.62f + sin(t * 3.8f + 2.1f) * 0.38f)
        if (elapsed >= duration) {
            offsetX = 0f
            offsetY = 0f
            amplitude = 0f
        }
    }

    fun isShaking(): Boolean = elapsed < duration && duration > 0f

    fun reset() {
        amplitude = 0f
        duration = 0f
        elapsed = 0f
        offsetX = 0f
        offsetY = 0f
    }
}
