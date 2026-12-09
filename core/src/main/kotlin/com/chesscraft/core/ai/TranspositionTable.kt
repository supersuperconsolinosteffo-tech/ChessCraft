package com.chesscraft.core.ai

import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.PieceType

/** Transposition table entry bound flags. */
internal const val TT_EXACT = 0
internal const val TT_ALPHA = 1
internal const val TT_BETA = 2

internal class TTEntry {
    var key: Long = 0L
    var value: Int = 0
    var depth: Int = -1
    var flag: Int = TT_EXACT
    var bestMove: Int = -1 // encoded move, see TranspositionTable.encodeMove
}

/**
 * Fixed-size transposition table with depth-preferred replacement.
 * Not thread-safe by design — each search owns its table.
 */
internal class TranspositionTable(sizePower: Int = 18) {
    private val entries = Array(1 shl sizePower) { TTEntry() }
    private val mask = entries.size - 1

    fun clear() {
        for (e in entries) e.depth = -1
    }

    fun probe(key: Long): TTEntry? {
        val e = entries[key.toInt() and mask]
        return if (e.depth >= 0 && e.key == key) e else null
    }

    fun store(key: Long, depth: Int, value: Int, flag: Int, bestMove: Int) {
        val index = key.toInt() and mask
        val e = entries[index]
        // Depth-preferred: keep deeper entries unless this one is much deeper or exact at high depth.
        if (e.depth >= 0 && e.key == key) {
            if (depth >= e.depth) {
                e.depth = depth; e.value = value; e.flag = flag
                if (bestMove != -1) e.bestMove = bestMove
            }
        } else if (e.depth < 0 || depth >= e.depth - 2 || flag == TT_EXACT) {
            e.key = key; e.depth = depth; e.value = value; e.flag = flag; e.bestMove = bestMove
        }
    }

    companion object {
        fun encodeMove(move: Move): Int {
            val promo = when (move.promotion) {
                null -> 0
                PieceType.KNIGHT -> 1
                PieceType.BISHOP -> 2
                PieceType.ROOK -> 3
                PieceType.QUEEN -> 4
                else -> 0
            }
            return move.from.index or (move.to.index shl 6) or (promo shl 12)
        }

        fun matches(encoded: Int, move: Move): Boolean = encodeMove(move) == encoded

        fun decodeMove(encoded: Int): Move? {
            if (encoded < 0) return null
            val from = com.chesscraft.core.chess.Square(encoded and 63)
            val to = com.chesscraft.core.chess.Square((encoded ushr 6) and 63)
            val promo = (encoded ushr 12) and 7
            val promotion = when (promo) {
                1 -> PieceType.KNIGHT
                2 -> PieceType.BISHOP
                3 -> PieceType.ROOK
                4 -> PieceType.QUEEN
                else -> null
            }
            return Move(from, to, promotion)
        }
    }
}
