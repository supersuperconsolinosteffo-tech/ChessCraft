package com.chesscraft.core.chess

/** Castling right bit flags. */
object CastlingRights {
    const val NONE = 0
    const val WHITE_KINGSIDE = 1
    const val WHITE_QUEENSIDE = 2
    const val BLACK_KINGSIDE = 4
    const val BLACK_QUEENSIDE = 8
    const val ALL = 15
}

/** Undo record for a made move. Everything needed to restore the position exactly. */
class Undo internal constructor(
    val move: Move,
    val movedPiece: Piece,
    val capturedPiece: Piece?,
    val capturedSquare: Square?,
    val previousCastling: Int,
    val previousEnPassant: Square?,
    val previousHalfmoveClock: Int,
    val previousFullmoveNumber: Int,
    val previousZobrist: Long,
    val castled: Boolean,
)

/**
 * Mutable chess position with efficient make/unmake. This is the authoritative board
 * representation; [ChessGame] wraps it with history and repetition tracking, while the
 * AI searcher uses it directly with make/unmake for speed.
 */
class Position private constructor() {

    val board: Array<Piece?> = arrayOfNulls(64)
    var sideToMove: Color = Color.WHITE
        private set
    var castling: Int = CastlingRights.ALL
        private set
    /** The square behind a just-double-pushed pawn that may be captured en passant, or null. */
    var enPassant: Square? = null
        private set
    var halfmoveClock: Int = 0
        private set
    var fullmoveNumber: Int = 1
        private set
    var zobrist: Long = 0L
        private set

    fun copy(): Position {
        val p = Position()
        System.arraycopy(board, 0, p.board, 0, 64)
        p.sideToMove = sideToMove
        p.castling = castling
        p.enPassant = enPassant
        p.halfmoveClock = halfmoveClock
        p.fullmoveNumber = fullmoveNumber
        p.zobrist = zobrist
        return p
    }

    fun pieceAt(square: Square): Piece? = board[square.index]

