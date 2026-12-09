package com.chesscraft.core.chess

/**
 * Legal move generation. Pseudo-legal moves are generated first and filtered through
 * make/unmake with a king-safety test, which handles pins and en-passant discovered
 * checks with no special cases.
 */
object MoveGenerator {

    fun pseudoLegalMoves(position: Position, from: Square): List<Move> {
        val piece = position.board[from.index] ?: return emptyList()
        val out = ArrayList<Move>(32)
        when (piece.type) {
            PieceType.PAWN -> pawnMoves(position, from, piece, out)
            PieceType.KNIGHT -> jumpMoves(position, from, piece, KNIGHT_OFFSETS, out)
            PieceType.KING -> kingMoves(position, from, piece, out)
            PieceType.BISHOP -> slidingMoves(position, from, piece, DIAGONALS, out)
            PieceType.ROOK -> slidingMoves(position, from, piece, LINES, out)
            PieceType.QUEEN -> {
                slidingMoves(position, from, piece, DIAGONALS, out)
                slidingMoves(position, from, piece, LINES, out)
            }
        }
        return out
    }

    fun pseudoLegalMoves(position: Position): List<Move> {
        val out = ArrayList<Move>(48)
        for (i in 0 until 64) {
            val piece = position.board[i] ?: continue
            if (piece.color != position.sideToMove) continue
            pseudoLegalMoves(position, Square(i)).forEach { out.add(it) }
        }
        return out
    }

    fun legalMoves(position: Position): List<Move> {
        val mover = position.sideToMove
        val out = ArrayList<Move>(48)
        for (move in pseudoLegalMoves(position)) {
            val undo = position.make(move)
            val safe = !position.isInCheck(mover)
            position.unmake(undo)
            if (safe) out.add(move)
        }
        return out
    }

    fun legalMovesFrom(position: Position, from: Square): List<Move> {
        val piece = position.board[from.index] ?: return emptyList()
        if (piece.color != position.sideToMove) return emptyList()
        val mover = position.sideToMove
        val out = ArrayList<Move>(8)
        for (move in pseudoLegalMoves(position, from)) {
            val undo = position.make(move)
            val safe = !position.isInCheck(mover)
            position.unmake(undo)
            if (safe) out.add(move)
        }
        return out
    }

    fun hasLegalMove(position: Position): Boolean {
        val mover = position.sideToMove
        for (move in pseudoLegalMoves(position)) {
            val undo = position.make(move)
            // After make, sideToMove is the opponent; the mover is safe if the mover's king is unattacked.
            val safe = !position.isInCheck(mover)
            position.unmake(undo)
            if (safe) return true
        }
        return false
    }

    // ------------------------------------------------------------------ internals

