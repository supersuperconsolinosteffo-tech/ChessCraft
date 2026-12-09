package com.chesscraft.core.chess

/** Lifecycle status of a game from the perspective of the side to move. */
enum class GameStatus {
    ONGOING,
    CHECK,
    CHECKMATE,
    STALEMATE,
    DRAW_FIFTY_MOVE,
    DRAW_REPETITION,
    DRAW_INSUFFICIENT_MATERIAL,
    RESIGNED,
}

enum class GameResult { WHITE_WIN, BLACK_WIN, DRAW }

data class HistoryEntry(
    val move: Move,
    val san: String,
    val fenAfter: String,
    val captured: Piece?,
    val givesCheck: Boolean,
    val isCheckmate: Boolean,
    val byWhite: Boolean,
)

/**
 * High-level, stateful chess game: owns the [Position], move history, repetition counts
 * and game-end detection. The single authoritative source for everything the UI renders.
 *
 * Thread-safety: all public methods must be called from one thread (the UI thread);
 * the AI searches on a [Position] copy.
 */
class ChessGame {

    val position: Position = Position.start()

    private val historyList = ArrayList<HistoryEntry>(64)
    private val repetitionCounts = HashMap<Long, Int>(128)
    private var resignedLoser: Color? = null

    init {
        repetitionCounts[position.zobrist] = 1
    }

    // ------------------------------------------------------------------ queries

    fun history(): List<HistoryEntry> = historyList

    fun moveSans(): List<String> = historyList.map { it.san }

    fun legalMoves(): List<Move> = MoveGenerator.legalMoves(position)

    fun legalMovesFrom(square: Square): List<Move> {
        val piece = position.pieceAt(square) ?: return emptyList()
        if (piece.color != position.sideToMove) return emptyList()
        return MoveGenerator.legalMovesFrom(position, square)
    }

    fun isLegal(move: Move): Boolean = legalMoves().contains(move)

    fun isInCheck(color: Color = position.sideToMove): Boolean =
        position.isInCheck(color)

    fun repetitionCount(): Int = repetitionCounts[position.zobrist] ?: 0

    /** Pieces captured BY [color] (i.e. opponent's pieces that are off the board). */
    fun capturedBy(color: Color): List<Piece> =
        historyList.filter { it.byWhite == (color == Color.WHITE) }.mapNotNull { it.captured }

    fun status(): GameStatus {
        resignedLoser?.let { return GameStatus.RESIGNED }
        if (MoveGenerator.hasLegalMove(position)) {
            if (position.halfmoveClock >= 100) return GameStatus.DRAW_FIFTY_MOVE
            if (repetitionCount() >= 3) return GameStatus.DRAW_REPETITION
            if (insufficientMaterial()) return GameStatus.DRAW_INSUFFICIENT_MATERIAL
            return if (position.isInCheck(position.sideToMove)) GameStatus.CHECK else GameStatus.ONGOING
        }
        return if (position.isInCheck(position.sideToMove)) GameStatus.CHECKMATE else GameStatus.STALEMATE
    }

    /** Non-null once the game has ended. */
    fun result(): GameResult? = when (status()) {
        GameStatus.CHECKMATE -> if (position.sideToMove == Color.WHITE) GameResult.BLACK_WIN else GameResult.WHITE_WIN
        GameStatus.RESIGNED -> if (resignedLoser == Color.WHITE) GameResult.BLACK_WIN else GameResult.WHITE_WIN
        GameStatus.STALEMATE,
        GameStatus.DRAW_FIFTY_MOVE,
        GameStatus.DRAW_REPETITION,
        GameStatus.DRAW_INSUFFICIENT_MATERIAL -> GameResult.DRAW
        GameStatus.ONGOING, GameStatus.CHECK -> null
    }

    /** End the game immediately by resignation. [loser] concedes; the opponent wins. */
    fun resign(loser: Color) {
        if (isGameOver()) return
        resignedLoser = loser
    }

    /** The side that resigned, when the game ended by resignation. */
    fun resignedSide(): Color? = resignedLoser


    fun isGameOver(): Boolean = result() != null

