package com.chesscraft.core.anim

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class ParticleShape { PIXEL, STAR, PUFF }

/**
 * A pooled particle. All state is primitive; particles are recycled in place with zero
 * allocation during gameplay.
 */
class Particle {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var life: Float = 0f
    var maxLife: Float = 1f
    var size: Float = 0.1f
    var endSize: Float = 0.02f
    var gravity: Float = 0f
    var drag: Float = 0f
    var r: Float = 1f
    var g: Float = 1f
    var b: Float = 1f
    var startAlpha: Float = 1f
    var endAlpha: Float = 0f
    var shape: ParticleShape = ParticleShape.PIXEL
    var spin: Float = 0f

    /** 0..1 life fraction remaining. */
    val lifeFraction: Float get() = if (maxLife <= 0f) 0f else (life / maxLife).coerceIn(0f, 1f)

    fun sizeAtLife(): Float = endSize + (size - endSize) * lifeFraction

    fun alphaAtLife(): Float = endAlpha + (startAlpha - endAlpha) * lifeFraction
}

/**
 * Fixed-capacity particle pool. [emit] writes into dead slots; when the pool is full the
 * oldest-slot policy clamps spawning rather than allocating. [quality] (0..1) scales
 * emission counts for the animation-quality setting.
 */
class ParticleSystem(val capacity: Int = 512) {

    private val particles: Array<Particle> = Array(capacity) { Particle() }

    var activeCount: Int = 0
        private set

    var quality: Float = 1f

    /** Spawn a burst of [kind] particles at ([x], [y]). dirX/dirY is a hint for directional emitters. */
    fun emit(kind: ParticleKind, x: Float, y: Float, dirX: Float = 0f, dirY: Float = -1f, power: Float = 1f) {
        val rng = POOL_RANDOM
        when (kind) {
            ParticleKind.SPEAR_TRAIL -> burst(x, y, count(10, 14), 1.6f * power, 0.35f, 0.42f, 0.16f, 0.05f, 0f, 3.2f, ParticleShape.PIXEL) {
                Triple(0.55f + rng.nextFloat() * 0.35f, 0.95f + rng.nextFloat() * 0.05f, 1f)
            }
            ParticleKind.ARROW_TRAIL -> burst(x, y, count(5, 8), 0.9f * power, 0.28f, 0.3f, 0.12f, 0.04f, 0f, 4f, ParticleShape.PIXEL) {
                Triple(0.88f, 0.8f - rng.nextFloat() * 0.15f, 0.62f)
            }
            ParticleKind.ENDER_PURPLE -> burst(x, y, count(6, 9), 1.15f * power, 0.45f, 0.45f, 0.13f, 0.03f, 0.6f, 2.2f, ParticleShape.PIXEL) {
                Triple(0.62f + rng.nextFloat() * 0.3f, 0.35f + rng.nextFloat() * 0.25f, 0.9f + rng.nextFloat() * 0.1f)
            }
            ParticleKind.TELEPORT_BURST -> ring(x, y, count(16, 24), 2.1f * power, 0.62f, 0.3f, 0.92f, 0.6f, 0.8f, ParticleShape.STAR)
            ParticleKind.WIND_BURST -> ring(x, y, count(12, 18), 2.4f * power, 0.95f, 0.97f, 1f, 0.5f, 0.7f, ParticleShape.PUFF)
            ParticleKind.FIREWORK_TRAIL -> burst(x, y, count(4, 7), 0.55f * power, 0.32f, 0.32f, 0.1f, 0.02f, 1.4f, 2.6f, ParticleShape.STAR) {
                if (rng.nextBoolean()) Triple(1f, 0.78f, 0.28f) else Triple(1f, 0.42f, 0.18f)
            }
            ParticleKind.FIREWORK_BURST -> ring(x, y, count(18, 26), 2.9f * power, 1f, 0.62f, 0.25f, 0.55f, 0.65f, ParticleShape.STAR)
            ParticleKind.SLASH -> slash(x, y, dirX, dirY, power)
            ParticleKind.IMPACT -> impact(x, y, power)
            ParticleKind.DUST -> burst(x, y, count(6, 9), 1.15f * power, 0.4f, 0.4f, 0.2f, 0.05f, 2.4f, 3f, ParticleShape.PUFF) {
                val v = 0.52f + rng.nextFloat() * 0.18f
                Triple(v + 0.1f, v + 0.02f, v - 0.08f)
            }
            ParticleKind.DISSOLVE -> burst(x, y, count(12, 16), 1.5f * power, 0.55f, 0.35f, 0.11f, 0.03f, 1.1f, 2.4f, ParticleShape.PIXEL) {
                val v = 0.72f + rng.nextFloat() * 0.28f
                Triple(v, v, v + 0.02f)
            }
            ParticleKind.GOLD_PILLAR -> pillar(x, y, power)
            ParticleKind.CONFETTI -> confetti(x, y, power)
        }
    }

