package com.chesscraft.core.chess

/** Core enumerations and value types for the ChessCraft chess rules engine. */

enum class PieceType { PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING }

enum class Color {
    WHITE, BLACK;

    fun opponent(): Color = if (this == WHITE) BLACK else WHITE
    fun isWhite(): Boolean = this == WHITE
}

/**
 * A board square packed into a single byte-sized index.
 * index = rank * 8 + file ; rank 0 is White's back rank ("rank 1"), file 0 is the 'a' file.
 */
@JvmInline
value class Square(val index: Int) {
    val file: Int get() = index and 7
    val rank: Int get() = index ushr 3

    fun algebraic(): String = buildString(2) {
        append(('a' + file))
        append(('1' + rank))
    }

    fun isValid(): Boolean = index in 0..63

    companion object {
        const val A1 = 0
        const val H1 = 7
        const val A8 = 56
        const val H8 = 63

        fun of(file: Int, rank: Int): Square = Square(rank * 8 + file)

        fun fromAlgebraic(s: String): Square {
            require(s.length == 2) { "Invalid square notation: '$s'" }
            val file = s[0].lowercaseChar() - 'a'
            val rank = s[1] - '1'
            require(file in 0..7 && rank in 0..7) { "Square out of board: '$s'" }
            return Square(rank * 8 + file)
        }
    }
}

data class Piece(val type: PieceType, val color: Color) {
    /** Centipawn value used for evaluation and SEE. */
    fun materialValue(): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 0
    }

    /** White pieces are uppercase in FEN, black pieces lowercase. */
    fun fenSymbol(): Char {
        val c = when (type) {
            PieceType.PAWN -> 'p'
            PieceType.KNIGHT -> 'n'
            PieceType.BISHOP -> 'b'
            PieceType.ROOK -> 'r'
            PieceType.QUEEN -> 'q'
            PieceType.KING -> 'k'
        }
        return if (color == Color.WHITE) c.uppercaseChar() else c
    }

    /** Single-letter symbol used in SAN. Pawns have none. */
    fun sanSymbol(): String = when (type) {
        PieceType.PAWN -> ""
        PieceType.KNIGHT -> "N"
        PieceType.BISHOP -> "B"
        PieceType.ROOK -> "R"
        PieceType.QUEEN -> "Q"
        PieceType.KING -> "K"
    }

    /** Name used by the animation engine and sprite atlas, e.g. "pawn", "knight". */
    fun spriteName(): String = when (type) {
        PieceType.PAWN -> "pawn"
        PieceType.KNIGHT -> "knight"
        PieceType.BISHOP -> "bishop"
        PieceType.ROOK -> "rook"
        PieceType.QUEEN -> "queen"
        PieceType.KING -> "king"
    }

    override fun toString(): String = "${if (color == Color.WHITE) "White" else "Black"} ${spriteName().replaceFirstChar { it.uppercaseChar() }}"
}

/** An immutable fully-identified chess move. Promotion piece is only set for pawn promotions. */
data class Move(val from: Square, val to: Square, val promotion: PieceType? = null) {
    init {
        require(promotion == null || promotion == PieceType.QUEEN || promotion == PieceType.ROOK ||
            promotion == PieceType.BISHOP || promotion == PieceType.KNIGHT) {
            "Promotion piece must be a Queen, Rook, Bishop or Knight"
        }
    }

    fun uci(): String {
        val base = from.algebraic() + to.algebraic()
        val promo = when (promotion) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            else -> ""
        }
        return base + promo
    }

    override fun toString(): String = uci()

    companion object {
        fun fromUci(uci: String): Move {
            require(uci.length == 4 || uci.length == 5) { "Invalid UCI move: '$uci'" }
            val from = Square.fromAlgebraic(uci.substring(0, 2))
            val to = Square.fromAlgebraic(uci.substring(2, 4))
            val promotion = if (uci.length == 5) when (uci[4].lowercaseChar()) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> throw IllegalArgumentException("Invalid promotion character in '$uci'")
            } else null
            return Move(from, to, promotion)
        }
    }
}

/** Fully resolved details of a move that was (or is about to be) applied to the board. */
data class MoveInfo(
    val move: Move,
    val moved: Piece,
    /** The piece that was removed from the board, or null for a quiet move. */
    val captured: Piece?,
    /** Square the captured piece occupied (differs from move.to for en passant). */
    val capturedSquare: Square?,
    val isCapture: Boolean,
    val isEnPassant: Boolean,
    val isDoublePush: Boolean,
    val isCastleKingside: Boolean,
    val isCastleQueenside: Boolean,
    val promotion: PieceType?,
    /** Filled in after the move is applied: does the opponent stand in check? */
    val givesCheck: Boolean,
    /** Filled in after the move is applied: is the opponent checkmated? */
    val isCheckmate: Boolean,
) {
    val isCastle: Boolean get() = isCastleKingside || isCastleQueenside
}
