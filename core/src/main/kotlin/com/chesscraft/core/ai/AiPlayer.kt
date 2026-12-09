package com.chesscraft.core.ai

import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.MoveGenerator

/**
 * The four BOT strength levels exposed in the UI. Depth and time limits meaningfully
 * change playing strength; NOVICE also makes occasional random moves.
 */
enum class BotDifficulty(
    val displayName: String,
    val description: String,
    val searchDepth: Int,
    val timeLimitMs: Long,
    val randomMoveChance: Float,
) {
    NOVICE("Novice", "A relaxed sparring partner. Sometimes blunders.", 1, 300L, 0.28f),
    CASUAL("Casual", "Plays sensibly and grabs hanging pieces.", 2, 600L, 0f),
    ADVANCED("Advanced", "Plans tactical sequences several moves ahead.", 3, 1_200L, 0f),
    MASTER("Master", "Calculates deeply and rarely goes wrong.", 5, 2_500L, 0f);

    companion object {
        val DEFAULT = CASUAL
        fun fromName(name: String?): BotDifficulty =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Local AI opponent. Runs fully offline on the device. Deterministic when constructed
 * with a seed (used by tests); the app seeds with the wall clock.
 */
class AiPlayer(seed: Long = System.nanoTime()) {

    private val random = java.util.Random(seed)

    /** Choose a move for the side to move (thread-safe: searches the passed position). */
    fun chooseMove(position: com.chesscraft.core.chess.Position, difficulty: BotDifficulty): Move? {
        val legal = MoveGenerator.legalMoves(position)
        if (legal.isEmpty()) return null

        if (difficulty.randomMoveChance > 0f && random.nextFloat() < difficulty.randomMoveChance) {
            return legal[random.nextInt(legal.size)]
        }

        val searcher = Searcher(random.nextLong())
        val result = searcher.search(position, difficulty.searchDepth, difficulty.timeLimitMs)
        val chosen = result.move
        if (chosen != null && legal.contains(chosen)) return chosen
        return legal[random.nextInt(legal.size)]
    }

    /** Choose a move for the side to move. Returns null only when the game is over. */
    fun chooseMove(game: ChessGame, difficulty: BotDifficulty): Move? = chooseMove(game.position.copy(), difficulty)

    /** Diagnostics variant returning evaluation details. */
    fun chooseMoveWithInfo(game: ChessGame, difficulty: BotDifficulty): Pair<Move?, SearchResult> {
        val position = game.position.copy()
        val searcher = Searcher(random.nextLong())
        val result = searcher.search(position, difficulty.searchDepth, difficulty.timeLimitMs)
        return result.move to result
    }
}
