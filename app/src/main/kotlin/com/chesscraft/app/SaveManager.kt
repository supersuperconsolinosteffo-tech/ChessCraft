package com.chesscraft.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Crash-safe autosave of the in-progress game (UCI move list + mode metadata).
 * Restored through [com.chesscraft.core.chess.ChessGame.restoreFromMoves], which
 * replays against the authoritative rules engine.
 */
class SaveManager(context: Context) {

    enum class Mode { BOT, FRIEND }

    data class SavedGame(
        val mode: Mode,
        val playerColor: com.chesscraft.core.chess.Color,
        val botDifficulty: com.chesscraft.core.ai.BotDifficulty,
        val uciMoves: List<String>,
    )

    private val file = File(context.applicationContext.filesDir, SAVE_FILE)

    fun hasSave(): Boolean = file.exists() && uciMovesFromDisk() != null

    fun save(mode: Mode, playerColor: com.chesscraft.core.chess.Color, botDifficulty: com.chesscraft.core.ai.BotDifficulty, uciMoves: List<String>) {
        try {
            val json = JSONObject().apply {
                put("mode", mode.name)
                put("playerColor", playerColor.name)
                put("botDifficulty", botDifficulty.ordinal)
                put("moves", JSONArray(uciMoves))
                put("savedAt", System.currentTimeMillis())
            }
            val tmp = File(file.parentFile, "$SAVE_FILE.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(json.toString())
                tmp.delete()
            }
        } catch (_: Exception) {
            // autosave is best-effort; never crash the game over persistence
        }
    }

    fun load(): SavedGame? {
        val moves = uciMovesFromDisk() ?: return null
        return try {
            val json = JSONObject(file.readText())
            SavedGame(
                mode = Mode.valueOf(json.getString("mode")),
                playerColor = com.chesscraft.core.chess.Color.valueOf(json.getString("playerColor")),
                botDifficulty = com.chesscraft.core.ai.BotDifficulty.entries.getOrElse(json.optInt("botDifficulty", 1)) { com.chesscraft.core.ai.BotDifficulty.CASUAL },
                uciMoves = moves,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clear() {
        file.delete()
    }

    private fun uciMovesFromDisk(): List<String>? = try {
        if (!file.exists()) null else {
            val json = JSONObject(file.readText())
            val arr = json.getJSONArray("moves")
            List(arr.length()) { arr.getString(it) }
        }
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val SAVE_FILE = "chesscraft_autosave.json"
    }
}