    /** Standard insufficient-material rule: K vs K, K+minor vs K, K+B vs K+B with same-colored bishops. */
    fun insufficientMaterial(): Boolean {
        val minors = ArrayList<Pair<Piece, Int>>(4)
        for (i in 0 until 64) {
            val piece = position.board[i] ?: continue
            when (piece.type) {
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> return false
                PieceType.KNIGHT, PieceType.BISHOP -> minors.add(piece to i)
                PieceType.KING -> Unit
            }
        }
        if (minors.size <= 1) return true
        if (minors.size == 2) {
            val (a, ai) = minors[0]
            val (b, bi) = minors[1]
            if (a.type == PieceType.BISHOP && b.type == PieceType.BISHOP && a.color != b.color) {
                val aDark = ((ai ushr 3) + (ai and 7)) % 2 == 1
                val bDark = ((bi ushr 3) + (bi and 7)) % 2 == 1
                if (aDark == bDark) return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------ moves

    /**
     * Validate and apply [move]. Returns the fully resolved [MoveInfo].
     * Throws [IllegalArgumentException] if the move is illegal.
     */
    fun applyMove(move: Move): MoveInfo {
        val legal = legalMoves()
        if (!legal.contains(move)) {
            throw IllegalArgumentException("Illegal move: ${move.uci()} in position ${toFen()}")
        }
        return applyMoveUnchecked(move)
    }

    /**
     * Apply a move that is known to be legal (e.g. produced by AI search). Skips the
     * legal-move scan; still validates that a piece exists on the from-square.
     */
    fun applyMoveUnchecked(move: Move): MoveInfo {
        val mover = position.sideToMove
        val plan = position.describeMove(move)
            ?: throw IllegalArgumentException("No piece on ${move.from.algebraic()}")

        // SAN needs disambiguation computed against the pre-move position.
        val sanBody = sanBody(position, move, plan)

        position.make(move)
        repetitionCounts[position.zobrist] = (repetitionCounts[position.zobrist] ?: 0) + 1

        val opponent = position.sideToMove // after make
        val inCheck = position.isInCheck(opponent)
        val hasMove = MoveGenerator.hasLegalMove(position)
        val mate = inCheck && !hasMove
        val san = sanBody + (if (mate) "#" else if (inCheck) "+" else "")

        val info = plan.copy(givesCheck = inCheck, isCheckmate = mate)
        historyList.add(
            HistoryEntry(
                move = move,
                san = san,
                fenAfter = toFen(),
                captured = info.captured,
                givesCheck = inCheck,
                isCheckmate = mate,
                byWhite = mover == Color.WHITE,
            )
        )
        return info
    }

    fun toFen(): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0 until 8) {
                val piece = position.board[rank * 8 + file]
                if (piece == null) {
                    empty++
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(piece.fenSymbol())
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(' ')
        sb.append(if (position.sideToMove == Color.WHITE) 'w' else 'b')
        sb.append(' ')
        val rights = buildString {
            if (position.castling and CastlingRights.WHITE_KINGSIDE != 0) append('K')
            if (position.castling and CastlingRights.WHITE_QUEENSIDE != 0) append('Q')
            if (position.castling and CastlingRights.BLACK_KINGSIDE != 0) append('k')
            if (position.castling and CastlingRights.BLACK_QUEENSIDE != 0) append('q')
        }
        sb.append(if (rights.isEmpty()) "-" else rights)
        sb.append(' ')
        sb.append(position.enPassant?.algebraic() ?: "-")
        sb.append(' ')
        sb.append(position.halfmoveClock)
        sb.append(' ')
        sb.append(position.fullmoveNumber)
        return sb.toString()
    }

    fun restart() {
        position.loadFromPlacement(
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR",
            Color.WHITE, "KQkq", null, 0, 1
        )
        historyList.clear()
        repetitionCounts.clear()
        repetitionCounts[position.zobrist] = 1
        resignedLoser = null
    }

    /**
     * Restore a saved game by replaying [ucis] from the standard start position.
     * This rebuilds move history, SAN, captured pieces and repetition counts exactly,
     * and validates every move. Returns false if the save is corrupt.
     */
    fun restoreFromMoves(ucis: List<String>): Boolean {
        if (!Position.isValidFen(Position.START_FEN)) return false
        restart()
        return try {
            for (uci in ucis) {
                val move = Move.fromUci(uci)
                if (!isLegal(move)) return false
                applyMoveUnchecked(move)
            }
            true
        } catch (e: Exception) {
            restart()
            false
        }
    }

    /** UCI move list of the whole game — what gets persisted for the resume feature. */
    fun moveUcis(): List<String> = historyList.map { it.move.uci() }

    /** Load a position from a full FEN. Existing history and repetition counts are discarded. */
    fun loadFen(fen: String) {
        resignedLoser = null
        require(Position.isValidFen(fen)) { "Invalid FEN: $fen" }
        val parts = fen.trim().split(Regex("\\s+"))
        position.loadFromPlacement(
            parts[0],
            if (parts[1] == "w") Color.WHITE else Color.BLACK,
            parts[2],
            if (parts[3] == "-") null else Square.fromAlgebraic(parts[3]),
            parts[4].toInt(),
            parts[5].toInt(),
        )
        historyList.clear()
        repetitionCounts.clear()
        repetitionCounts[position.zobrist] = 1
        resignedLoser = null
    }

    companion object {
        const val START_FEN = Position.START_FEN

        /** Start a new game from an explicit FEN (useful for tests, analysis and restored saves). */
        fun fromFen(fen: String): ChessGame {
            val game = ChessGame()
            game.loadFen(fen)
            return game
        }
    }

    // ------------------------------------------------------------------ SAN

    private fun sanBody(pos: Position, move: Move, plan: MoveInfo): String {
        // Castling
        if (plan.isCastleKingside) return "O-O"
        if (plan.isCastleQueenside) return "O-O-O"

        val moved = plan.moved
        val dest = move.to.algebraic()
        val captureMark = if (plan.isCapture) "x" else ""

        if (moved.type == PieceType.PAWN) {
            var san = ""
            if (plan.isCapture) san += ('a' + move.from.file)
            san += captureMark
            san += dest
            if (move.promotion != null) {
                san += "=" + when (move.promotion) {
                    PieceType.QUEEN -> "Q"
                    PieceType.ROOK -> "R"
                    PieceType.BISHOP -> "B"
                    PieceType.KNIGHT -> "N"
                    PieceType.PAWN, PieceType.KING -> "?"
                }
            }
            return san
        }

        // Disambiguation for non-pawns: find other same-type pieces of the same color
        // that can also legally move to the destination.
        val others = MoveGenerator.legalMoves(pos).filter { candidate ->
            candidate.to == move.to && candidate.from != move.from &&
                pos.board[candidate.from.index]?.let { it.type == moved.type && it.color == moved.color } == true
        }
        var disambiguation = ""
        if (others.isNotEmpty()) {
            val sameFile = others.any { it.from.file == move.from.file }
            val sameRank = others.any { it.from.rank == move.from.rank }
            if (!sameFile) {
                disambiguation = ('a' + move.from.file).toString()
            } else if (!sameRank) {
                disambiguation = ('1' + move.from.rank).toString()
            } else {
                disambiguation = move.from.algebraic()
            }
        }
        return moved.sanSymbol() + disambiguation + captureMark + dest
    }
}
