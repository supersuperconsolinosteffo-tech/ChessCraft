package com.chesscraft.app

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.util.Log

/**
 * Centralized async audio: one SoundPool for SFX (with overlap protection via
 * per-sound cooldowns) and one looping MediaPlayer for the music bed.
 */
class AudioManager(context: Context, private val settings: SettingsManager) {

    private val appContext = context.applicationContext
    private val soundPool: SoundPool
    private val loaded = HashMap<String, Int>(64)
    private val names = LinkedHashSet<String>()
    private val lastPlayed = HashMap<String, Long>()
    private val minIntervalMs = HashMap<String, Long>()
    private var loadComplete = false
    private var musicPlayer: MediaPlayer? = null
    private var sfxStreamCount = 0

    private val musicResourceName = "chesscraft_music"

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(attrs).build()
        soundPool.setOnLoadCompleteListener { _, _, status ->
            if (status == 0) {
                sfxStreamCount++
                if (sfxStreamCount >= names.size) loadComplete = true
            }
        }
    }

    private val sfxNames: List<String>
        get() = SFX_TABLE.keys.toList()

    fun loadAll() {
        val assetManager = appContext.assets
        for (name in sfxNames) {
            names.add(name)
            minIntervalMs.putIfAbsent(name, COOLDOWN_MS[name] ?: 35L)
            try {
                assetManager.openFd("audio/$name.wav").use { fd ->
                    loaded[name] = soundPool.load(fd.fileDescriptor, fd.startOffset, fd.length, 1)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to load audio/$name.wav: ${t.message}")
            }
        }
    }

    /** Play a named SFX; returns false when skipped by cooldown or not loaded. */
    fun playSfx(name: String): Boolean {
        if (settings.effectiveSfxVolume() <= 0f) return false
        val id = loaded[name] ?: return false
        val now = System.currentTimeMillis()
        val minInterval = minIntervalMs[name] ?: 35L
        val last = lastPlayed[name] ?: 0L
        if (now - last < minInterval) return false
        lastPlayed[name] = now
        val vol = settings.effectiveSfxVolume()
        soundPool.play(id, vol, vol, 1, 0, 1.0f)
        return true
    }

    fun playSfxForEvent(eventName: String): Boolean = playSfx(if (eventName == "move_step") "piece_land" else eventName)

    fun playMusic() {
        val volume = settings.effectiveMusicVolume()
        try {
            if (musicPlayer == null) {
                appContext.assets.openFd("audio/$musicResourceName.wav").use { fd ->
                    val player = MediaPlayer()
                    player.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                    player.isLooping = true
                    player.setOnPreparedListener { it.start() }
                    player.prepareAsync()
                    musicPlayer = player
                }
            }
            musicPlayer?.setVolume(volume, volume)
        } catch (t: Throwable) {
            Log.w(TAG, "Music playback unavailable: ${t.message}")
        }
    }

    fun applyVolumes() {
        musicPlayer?.setVolume(settings.effectiveMusicVolume(), settings.effectiveMusicVolume())
    }

    fun pauseMusic() {
        try {
            musicPlayer?.pause()
        } catch (_: Throwable) { }
    }

    fun resumeMusic() {
        try {
            applyVolumes()
            musicPlayer?.start()
        } catch (_: Throwable) { }
    }

    fun release() {
        try {
            musicPlayer?.stop()
            musicPlayer?.release()
        } catch (_: Throwable) { }
        musicPlayer = null
        soundPool.release()
    }

    companion object {
        private const val TAG = "ChessCraftAudio"

        /** SFX catalogue: name -> human description (synthetic originals, no proprietary audio). */
        val SFX_TABLE: Map<String, String> = linkedMapOf(
            "ui_click" to "Menu/button click",
            "ui_hover" to "Menu hover tick",
            "ui_back" to "Back navigation",
            "ui_error" to "Invalid action buzz",
            "move_step" to "Footstep shuffle",
            "piece_land" to "Piece lands on board",
            "pawn_jump" to "Pawn hop whoosh",
            "spear_lunge" to "Netherite spear thrust",
            "sword_slash" to "Sword slash arc",
            "mace_strike" to "Mace wind-up and slam",
            "jump" to "Jump grunt",
            "bow_draw" to "Bowstring pulled",
            "arrow_launch" to "Arrow release",
            "arrow_impact" to "Arrow impact thud",
            "ender_pearl" to "Ender pearl throw and land",
            "teleport" to "Ender teleport shimmer",
            "wind_charge" to "Wind charge burst",
            "firework_launch" to "Firework rocket launch",
            "elytra_open" to "Elytra wings open",
            "queen_flight" to "Elytra whoosh",
            "heavy_impact" to "Crushing impact",
            "punch" to "Punch hit",
            "promotion" to "Promotion fanfare",
            "check" to "Check alarm",
            "checkmate" to "Checkmate blast",
            "castle" to "Castling whoosh",
            "capture_generic" to "Generic capture thunk",
            "victory" to "Victory fanfare",
            "defeat" to "Defeat motif",
            "draw" to "Draw resolution",
            "game_start" to "Game start horn",
        )

        /** Minimum milliseconds between two plays of the same sound (spam protection). */
        private val COOLDOWN_MS: Map<String, Long> = mapOf(
            "ui_hover" to 45L,
            "move_step" to 90L,
            "pawn_jump" to 120L,
            "spear_lunge" to 150L,
            "piece_land" to 120L,
            "check" to 400L,
        )
    }
}