    fun update(dt: Float) {
        var active = 0
        for (p in particles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            active++
            p.vy += p.gravity * dt
            if (p.drag > 0f) {
                val factor = 1f - (p.drag * dt).coerceAtMost(0.9f)
                p.vx *= factor
                p.vy *= factor
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.spin += dt
        }
        activeCount = active
    }

    fun clear() {
        for (p in particles) p.active = false
        activeCount = 0
    }

    fun forEach(visitor: (Particle) -> Unit) {
        for (p in particles) if (p.active) visitor(p)
    }

    // ------------------------------------------------------------------ emitters

    private fun count(min: Int, max: Int): Int =
        (min + (max - min) * quality).toInt().coerceAtLeast(1)

    private fun spawn(init: Particle.() -> Unit) {
        for (p in particles) {
            if (p.active) continue
            p.active = true
            p.spin = 0f
            init(p)
            return
        }
        // Pool exhausted: silently drop. Callers should size capacity for the workload.
    }

    private fun burst(
        x: Float, y: Float, n: Int,
        speed: Float, lifeMin: Float, lifeMax: Float, sizeMin: Float, sizeMax: Float,
        gravity: Float, drag: Float, shape: ParticleShape,
        color: () -> Triple<Float, Float, Float>,
    ) {
        for (i in 0 until n) {
            val angle = POOL_RANDOM.nextFloat() * (2f * Math.PI).toFloat()
            val magnitude = (0.35f + POOL_RANDOM.nextFloat() * 0.65f) * speed
            val (r, g, b) = color()
            spawn {
                this.x = x; this.y = y
                vx = cos(angle) * magnitude
                vy = sin(angle) * magnitude
                life = lifeMin + POOL_RANDOM.nextFloat() * (lifeMax - lifeMin)
                maxLife = life
                size = sizeMin + POOL_RANDOM.nextFloat() * (sizeMax - sizeMin)
                endSize = size * 0.3f
                this.gravity = gravity
                this.drag = drag
                this.r = r; this.g = g; this.b = b
                this.shape = shape
                startAlpha = 1f
                endAlpha = 0f
            }
        }
    }

    private fun ring(
        x: Float, y: Float, n: Int, speed: Float,
        r: Float, g: Float, b: Float, lifeMin: Float, lifeMax: Float,
        shape: ParticleShape,
    ) {
        for (i in 0 until n) {
            val angle = (i.toFloat() / n) * (2f * Math.PI).toFloat() + POOL_RANDOM.nextFloat() * 0.3f
            val magnitude = (0.6f + POOL_RANDOM.nextFloat() * 0.4f) * speed
            spawn {
                this.x = x; this.y = y
                vx = cos(angle) * magnitude
                vy = sin(angle) * magnitude
                life = lifeMin + POOL_RANDOM.nextFloat() * (lifeMax - lifeMin)
                maxLife = life
                size = 0.09f + POOL_RANDOM.nextFloat() * 0.07f
                endSize = 0.02f
                gravity = 0.7f
                drag = 2.4f
                this.r = r * (0.75f + POOL_RANDOM.nextFloat() * 0.25f)
                this.g = g * (0.75f + POOL_RANDOM.nextFloat() * 0.25f)
                this.b = b * (0.75f + POOL_RANDOM.nextFloat() * 0.25f)
                this.shape = shape
                startAlpha = 1f
                endAlpha = 0f
            }
        }
    }

    private fun slash(x: Float, y: Float, dirX: Float, dirY: Float, power: Float) {
        var len = sqrt(dirX * dirX + dirY * dirY)
        if (len < 0.01f) len = 1f
        val nx = dirX / len
        val ny = dirY / len
        val count = count(8, 12)
        for (i in 0 until count) {
            val spread = (i.toFloat() / (count - 1) - 0.5f) * 1.9f
            val perpX = -ny * spread
            val perpY = nx * spread
            val speed = (2.6f + POOL_RANDOM.nextFloat() * 1.6f) * power
            spawn {
                this.x = x + perpX * 0.2f
                this.y = y + perpY * 0.2f
                vx = nx * speed + perpX * 1.4f
                vy = ny * speed + perpY * 1.4f
                life = 0.28f + POOL_RANDOM.nextFloat() * 0.2f
                maxLife = life
                size = 0.1f + POOL_RANDOM.nextFloat() * 0.08f
                endSize = 0.03f
                gravity = 1.2f
                drag = 3.4f
                r = 0.75f + POOL_RANDOM.nextFloat() * 0.25f
                g = 1f
                b = 1f
                shape = ParticleShape.PIXEL
                startAlpha = 1f
                endAlpha = 0f
            }
        }
        val flashCount = count(2, 3)
        for (i in 0 until flashCount) {
            spawn {
                this.x = x; this.y = y
                vx = 0f; vy = 0f
                life = 0.22f
                maxLife = life
                size = 0.34f
                endSize = 0.5f
                gravity = 0f
                drag = 0f
                r = 1f; g = 1f; b = 1f
                shape = ParticleShape.STAR
                startAlpha = 0.95f
                endAlpha = 0f
            }
        }
    }

    private fun impact(x: Float, y: Float, power: Float) {
        // Central flash
        spawn {
            this.x = x; this.y = y
            vx = 0f; vy = 0f
            life = 0.25f
            maxLife = life
            size = 0.42f * power
            endSize = 0.62f * power
            gravity = 0f; drag = 0f
            r = 1f; g = 0.92f; b = 0.62f
            shape = ParticleShape.STAR
            startAlpha = 1f
            endAlpha = 0f
        }
        // Debris
        val debris = count(8, 14)
        for (i in 0 until debris) {
            val angle = POOL_RANDOM.nextFloat() * (2f * Math.PI).toFloat()
            val speed = (1.6f + POOL_RANDOM.nextFloat() * 2.4f) * power
            spawn {
                this.x = x; this.y = y
                vx = cos(angle) * speed
                vy = sin(angle) * speed * 0.8f - 0.6f
                life = 0.35f + POOL_RANDOM.nextFloat() * 0.3f
                maxLife = life
                size = 0.08f + POOL_RANDOM.nextFloat() * 0.08f
                endSize = 0.02f
                gravity = 5.2f
                drag = 1.6f
                r = 0.95f + POOL_RANDOM.nextFloat() * 0.05f
                g = 0.55f + POOL_RANDOM.nextFloat() * 0.35f
                b = 0.2f + POOL_RANDOM.nextFloat() * 0.3f
                shape = ParticleShape.PIXEL
                startAlpha = 1f
                endAlpha = 0f
            }
        }
    }

    private fun pillar(x: Float, y: Float, power: Float) {
        val n = count(14, 22)
        for (i in 0 until n) {
            val offsetX = (POOL_RANDOM.nextFloat() - 0.5f) * 0.35f
            spawn {
                this.x = x + offsetX
                this.y = y + (POOL_RANDOM.nextFloat() - 0.5f) * 0.2f
                vx = (POOL_RANDOM.nextFloat() - 0.5f) * 0.5f
                vy = -(1.8f + POOL_RANDOM.nextFloat() * 1.6f) * power
                life = 0.5f + POOL_RANDOM.nextFloat() * 0.35f
                maxLife = life
                size = 0.09f + POOL_RANDOM.nextFloat() * 0.07f
                endSize = 0.02f
                gravity = -0.6f // golden sparks rise
                drag = 1.1f
                r = 1f
                g = 0.85f + POOL_RANDOM.nextFloat() * 0.15f
                b = 0.3f + POOL_RANDOM.nextFloat() * 0.3f
                shape = ParticleShape.STAR
                startAlpha = 1f
                endAlpha = 0f
            }
        }
    }

    private fun confetti(x: Float, y: Float, power: Float) {
        val n = count(18, 28)
        val palette = arrayOf(
            floatArrayOf(0.92f, 0.25f, 0.25f),
            floatArrayOf(0.25f, 0.72f, 0.95f),
            floatArrayOf(0.98f, 0.85f, 0.3f),
            floatArrayOf(0.35f, 0.85f, 0.45f),
            floatArrayOf(0.8f, 0.45f, 0.95f),
        )
        for (i in 0 until n) {
            val angle = POOL_RANDOM.nextFloat() * (2f * Math.PI).toFloat()
            val speed = (1.1f + POOL_RANDOM.nextFloat() * 1.9f) * power
            val color = palette[POOL_RANDOM.nextInt(palette.size)]
            spawn {
                this.x = x; this.y = y
                vx = cos(angle) * speed
                vy = sin(angle) * speed - 1f
                life = 0.6f + POOL_RANDOM.nextFloat() * 0.4f
                maxLife = life
                size = 0.08f + POOL_RANDOM.nextFloat() * 0.05f
                endSize = 0.05f
                gravity = 3.4f
                drag = 1.8f
                r = color[0]; g = color[1]; b = color[2]
                shape = ParticleShape.PIXEL
                startAlpha = 1f
                endAlpha = 0f
            }
        }
    }

    private companion object {
        /** Shared RNG — particles are cosmetic, determinism of the chess state is unaffected. */
        val POOL_RANDOM = Random(0x9E37)
    }
}
