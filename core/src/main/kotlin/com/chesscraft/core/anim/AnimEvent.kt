package com.chesscraft.core.anim

enum class ParticleKind {
    /** Cyan/white spear-energy streaks. */
    SPEAR_TRAIL,
    /** Warm arrow-flight streak (bishop). */
    ARROW_TRAIL,
    /** Purple ender-pearl flight sparkle. */
    ENDER_PURPLE,
    /** Purple teleport burst (pearl arrival / rook vanish). */
    TELEPORT_BURST,
    /** White wind-charge air burst. */
    WIND_BURST,
    /** Orange/gold firework flight trail. */
    FIREWORK_TRAIL,
    /** Red/orange firework burst. */
    FIREWORK_BURST,
    /** White-cyan sword slash sparks. */
    SLASH,
    /** Bright orange-white impact flash + debris. */
    IMPACT,
    /** Brown-gray landing dust. */
    DUST,
    /** Grey-white dissolving sprite motes. */
    DISSOLVE,
    /** Golden pillar sparks for promotions. */
    GOLD_PILLAR,
    /** Rainbow confetti for victories/promotions. */
    CONFETTI,
}

/** Strongly typed effects emitted by animation timelines during playback. */
sealed class AnimEvent {
    /** Play a sound effect by asset name (e.g. "sword_slash" -> sword_slash.wav). */
    data class Sound(val name: String, val volume: Float = 1f) : AnimEvent()

    /** Spawn a particle emitter burst at a board-unit position. */
    data class Particles(
        val kind: ParticleKind,
        val x: Float,
        val y: Float,
        val dirX: Float = 0f,
        val dirY: Float = -1f,
        val power: Float = 1f,
    ) : AnimEvent()

    /** Brief board screen shake. */
    data class Shake(val strength: Float, val duration: Float) : AnimEvent()
}