    fun isSquareAttacked(target: Square, by: Color): Boolean {
        val t = target.index
        val f = t and 7
        val r = t ushr 3

        // Pawn attacks: a white pawn on (r-1, f-1) or (r-1, f+1) attacks t.
        val pawnRank = if (by == Color.WHITE) r - 1 else r + 1
        if (pawnRank in 0..7) {
            if (f - 1 in 0..7) {
                val p = board[pawnRank * 8 + (f - 1)]
                if (p != null && p.type == PieceType.PAWN && p.color == by) return true
            }
            if (f + 1 in 0..7) {
                val p = board[pawnRank * 8 + (f + 1)]
                if (p != null && p.type == PieceType.PAWN && p.color == by) return true
            }
        }

        // Knight attacks.
        val knightOffsets = intArrayOf(-17, -15, -10, -6, 6, 10, 15, 17)
        for (off in knightOffsets) {
            val from = t + off
            if (from !in 0..63) continue
            val fileDiff = kotlin.math.abs((from and 7) - f)
            val rankDiff = kotlin.math.abs((from ushr 3) - r)
            if (fileDiff > 2 || rankDiff > 2) continue
            val p = board[from]
            if (p != null && p.type == PieceType.KNIGHT && p.color == by) return true
        }

        // King attacks.
        for (df in -1..1) for (dr in -1..1) {
            if (df == 0 && dr == 0) continue
            val nf = f + df
            val nr = r + dr
            if (nf !in 0..7 || nr !in 0..7) continue
            val p = board[nr * 8 + nf]
            if (p != null && p.type == PieceType.KING && p.color == by) return true
        }

        // Sliding attacks: bishops/queens on diagonals, rooks/queens on lines.
        val diagonals = arrayOf(intArrayOf(-1, -1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(1, 1))
        for (d in diagonals) {
            var nf = f + d[0]
            var nr = r + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val p = board[nr * 8 + nf]
                if (p != null) {
                    if (p.color == by && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) return true
                    break
                }
                nf += d[0]; nr += d[1]
            }
        }
        val lines = arrayOf(intArrayOf(0, -1), intArrayOf(0, 1), intArrayOf(-1, 0), intArrayOf(1, 0))
        for (d in lines) {
            var nf = f + d[0]
            var nr = r + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val p = board[nr * 8 + nf]
                if (p != null) {
                    if (p.color == by && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) return true
                    break
                }
                nf += d[0]; nr += d[1]
            }
        }
        return false
    }

    fun kingSquare(color: Color): Square {
        for (i in 0 until 64) {
            val p = board[i]
            if (p != null && p.type == PieceType.KING && p.color == color) return Square(i)
        }
        // A legal position always has both kings; callers must only query on legal states.
        throw IllegalStateException("No king on the board for $color")
    }

    fun isInCheck(color: Color): Boolean = isSquareAttacked(kingSquare(color), color.opponent())

    /** Describe what a move would do without applying it. Returns null if the from-square holds no piece. */
    fun describeMove(move: Move): MoveInfo? {
        val moved = board[move.from.index] ?: return null
        val toIdx = move.to.index
        val fromIdx = move.from.index

        val isDoublePush = moved.type == PieceType.PAWN && (toIdx - fromIdx == 16 || toIdx - fromIdx == -16)
        val isEnPassant = moved.type == PieceType.PAWN && enPassant != null &&
            move.to == enPassant && board[toIdx] == null &&
            (fromIdx % 8) != (toIdx % 8)
        val capturedSquare: Square?
        val captured: Piece?
        if (isEnPassant) {
            val capIdx = if (moved.color == Color.WHITE) toIdx - 8 else toIdx + 8
            captured = board[capIdx]
            capturedSquare = Square(capIdx)
        } else {
            captured = board[toIdx]
            capturedSquare = if (captured != null) Square(toIdx) else null
        }
        val isCastleKingside = moved.type == PieceType.KING && kotlin.math.abs((toIdx % 8) - (fromIdx % 8)) == 2 &&
            (toIdx % 8) == 6
        val isCastleQueenside = moved.type == PieceType.KING && kotlin.math.abs((toIdx % 8) - (fromIdx % 8)) == 2 &&
            (toIdx % 8) == 2
        return MoveInfo(
            move = move,
            moved = moved,
            captured = captured,
            capturedSquare = capturedSquare,
            isCapture = captured != null,
            isEnPassant = isEnPassant,
            isDoublePush = isDoublePush,
            isCastleKingside = isCastleKingside,
            isCastleQueenside = isCastleQueenside,
            promotion = move.promotion,
            givesCheck = false,
            isCheckmate = false,
        )
    }

    /**
     * Apply [move]. Legality is the caller's responsibility (see [MoveGenerator.legalMoves]);
     * this method performs the full board transition and updates the Zobrist key.
     */
    fun make(move: Move): Undo {
        val fromIdx = move.from.index
        val toIdx = move.to.index
        val moved = board[fromIdx] ?: throw IllegalArgumentException("No piece on ${move.from.algebraic()}")

        val previousCastling = castling
        val previousEnPassant = enPassant
        val previousHalfmoveClock = halfmoveClock
        val previousFullmoveNumber = fullmoveNumber
        val previousZobrist = zobrist

        val info = describeMove(move)!!

        // --- Remove captured piece ---
        if (info.captured != null && info.capturedSquare != null) {
            board[info.capturedSquare.index] = null
            zobrist = zobrist xor Zobrist.pieceKey(info.capturedSquare, info.captured)
        }

        // --- Move the piece ---
        board[fromIdx] = null
        zobrist = zobrist xor Zobrist.pieceKey(Square(fromIdx), moved)
        val placed: Piece = if (move.promotion != null) Piece(move.promotion, moved.color) else moved
        board[toIdx] = placed
        zobrist = zobrist xor Zobrist.pieceKey(Square(toIdx), placed)

        // --- En passant target square ---
        val newEnPassant: Square? = if (info.isDoublePush) {
            Square((fromIdx + toIdx) / 2)
        } else null

        // --- Castling: move the rook as well ---
        var castled = false
        if (info.isCastleKingside || info.isCastleQueenside) {
            castled = true
            val rank = if (moved.color == Color.WHITE) 0 else 7
            if (info.isCastleKingside) {
                val rookFrom = Square(rank * 8 + 7)
                val rookTo = Square(rank * 8 + 5)
                val rook = board[rookFrom.index]!!
                board[rookFrom.index] = null
                board[rookTo.index] = rook
                zobrist = zobrist xor Zobrist.pieceKey(rookFrom, rook)
                zobrist = zobrist xor Zobrist.pieceKey(rookTo, rook)
            } else {
                val rookFrom = Square(rank * 8 + 0)
                val rookTo = Square(rank * 8 + 3)
                val rook = board[rookFrom.index]!!
                board[rookFrom.index] = null
                board[rookTo.index] = rook
                zobrist = zobrist xor Zobrist.pieceKey(rookFrom, rook)
                zobrist = zobrist xor Zobrist.pieceKey(rookTo, rook)
            }
        }

        // --- Castling rights ---
        var newCastling = castling
        fun clearRightsFor(squareIndex: Int, piece: Piece?) {
            when (squareIndex) {
                Square.A1 -> newCastling = newCastling and CastlingRights.WHITE_QUEENSIDE.inv()
                Square.H1 -> newCastling = newCastling and CastlingRights.WHITE_KINGSIDE.inv()
                Square.A8 -> newCastling = newCastling and CastlingRights.BLACK_QUEENSIDE.inv()
                Square.H8 -> newCastling = newCastling and CastlingRights.BLACK_KINGSIDE.inv()
            }
            if (piece != null && piece.type == PieceType.ROOK) {
                // handled above via square; kept for clarity
            }
        }
        clearRightsFor(fromIdx, moved)
        clearRightsFor(toIdx, info.captured)
        if (moved.type == PieceType.KING) {
            newCastling = if (moved.color == Color.WHITE) {
                newCastling and (CastlingRights.WHITE_KINGSIDE or CastlingRights.WHITE_QUEENSIDE).inv()
            } else {
                newCastling and (CastlingRights.BLACK_KINGSIDE or CastlingRights.BLACK_QUEENSIDE).inv()
            }
        }
        castling = newCastling

        // --- Clocks ---
        halfmoveClock = if (moved.type == PieceType.PAWN || info.isCapture) 0 else halfmoveClock + 1
        if (sideToMove == Color.BLACK) fullmoveNumber += 1

        // --- En passant / castling / side to move in the hash ---
        if (previousEnPassant != null) zobrist = zobrist xor Zobrist.enPassantKey(previousEnPassant.file)
        if (newEnPassant != null) zobrist = zobrist xor Zobrist.enPassantKey(newEnPassant.file)
        zobrist = zobrist xor Zobrist.castlingKey(previousCastling) xor Zobrist.castlingKey(newCastling)
        zobrist = zobrist xor Zobrist.sideKey()
        enPassant = newEnPassant

        sideToMove = sideToMove.opponent()
        return Undo(
            move = move,
            movedPiece = moved,
            capturedPiece = info.captured,
            capturedSquare = info.capturedSquare,
            previousCastling = previousCastling,
            previousEnPassant = previousEnPassant,
            previousHalfmoveClock = previousHalfmoveClock,
            previousFullmoveNumber = previousFullmoveNumber,
            previousZobrist = previousZobrist,
            castled = castled,
        )
    }

    fun unmake(undo: Undo) {
        val move = undo.move
        val fromIdx = move.from.index
        val toIdx = move.to.index

        // Restore the side to move first so hashing math matches make().
        sideToMove = sideToMove.opponent()

        // Undo castling rook move.
        if (undo.castled) {
            val rank = if (undo.movedPiece.color == Color.WHITE) 0 else 7
            if (move.to.file == 6) {
                val rookFrom = Square(rank * 8 + 7)
                val rookTo = Square(rank * 8 + 5)
                board[rookFrom.index] = board[rookTo.index]
                board[rookTo.index] = null
            } else {
                val rookFrom = Square(rank * 8 + 0)
                val rookTo = Square(rank * 8 + 3)
                board[rookFrom.index] = board[rookTo.index]
                board[rookTo.index] = null
            }
        }

        // Remove the placed piece from the target square.
        board[toIdx] = null
        // Put the original piece back on the origin square.
        board[fromIdx] = undo.movedPiece

        // Restore the captured piece (en passant restores behind the target square).
        if (undo.capturedPiece != null && undo.capturedSquare != null) {
            board[undo.capturedSquare.index] = undo.capturedPiece
        }

        castling = undo.previousCastling
        enPassant = undo.previousEnPassant
        halfmoveClock = undo.previousHalfmoveClock
        fullmoveNumber = undo.previousFullmoveNumber
        zobrist = undo.previousZobrist
    }

    /** Recompute the Zobrist key from scratch; used to validate incremental hashing in tests. */
    fun recomputeZobrist(): Long = Zobrist.recompute(this)

    fun loadFromPlacement(placement: String, side: Color, castlingFen: String, ep: Square?, halfmove: Int, fullmove: Int) {
        board.fill(null)
        var rank = 7
        var file = 0
        for (ch in placement) {
            if (ch == '/') { rank -= 1; file = 0; continue }
            if (ch.isDigit()) { file += ch - '0'; continue }
            val color = if (ch.isUpperCase()) Color.WHITE else Color.BLACK
            val type = when (ch.lowercaseChar()) {
                'p' -> PieceType.PAWN
                'n' -> PieceType.KNIGHT
                'b' -> PieceType.BISHOP
                'r' -> PieceType.ROOK
                'q' -> PieceType.QUEEN
                'k' -> PieceType.KING
                else -> throw IllegalArgumentException("Invalid FEN piece symbol: '$ch'")
            }
            require(rank in 0..7 && file in 0..7) { "FEN placement out of board" }
            board[rank * 8 + file] = Piece(type, color)
            file += 1
        }
        sideToMove = side
        var rights = CastlingRights.NONE
        for (ch in castlingFen) {
            when (ch) {
                'K' -> rights = rights or CastlingRights.WHITE_KINGSIDE
                'Q' -> rights = rights or CastlingRights.WHITE_QUEENSIDE
                'k' -> rights = rights or CastlingRights.BLACK_KINGSIDE
                'q' -> rights = rights or CastlingRights.BLACK_QUEENSIDE
                '-' -> {}
                else -> throw IllegalArgumentException("Invalid FEN castling symbol: '$ch'")
            }
        }
        castling = rights
        enPassant = ep
        halfmoveClock = halfmove
        fullmoveNumber = fullmove
        zobrist = recomputeZobrist()
    }

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun start(): Position {
            val p = Position()
            p.loadFromPlacement(
                "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR",
                Color.WHITE, "KQkq", null, 0, 1
            )
            return p
        }

        /** Build a position from a full FEN string. */
        fun fromFen(fen: String): Position {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size == 6) { "FEN must have 6 fields, got ${parts.size}" }
            val side = when (parts[1]) {
                "w" -> Color.WHITE
                "b" -> Color.BLACK
                else -> throw IllegalArgumentException("Invalid FEN side: '${parts[1]}'")
            }
            val ep = if (parts[3] == "-") null else Square.fromAlgebraic(parts[3])
            val halfmove = parts[4].toIntOrNull() ?: throw IllegalArgumentException("Invalid FEN halfmove clock: '${parts[4]}'")
            val fullmove = parts[5].toIntOrNull() ?: throw IllegalArgumentException("Invalid FEN fullmove number: '${parts[5]}'")
            require(halfmove >= 0 && fullmove >= 1) { "Invalid FEN clocks" }
            val p = Position()
            p.loadFromPlacement(parts[0], side, parts[2], ep, halfmove, fullmove)
            return p
        }

        fun isValidFen(fen: String): Boolean = try {
            val p = fromFen(fen)
            // A position must contain exactly one king per side.
            var whiteKings = 0
            var blackKings = 0
            for (piece in p.board) {
                if (piece?.type == PieceType.KING) {
                    if (piece.color == Color.WHITE) whiteKings++ else blackKings++
                }
            }
            whiteKings == 1 && blackKings == 1
        } catch (e: Exception) {
            false
        }
    }
}