    private val KNIGHT_OFFSETS = intArrayOf(-17, -15, -10, -6, 6, 10, 15, 17)
    private val DIAGONALS = arrayOf(intArrayOf(-1, -1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(1, 1))
    private val LINES = arrayOf(intArrayOf(0, -1), intArrayOf(0, 1), intArrayOf(-1, 0), intArrayOf(1, 0))

    private fun addMove(out: ArrayList<Move>, from: Square, to: Square, promotion: PieceType? = null) {
        out.add(Move(from, to, promotion))
    }

    private fun promotionMoves(out: ArrayList<Move>, from: Square, to: Square) {
        addMove(out, from, to, PieceType.QUEEN)
        addMove(out, from, to, PieceType.ROOK)
        addMove(out, from, to, PieceType.BISHOP)
        addMove(out, from, to, PieceType.KNIGHT)
    }

    private fun pawnMoves(position: Position, from: Square, piece: Piece, out: ArrayList<Move>) {
        val dir = if (piece.color == Color.WHITE) 8 else -8
        val startRank = if (piece.color == Color.WHITE) 1 else 6
        val promotionRank = if (piece.color == Color.WHITE) 7 else 0
        val fromIdx = from.index
        val fromRank = from.rank
        val toRank = fromRank + if (piece.color == Color.WHITE) 1 else -1

        // Single push
        val oneStep = fromIdx + dir
        if (oneStep in 0..63 && position.board[oneStep] == null) {
            if (toRank == promotionRank) {
                promotionMoves(out, from, Square(oneStep))
            } else {
                addMove(out, from, Square(oneStep))
            }
            // Double push
            val twoStep = fromIdx + 2 * dir
            if (fromRank == startRank && position.board[twoStep] == null) {
                addMove(out, from, Square(twoStep))
            }
        }

        // Captures (including en passant)
        for (df in intArrayOf(-1, 1)) {
            val nf = from.file + df
            if (nf !in 0..7) continue
            val targetIdx = fromIdx + dir + df
            if (targetIdx !in 0..63) continue
            if ((targetIdx and 7) != nf) continue // file wrap guard
            val targetPiece = position.board[targetIdx]
            if (targetPiece != null && targetPiece.color != piece.color) {
                if (toRank == promotionRank) {
                    promotionMoves(out, from, Square(targetIdx))
                } else {
                    addMove(out, from, Square(targetIdx))
                }
            } else if (targetPiece == null && position.enPassant == Square(targetIdx)) {
                addMove(out, from, Square(targetIdx))
            }
        }
    }

    private fun jumpMoves(position: Position, from: Square, piece: Piece, offsets: IntArray, out: ArrayList<Move>) {
        val f = from.file
        val r = from.rank
        for (off in offsets) {
            val target = from.index + off
            if (target !in 0..63) continue
            val fileDiff = kotlin.math.abs((target and 7) - f)
            val rankDiff = kotlin.math.abs((target ushr 3) - r)
            if ((fileDiff == 1 && rankDiff == 2) || (fileDiff == 2 && rankDiff == 1)) {
                val tp = position.board[target]
                if (tp == null || tp.color != piece.color) addMove(out, from, Square(target))
            }
        }
    }

    private fun kingMoves(position: Position, from: Square, piece: Piece, out: ArrayList<Move>) {
        val f = from.file
        val r = from.rank
        for (df in -1..1) for (dr in -1..1) {
            if (df == 0 && dr == 0) continue
            val nf = f + df
            val nr = r + dr
            if (nf !in 0..7 || nr !in 0..7) continue
            val target = nr * 8 + nf
            val tp = position.board[target]
            if (tp == null || tp.color != piece.color) addMove(out, from, Square(target))
        }

        // Castling. Fully validated here (e/f/g and e/d/c must not be attacked) because the
        // post-move king-safety filter cannot see squares the king merely passed through.
        if (piece.color == Color.WHITE && from.index == 4) { // e1
            addCastlingMoves(position, from, piece, 0, out)
        } else if (piece.color == Color.BLACK && from.index == 60) { // e8
            addCastlingMoves(position, from, piece, 7, out)
        }
    }

    private fun addCastlingMoves(position: Position, from: Square, piece: Piece, rank: Int, out: ArrayList<Move>) {
        val rights = position.castling
        val isWhite = piece.color == Color.WHITE
        val kingsideRight = if (isWhite) CastlingRights.WHITE_KINGSIDE else CastlingRights.BLACK_KINGSIDE
        val queensideRight = if (isWhite) CastlingRights.WHITE_QUEENSIDE else CastlingRights.BLACK_QUEENSIDE

        // Kingside: e->g, rook h->f, squares f and g empty.
        if (rights and kingsideRight != 0) {
            val f1 = rank * 8 + 5
            val g1 = rank * 8 + 6
            val h1 = rank * 8 + 7
            val rook = position.board[h1]
            if (rook != null && rook.type == PieceType.ROOK && rook.color == piece.color &&
                position.board[f1] == null && position.board[g1] == null
            ) {
                if (!position.isSquareAttacked(Square(rank * 8 + 4), piece.color.opponent()) &&
                    !position.isSquareAttacked(Square(f1), piece.color.opponent()) &&
                    !position.isSquareAttacked(Square(g1), piece.color.opponent())
                ) {
                    addMove(out, from, Square(g1))
                }
            }
        }

        // Queenside: e->c, rook a->d, squares b, c, d empty.
        if (rights and queensideRight != 0) {
            val d1 = rank * 8 + 3
            val c1 = rank * 8 + 2
            val b1 = rank * 8 + 1
            val a1 = rank * 8 + 0
            val rook = position.board[a1]
            if (rook != null && rook.type == PieceType.ROOK && rook.color == piece.color &&
                position.board[d1] == null && position.board[c1] == null && position.board[b1] == null
            ) {
                if (!position.isSquareAttacked(Square(rank * 8 + 4), piece.color.opponent()) &&
                    !position.isSquareAttacked(Square(d1), piece.color.opponent()) &&
                    !position.isSquareAttacked(Square(c1), piece.color.opponent())
                ) {
                    addMove(out, from, Square(c1))
                }
            }
        }
    }

    private fun slidingMoves(position: Position, from: Square, piece: Piece, directions: Array<IntArray>, out: ArrayList<Move>) {
        val f = from.file
        val r = from.rank
        for (d in directions) {
            var nf = f + d[0]
            var nr = r + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val target = nr * 8 + nf
                val tp = position.board[target]
                if (tp == null) {
                    addMove(out, from, Square(target))
                } else {
                    if (tp.color != piece.color) addMove(out, from, Square(target))
                    break
                }
                nf += d[0]; nr += d[1]
            }
        }
    }
}
