package com.chesscraft.app

import android.content.Context
import android.content.SharedPreferences
import com.chesscraft.core.ai.BotDifficulty

/**
 * Centralized, synchronous settings store. All keys are namespaced and every read is
 * clamped so a corrupted or hand-edited preference file can never crash the app.
 */
class SettingsManager(context: Context) {

    enum class AnimationSpeed(val label: String, val scale: Float) {
        CINEMATIC("Cinematic", 0.75f),
        NORMAL("Normal", 1.0f),
        FAST("Fast", 1.5f),
        BLINK("Blink", 2.25f);

        companion object {
            fun fromIndex(index: Int): AnimationSpeed = entries.getOrElse(index) { NORMAL }
        }
    }

    enum class AnimationQuality(val label: String, val particleScale: Float) {
        LOW("Low", 0.35f),
        MEDIUM("Medium", 0.65f),
        HIGH("High", 1.0f);

        companion object {
            fun fromIndex(index: Int): AnimationQuality = entries.getOrElse(index) { HIGH }
        }
    }

    enum class Theme(val label: String) {
        OVERWORLD("Overworld"),
        NETHER("Nether"),
        END("The End");

        /** RGB multipliers applied to square sprites, and the clear color behind the board. */
        fun squareTintLight(): FloatArray = when (this) { OVERWORLD -> floatArrayOf(1f, 1f, 1f); NETHER -> floatArrayOf(1.05f, 0.86f, 0.78f); END -> floatArrayOf(0.92f, 0.84f, 1.1f) }
        fun squareTintDark(): FloatArray = when (this) { OVERWORLD -> floatArrayOf(1f, 1f, 1f); NETHER -> floatArrayOf(1.1f, 0.8f, 0.68f); END -> floatArrayOf(0.85f, 0.72f, 1.12f) }
        fun frameTint(): FloatArray = when (this) { OVERWORLD -> floatArrayOf(1f, 1f, 1f); NETHER -> floatArrayOf(1.15f, 0.82f, 0.66f); END -> floatArrayOf(0.88f, 0.78f, 1.2f) }
        fun clearColor(): Int = when (this) { OVERWORLD -> 0xFF0D140D.toInt(); NETHER -> 0xFF160B08.toInt(); END -> 0xFF0C0814.toInt() }

        companion object {
            fun fromIndex(index: Int): Theme = entries.getOrElse(index) { OVERWORLD }
        }
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("chesscraft_settings", Context.MODE_PRIVATE)

    fun masterVolume() = clamp01(prefs.getFloat(KEY_MASTER, 0.8f))
    fun musicVolume() = clamp01(prefs.getFloat(KEY_MUSIC, 0.55f))
    fun sfxVolume() = clamp01(prefs.getFloat(KEY_SFX, 0.9f))

    fun masterMuted() = prefs.getBoolean(KEY_MASTER_MUTE, false)
    fun musicMuted() = prefs.getBoolean(KEY_MUSIC_MUTE, false)
    fun sfxMuted() = prefs.getBoolean(KEY_SFX_MUTE, false)

    fun animationSpeed() = AnimationSpeed.fromIndex(prefs.getInt(KEY_SPEED, AnimationSpeed.NORMAL.ordinal))
    fun animationQuality() = AnimationQuality.fromIndex(prefs.getInt(KEY_QUALITY, AnimationQuality.HIGH.ordinal))
    fun screenShakeEnabled() = prefs.getBoolean(KEY_SHAKE, true)
    fun particlesEnabled() = prefs.getBoolean(KEY_PARTICLES, true)
    fun skipAnimations() = prefs.getBoolean(KEY_SKIP, false)
    fun botDifficulty(): BotDifficulty = BotDifficulty.entries.getOrElse(prefs.getInt(KEY_BOT_DIFFICULTY, BotDifficulty.CASUAL.ordinal)) { BotDifficulty.CASUAL }
    fun theme() = Theme.fromIndex(prefs.getInt(KEY_THEME, Theme.OVERWORLD.ordinal))
    fun moveHints() = prefs.getBoolean(KEY_MOVE_HINTS, true)

    fun setMasterVolume(v: Float) = edit { it.putFloat(KEY_MASTER, clamp01(v)) }
    fun setMusicVolume(v: Float) = edit { it.putFloat(KEY_MUSIC, clamp01(v)) }
    fun setSfxVolume(v: Float) = edit { it.putFloat(KEY_SFX, clamp01(v)) }
    fun setMasterMuted(v: Boolean) = edit { it.putBoolean(KEY_MASTER_MUTE, v) }
    fun setMusicMuted(v: Boolean) = edit { it.putBoolean(KEY_MUSIC_MUTE, v) }
    fun setSfxMuted(v: Boolean) = edit { it.putBoolean(KEY_SFX_MUTE, v) }
    fun setAnimationSpeed(v: AnimationSpeed) = edit { it.putInt(KEY_SPEED, v.ordinal) }
    fun setAnimationQuality(v: AnimationQuality) = edit { it.putInt(KEY_QUALITY, v.ordinal) }
    fun setScreenShakeEnabled(v: Boolean) = edit { it.putBoolean(KEY_SHAKE, v) }
    fun setParticlesEnabled(v: Boolean) = edit { it.putBoolean(KEY_PARTICLES, v) }
    fun setSkipAnimations(v: Boolean) = edit { it.putBoolean(KEY_SKIP, v) }
    fun setBotDifficulty(v: BotDifficulty) = edit { it.putInt(KEY_BOT_DIFFICULTY, v.ordinal) }
    fun setTheme(v: Theme) = edit { it.putInt(KEY_THEME, v.ordinal) }
    fun setMoveHints(v: Boolean) = edit { it.putBoolean(KEY_MOVE_HINTS, v) }

    /** Restore factory defaults (keeps nothing). */
    fun resetAll() {
        prefs.edit().clear().apply()
    }

    fun effectiveMusicVolume() = if (masterMuted() || musicMuted()) 0f else masterVolume() * musicVolume()
    fun effectiveSfxVolume() = if (masterMuted() || sfxMuted()) 0f else masterVolume() * sfxVolume()

    private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
    private inline fun edit(block: (SharedPreferences.Editor) -> Unit) {
        val e = prefs.edit()
        block(e)
        e.apply()
    }

    companion object {
        private const val KEY_MASTER = "master_volume"
        private const val KEY_MUSIC = "music_volume"
        private const val KEY_SFX = "sfx_volume"
        private const val KEY_MASTER_MUTE = "master_muted"
        private const val KEY_MUSIC_MUTE = "music_muted"
        private const val KEY_SFX_MUTE = "sfx_muted"
        private const val KEY_SPEED = "animation_speed"
        private const val KEY_QUALITY = "animation_quality"
        private const val KEY_SHAKE = "screen_shake"
        private const val KEY_PARTICLES = "particles"
        private const val KEY_SKIP = "skip_animations"
        private const val KEY_BOT_DIFFICULTY = "bot_difficulty"
        private const val KEY_THEME = "theme"
        private const val KEY_MOVE_HINTS = "move_hints"
    }
}
