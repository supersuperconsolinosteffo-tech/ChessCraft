package com.chesscraft.core.ai

import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Piece
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Position

/**
 * Tapered (midgame/endgame phased) static evaluation in centipawns.
 * Positive = good for White, negative = good for Black. The searcher negates
 * this from the side-to-move perspective.
 */
object Evaluator {

    private const val PHASE_KNIGHT = 1
    private const val PHASE_BISHOP = 1
    private const val PHASE_ROOK = 2
    private const val PHASE_QUEEN = 4
    private const val TOTAL_PHASE = 24

    private const val PIECE_VALUE_PAWN = 100
    private const val PIECE_VALUE_KNIGHT = 320
    private const val PIECE_VALUE_BISHOP = 330
    private const val PIECE_VALUE_ROOK = 500
    private const val PIECE_VALUE_QUEEN = 900

    // Tables are written from White's point of view, index 0 = a1 (rank 1).
    private val PAWN_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, -20, -20, 10, 10, 5,
        5, -5, -10, 0, 0, -10, -5, 5,
        0, 0, 0, 20, 20, 0, 0, 0,
        5, 5, 10, 25, 25, 10, 5, 5,
        10, 10, 20, 30, 30, 20, 10, 10,
        50, 50, 50, 50, 50, 50, 50, 50,
        0, 0, 0, 0, 0, 0, 0, 0,
    )

    private val KNIGHT_PST = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -30, 0, 10, 15, 15, 10, 0, -30,
        -30, 5, 15, 20, 20, 15, 5, -30,
        -30, 0, 15, 20, 20, 15, 0, -30,
        -30, 5, 10, 15, 15, 10, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50,
    )

    private val BISHOP_PST = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 0, 10, 10, 10, 10, 0, -10,
        -10, 5, 5, 10, 10, 5, 5, -10,
        -10, 0, 5, 10, 10, 5, 0, -10,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -20, -10, -10, -10, -10, -10, -10, -20,
    )

    private val ROOK_PST = intArrayOf(
        0, 0, 0, 5, 5, 0, 0, 0,
        5, 10, 10, 10, 10, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0,
        0, 0, 0, 0, 0, 0, 0, 0,
        0, 0, 0, 0, 0, 0, 0, 0,
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, 10, 10, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0,
    )

    private val QUEEN_PST = intArrayOf(
        -20, -10, -10, -5, -5, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 0, 0, 0, 0, -10,
        -20, -10, -10, -5, -5, -10, -10, -20,
    )

    private val KING_MIDDLE_PST = intArrayOf(
        -50, -30, -30, -40, -40, -30, -30, -50,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -20, -30, -30, -40, -40, -30, -30, -20,
        -10, -20, -20, -20, -20, -20, -20, -10,
        20, 20, 0, 0, 0, 0, 20, 20,
        20, 30, 10, 0, 0, 10, 30, 20,
    )

    private val KING_END_PST = intArrayOf(
        -50, -30, -30, -30, -30, -30, -30, -50,
        -30, -20, -10, 0, 0, -10, -20, -30,
        -30, -10, 20, 30, 30, 20, -10, -30,
        -30, -10, 30, 40, 40, 30, -10, -30,
        -30, -10, 30, 40, 40, 30, -10, -30,
        -30, -10, 20, 30, 30, 20, -10, -30,
        -30, -30, -10, -10, -10, -10, -30, -30,
        -50, -30, -30, -30, -30, -30, -30, -50,
    )

    private fun tableFor(type: PieceType): IntArray = when (type) {
        PieceType.PAWN -> PAWN_PST
        PieceType.KNIGHT -> KNIGHT_PST
        PieceType.BISHOP -> BISHOP_PST
        PieceType.ROOK -> ROOK_PST
        PieceType.QUEEN -> QUEEN_PST
        PieceType.KING -> KING_MIDDLE_PST // phase blended separately
    }

    private fun materialValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> PIECE_VALUE_PAWN
        PieceType.KNIGHT -> PIECE_VALUE_KNIGHT
        PieceType.BISHOP -> PIECE_VALUE_BISHOP
        PieceType.ROOK -> PIECE_VALUE_ROOK
        PieceType.QUEEN -> PIECE_VALUE_QUEEN
        PieceType.KING -> 0
    }

    /** Mirror a square index vertically for black pieces (a8 <-> a1). */
    private fun mirror(index: Int): Int = (7 - (index ushr 3)) * 8 + (index and 7)

    /** Static evaluation from White's perspective, in centipawns. */
    fun evaluate(position: Position): Int {
        var phase = TOTAL_PHASE
        var whiteScore = 0
        var blackScore = 0
        var whiteBishops = 0
        var blackBishops = 0
        val whitePawnFiles = IntArray(8)
        val blackPawnFiles = IntArray(8)

        // First pass: material + phase
        for (i in 0 until 64) {
            val piece = position.board[i] ?: continue
            when (piece.type) {
                PieceType.KNIGHT -> phase -= PHASE_KNIGHT
                PieceType.BISHOP -> phase -= PHASE_BISHOP
                PieceType.ROOK -> phase -= PHASE_ROOK
                PieceType.QUEEN -> phase -= PHASE_QUEEN
                else -> Unit
            }
        }
        phase = phase.coerceIn(0, TOTAL_PHASE)
        val endgameWeight = TOTAL_PHASE - phase // 0 = opening/midgame, 24 = dead endgame

        for (i in 0 until 64) {
            val piece = position.board[i] ?: continue
            val tableIndex = if (piece.color == Color.WHITE) i else mirror(i)
            val value = materialValue(piece.type)
            val mg = value + tableFor(piece.type)[tableIndex]
            val eg = if (piece.type == PieceType.KING) {
                materialValue(piece.type) + KING_END_PST[tableIndex]
            } else mg
            val blended = (mg * phase + eg * endgameWeight) / TOTAL_PHASE
            if (piece.color == Color.WHITE) whiteScore += blended else blackScore += blended

            when (piece.type) {
                PieceType.BISHOP -> if (piece.color == Color.WHITE) whiteBishops++ else blackBishops++
                PieceType.PAWN -> if (piece.color == Color.WHITE) whitePawnFiles[i and 7]++ else blackPawnFiles[i and 7]++
                else -> Unit
            }
        }

        // Bishop pair bonus
        if (whiteBishops >= 2) whiteScore += 35
        if (blackBishops >= 2) blackScore += 35

        // Pawn structure: doubled and isolated pawn penalties
        for (f in 0 until 8) {
            if (whitePawnFiles[f] > 1) whiteScore -= 14 * (whitePawnFiles[f] - 1)
            if (blackPawnFiles[f] > 1) blackScore -= 14 * (blackPawnFiles[f] - 1)
            val whiteIsolated = whitePawnFiles[f] > 0 &&
                (f == 0 || whitePawnFiles[f - 1] == 0) && (f == 7 || whitePawnFiles[f + 1] == 0)
            val blackIsolated = blackPawnFiles[f] > 0 &&
                (f == 0 || blackPawnFiles[f - 1] == 0) && (f == 7 || blackPawnFiles[f + 1] == 0)
            if (whiteIsolated) whiteScore -= 12
            if (blackIsolated) blackScore -= 12
        }

        // Small tempo bonus
        val sideBonus = if (position.sideToMove == Color.WHITE) 8 else -8

        return whiteScore - blackScore + sideBonus
    }
}
