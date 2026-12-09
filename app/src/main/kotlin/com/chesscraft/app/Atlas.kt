package com.chesscraft.app

import android.content.res.AssetManager
import org.json.JSONObject

/**
 * Metadata for the packed sprite atlas (chesscraft_atlas.png + .json).
 * Region names match the JSON keys; coordinates are in atlas pixels, origin top-left.
 */
class Atlas(assetManager: AssetManager) {

    data class Region(val name: String, val x: Int, val y: Int, val w: Int, val h: Int) {
        val u0: Float get() = x / ATLAS_WIDTH.toFloat()
        val v0: Float get() = y / ATLAS_HEIGHT.toFloat()
        val u1: Float get() = (x + w) / ATLAS_WIDTH.toFloat()
        val v1: Float get() = (y + h) / ATLAS_HEIGHT.toFloat()
    }

    val regions: Map<String, Region>

    init {
        val text = assetManager.open("textures/chesscraft_atlas.json").use { String(it.readBytes()) }
        val json = JSONObject(text)
        val out = HashMap<String, Region>(128)
        val reg = json.getJSONObject("regions")
        for (key in reg.keys()) {
            val r = reg.getJSONObject(key)
            out[key] = Region(key, r.getInt("x"), r.getInt("y"), r.getInt("w"), r.getInt("h"))
        }
        regions = out
    }

    fun region(name: String): Region =
        regions[name] ?: throw IllegalArgumentException("Atlas region '$name' not found")

    fun has(name: String): Boolean = regions.containsKey(name)

    companion object {
        const val ATLAS_WIDTH = 1024
        const val ATLAS_HEIGHT = 512
        const val ATLAS_PNG = "textures/chesscraft_atlas.png"
    }
}
