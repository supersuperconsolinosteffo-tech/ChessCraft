package com.chesscraft.core.anim

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Easing curves for the animation timelines. Every curve maps 0 -> 0 and 1 -> 1 exactly,
 * so skipping an animation (jumping the clock to the end) lands on bit-identical final
 * values as playing it to completion.
 */
fun interface Easing {
    fun ease(t: Float): Float

    companion object {
        val LINEAR = Easing { t -> t }
        val IN_QUAD = Easing { t -> t * t }
        val OUT_QUAD = Easing { t -> t * (2f - t) }
        val IN_OUT_QUAD = Easing { t -> if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) / 2f }
        val IN_CUBIC = Easing { t -> t * t * t }
        val OUT_CUBIC = Easing { t -> 1f - (1f - t) * (1f - t) * (1f - t) }
        val IN_OUT_CUBIC = Easing { t ->
            if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) / 2f
        }
        val IN_QUART = Easing { t -> t * t * t * t }
        val OUT_QUART = Easing { t -> 1f - (1f - t) * (1f - t) * (1f - t) * (1f - t) }
        val IN_OUT_QUART = Easing { t ->
            if (t < 0.5f) 8f * t * t * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) / 2f
        }
        val IN_SINE = Easing { t -> 1f - cos(t * (PI / 2f).toFloat()) }
        val OUT_SINE = Easing { t -> sin(t * (PI / 2f).toFloat()) }
        val IN_OUT_SINE = Easing { t -> -(cos(PI.toFloat() * t) - 1f) / 2f }
        val OUT_BACK = Easing { t ->
            val c1 = 1.70158f
            val c3 = c1 + 1f
            1f + c3 * (t - 1f) * (t - 1f) * (t - 1f) + c1 * (t - 1f) * (t - 1f)
        }
        val OUT_ELASTIC = Easing { t ->
            if (t == 0f || t == 1f) return@Easing t
            val c4 = (2f * PI / 3f).toFloat()
            (1f / pow2(10f * (t - 1f))) * sin((t - 1f) * c4 - (PI / 2f).toFloat()) + 1f
        }

        private fun pow2(x: Float): Float = Math.pow(2.0, x.toDouble()).toFloat()
    }
}
