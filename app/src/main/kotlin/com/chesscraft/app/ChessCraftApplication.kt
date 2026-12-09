package com.chesscraft.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Application-wide singletons. Kept tiny and explicit: settings, audio and the shared
 * atlas bitmap. Everything else is created per-screen or per-game.
 */
class ChessCraftApplication : Application() {

    lateinit var settings: SettingsManager
        private set

    lateinit var audioManager: AudioManager
        private set

    val atlas: Atlas by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Atlas(assets) }

    private var atlasBitmapRef: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        // First thing: make fatal crashes inspectable (trace persisted + visible on next launch).
        CrashReporter.install(this)
        settings = SettingsManager(this)
        audioManager = AudioManager(this, settings)
        // Audio loading is asynchronous in SoundPool; kick it off early so the menu is instant.
        audioManager.loadAll()
        audioManager.playMusic()
    }

    /** Shared ARGB_8888 atlas bitmap (decoded once for GL + Canvas consumers). */
    @Synchronized
    fun atlasBitmap(): Bitmap {
        atlasBitmapRef?.let { return it }
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val decoded = assets.open("textures/chesscraft_atlas.png").use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw IllegalStateException("Cannot decode chesscraft_atlas.png")
        atlasBitmapRef = decoded
        return decoded
    }

    fun releaseAtlas() {
        atlasBitmapRef?.recycle()
        atlasBitmapRef = null
    }

    override fun onTerminate() {
        audioManager.release()
        releaseAtlas()
        super.onTerminate()
    }
}
