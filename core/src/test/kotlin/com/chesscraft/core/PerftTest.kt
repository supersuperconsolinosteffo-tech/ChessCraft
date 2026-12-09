package com.chesscraft.core

import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.MoveGenerator
import com.chesscraft.core.chess.Position
import com.chesscraft.core.chess.Undo

/**
 * Bulk-counted move generation (perft) against the standard reference positions from the
 * chessprogramming wiki perft suite. This exercises every rule including pins, castling
 * legality and en-passant discovered checks.
 */
private fun perft(position: Position, depth: Int): Long {
    if (depth == 0) return 1L
    if (depth == 1) return MoveGenerator.legalMoves(position).size.toLong()
    var nodes = 0L
    for (move in MoveGenerator.legalMoves(position)) {
        val undo = position.make(move)
        nodes += perft(position, depth - 1)
        position.unmake(undo)
    }
    return nodes
}

object PerftTest {
    fun run() {
        Test.suite("Perft: starting position") {
            val p = Position.start()
            Test.eq(20L, perft(p, 1), "startpos perft(1) = 20")
            Test.eq(400L, perft(p, 2), "startpos perft(2) = 400")
            Test.eq(8902L, perft(p, 3), "startpos perft(3) = 8902")
        }

        Test.suite("Perft: kiwipete (castling & tactics)") {
            val p = Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
            Test.eq(48L, perft(p, 1), "kiwipete perft(1) = 48")
            Test.eq(2039L, perft(p, 2), "kiwipete perft(2) = 2039")
            Test.eq(97862L, perft(p, 3), "kiwipete perft(3) = 97862")
        }

        Test.suite("Perft: en-passant pin position") {
            val p = Position.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1")
            Test.eq(14L, perft(p, 1), "en passant pos perft(1) = 14")
            Test.eq(191L, perft(p, 2), "en passant pos perft(2) = 191")
            Test.eq(2812L, perft(p, 3), "en passant pos perft(3) = 2812")
        }

        Test.suite("Perft: promotion-heavy position") {
            val p = Position.fromFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1")
            Test.eq(6L, perft(p, 1), "promotion pos perft(1) = 6")
            Test.eq(264L, perft(p, 2), "promotion pos perft(2) = 264")
            Test.eq(9467L, perft(p, 3), "promotion pos perft(3) = 9467")
        }

        Test.suite("Perft: bishop/knight chaos position") {
            val p = Position.fromFen("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8")
            Test.eq(44L, perft(p, 1), "pos5 perft(1) = 44")
            Test.eq(1486L, perft(p, 2), "pos5 perft(2) = 1486")
            Test.eq(62379L, perft(p, 3), "pos5 perft(3) = 62379")
        }

        Test.suite("Perft: symmetrical endgame position") {
            val p = Position.fromFen("r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10")
            Test.eq(46L, perft(p, 1), "pos6 perft(1) = 46")
            Test.eq(2079L, perft(p, 2), "pos6 perft(2) = 2079")
        }

        Test.suite("Perft: unmake restores positions exactly") {
            val start = Position.start()
            val startKey = start.recomputeZobrist()
            val uciMoves = listOf(
                "e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6", "e1g1", "f8e7",
                "f1e1", "b7b5", "a4b3", "d7d6", "c2c3", "e8g8", "h2h3", "c6b8", "d2d4", "b8d7",
            )
            val undos = ArrayList<Undo>()
            var ok = true
            for (uci in uciMoves) {
                val move = Move.fromUci(uci)
                if (!MoveGenerator.legalMoves(start).contains(move)) {
                    Test.check(false, "move $uci is legal in the unwind test")
                    ok = false
                    break
                }
                undos.add(start.make(move))
            }
            if (ok) {
                for (undo in undos.asReversed()) start.unmake(undo)
                Test.eq(startKey, start.zobrist, "full unmake restores incremental Zobrist key")
                Test.eq(startKey, start.recomputeZobrist(), "full unmake matches recomputed Zobrist key")
                val fresh = Position.start()
                var identical = true
                for (i in 0 until 64) {
                    if (start.board[i] != fresh.board[i]) { identical = false; break }
                }
                Test.check(identical, "full unmake restores the exact starting board")
                Test.eq(fresh.castling, start.castling, "full unmake restores castling rights")
                Test.eq(fresh.sideToMove, start.sideToMove, "full unmake restores side to move")
                Test.eq(fresh.halfmoveClock, start.halfmoveClock, "full unmake restores halfmove clock")
                Test.eq(fresh.fullmoveNumber, start.fullmoveNumber, "full unmake restores fullmove number")
            }
        }
    }
}
