package com.chesscraft.core

import com.chesscraft.core.chess.CastlingRights
import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.GameResult
import com.chesscraft.core.chess.GameStatus
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Position
import com.chesscraft.core.chess.Square

private fun gameWithMoves(vararg ucis: String): ChessGame {
    val game = ChessGame()
    for (uci in ucis) game.applyMoveUnchecked(Move.fromUci(uci))
    return game
}

private fun fromFen(fen: String): ChessGame = ChessGame.fromFen(fen)

object RulesTest {
    fun run() {
        Test.suite("Starting position") {
            val game = ChessGame()
            Test.eq(20, game.legalMoves().size, "20 legal moves in the starting position")
            Test.eq(GameStatus.ONGOING, game.status(), "starting status is ONGOING")
            Test.eq(null, game.result(), "no result at start")
            Test.check(game.position.castling == 15, "all castling rights at start")
            Test.eq("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", game.toFen(), "starting FEN")
        }

        Test.suite("Square and UCI handling") {
            Test.eq("e4", Square.fromAlgebraic("e4").algebraic(), "e4 roundtrip")
            Test.eq("a1", Square.fromAlgebraic("a1").algebraic(), "a1 roundtrip")
            Test.eq("h8", Square.fromAlgebraic("h8").algebraic(), "h8 roundtrip")
            Test.eq("a1h8", Move(Square.fromAlgebraic("a1"), Square.fromAlgebraic("h8")).uci(), "move UCI")
            Test.eq(PieceType.QUEEN, Move.fromUci("e7e8q").promotion, "UCI promotion parse")
            Test.eq(false, Position.isValidFen("8/8/8/8/8/8/8/8 w - - 0 1"), "no kings = invalid FEN")
            Test.eq(true, Position.isValidFen(Position.START_FEN), "start FEN valid")
        }

        Test.suite("Check and checkmate detection") {
            // Fool's mate: 1. f3 e5 2. g4 Qh4#
            val game = gameWithMoves("f2f3", "e7e5", "g2g4", "d8h4")
            Test.eq(GameStatus.CHECKMATE, game.status(), "fool's mate ends in checkmate")
            Test.eq(GameResult.BLACK_WIN, game.result(), "fool's mate is a black win")
            Test.eq("Qh4#", game.history().last().san, "checkmate SAN carries #")
            Test.eq(true, game.history().last().isCheckmate, "history flags checkmate")

            // Scholar's mate
            val scholar = gameWithMoves("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7")
            Test.eq(GameStatus.CHECKMATE, scholar.status(), "scholar's mate ends in checkmate")
            Test.eq(GameResult.WHITE_WIN, scholar.result(), "scholar's mate is a white win")

            // Back rank mate
            val backRank = fromFen("6k1/5ppp/8/8/8/8/8/R6K w - - 0 1")
            backRank.applyMoveUnchecked(Move.fromUci("a1a8"))
            Test.eq(GameStatus.CHECKMATE, backRank.status(), "back rank rook mate")
            Test.eq("Ra8#", backRank.history().last().san, "back rank SAN")
        }

        Test.suite("Stalemate detection") {
            val stalemate = fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
            Test.eq(GameStatus.STALEMATE, stalemate.status(), "classic queen stalemate")
            Test.eq(GameResult.DRAW, stalemate.result(), "stalemate is a draw")

            val notStalemate = fromFen("7k/8/6K1/8/8/8/8/1R6 b - - 0 1")
            Test.eq(GameStatus.ONGOING, notStalemate.status(), "K+R vs K keeps the game going")
        }

        Test.suite("Castling legality") {
            // Both castles available
            val both = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
            val moves = both.legalMoves().map { it.uci() }
            Test.check(moves.contains("e1g1"), "white kingside castle legal")
            Test.check(moves.contains("e1c1"), "white queenside castle legal")
            both.applyMoveUnchecked(Move.fromUci("e1g1"))
            val afterCastle = both.position
            Test.eq(PieceType.KING, afterCastle.board[Square.fromAlgebraic("g1").index]?.type, "king lands on g1")
            Test.eq(PieceType.ROOK, afterCastle.board[Square.fromAlgebraic("f1").index]?.type, "rook lands on f1")
            Test.eq(null, afterCastle.board[Square.fromAlgebraic("e1").index], "e1 vacated")
            Test.eq(null, afterCastle.board[Square.fromAlgebraic("h1").index], "h1 vacated")
            Test.eq(CastlingRights.NONE, afterCastle.castling and 3, "white castling rights consumed")

            // Black castles queenside
            val blackCastle = fromFen("r3k2r/8/8/8/8/8/8/4K3 b kq - 0 1")
            blackCastle.applyMoveUnchecked(Move.fromUci("e8c8"))
            Test.eq(PieceType.KING, blackCastle.position.board[Square.fromAlgebraic("c8").index]?.type, "black king to c8")
            Test.eq(PieceType.ROOK, blackCastle.position.board[Square.fromAlgebraic("d8").index]?.type, "black rook to d8")

            // Cannot castle out of check
            val inCheck = fromFen("4r1k1/8/8/8/8/8/8/R3K2R w KQ - 0 1")
            val inCheckMoves = inCheck.legalMoves().map { it.uci() }
            Test.check(!inCheckMoves.contains("e1g1"), "no castling out of check (kingside)")
            Test.check(!inCheckMoves.contains("e1c1"), "no castling out of check (queenside)")

            // Cannot castle through check (kingside: f1 attacked by rook f8)
            val through = fromFen("5r1k/8/8/8/8/8/8/R3K2R w KQ - 0 1")
            val throughMoves = through.legalMoves().map { it.uci() }
            Test.check(!throughMoves.contains("e1g1"), "cannot castle through attacked f1")
            Test.check(throughMoves.contains("e1c1"), "queenside castle still legal")

            // Cannot castle into check (kingside: g1 attacked by bishop c5)
            val into = fromFen("6k1/8/8/2b5/8/8/8/R3K2R w KQ - 0 1")
            val intoMoves = into.legalMoves().map { it.uci() }
            Test.check(!intoMoves.contains("e1g1"), "cannot castle into attacked g1")

            // Queenside cannot castle through d1 attacked by rook d8
            val qThrough = fromFen("3r2k1/8/8/8/8/8/8/R3K2R w KQ - 0 1")
            val qMoves = qThrough.legalMoves().map { it.uci() }
            Test.check(!qMoves.contains("e1c1"), "cannot castle through attacked d1")
            Test.check(qMoves.contains("e1g1"), "kingside castle still legal")

            // Rights lost on king move
            val kingMove = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
            kingMove.applyMoveUnchecked(Move.fromUci("e1e2"))
            Test.eq(CastlingRights.NONE, kingMove.position.castling and 3, "white rights lost after king moves")

            // Rights lost on rook move
            val rookMove = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
            rookMove.applyMoveUnchecked(Move.fromUci("h1g1"))
            Test.eq(CastlingRights.WHITE_QUEENSIDE, rookMove.position.castling and 3, "kingside right lost after h1 rook moves")

            // Black rights lost when h8 rook moves
            val blackRookMove = fromFen("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1")
            blackRookMove.applyMoveUnchecked(Move.fromUci("h8g8"))
            Test.eq(CastlingRights.BLACK_QUEENSIDE, blackRookMove.position.castling and 12, "black kingside right lost after h8 rook moves")
        }

        Test.suite("En passant") {
            // White can capture e.p.
            val ep = fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
            val moves = ep.legalMoves().map { it.uci() }
            Test.check(moves.contains("e5d6"), "en passant capture available")
            val info = ep.applyMoveUnchecked(Move.fromUci("e5d6"))
            Test.eq(true, info.isEnPassant, "flagged as en passant")
            Test.eq(PieceType.PAWN, info.captured?.type, "captured pawn reported")
            Test.eq("d5", info.capturedSquare?.algebraic(), "captured pawn was on d5")
            Test.eq(null, ep.position.board[Square.fromAlgebraic("d5").index], "captured pawn removed from d5")
            Test.eq(PieceType.PAWN, ep.position.board[Square.fromAlgebraic("d6").index]?.type, "white pawn lands on d6")

            // En passant that would expose the king to a rook is ILLEGAL (discovered check):
            // white king a5, black rook h5, white pawn e5 vs black pawn d5; capturing e.p.
            // removes both pawns from rank 5 and opens a5-h5.
            val illegal = fromFen("8/8/8/K2pP2r/8/8/8/6k1 w - d6 0 1")
            val illegalMoves = illegal.legalMoves().map { it.uci() }
            Test.check(!illegalMoves.contains("e5d6"), "en passant pinned capture is illegal")
            Test.check(illegalMoves.contains("e5e6"), "normal pawn push still legal")

            // En passant from the black side
            val epBlack = fromFen("4k3/8/8/8/3Pp3/8/8/4K3 b - d3 0 1")
            val blackMoves = epBlack.legalMoves().map { it.uci() }
            Test.check(blackMoves.contains("e4d3"), "black en passant capture available")

            // En passant SAN
            val epSan = fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
            epSan.applyMoveUnchecked(Move.fromUci("e5d6"))
            Test.eq("exd6", epSan.history().last().san, "en passant SAN")
        }

        Test.suite("Promotion") {
            for (promo in listOf("q", "r", "b", "n")) {
                val p = fromFen("8/P7/8/8/8/8/k6K/8 w - - 0 1")
                val moves = p.legalMoves().map { it.uci() }
                Test.check(moves.contains("a7a8$promo"), "promotion to $promo is legal")
                val game = fromFen("8/P7/8/8/8/8/k6K/8 w - - 0 1")
                game.applyMoveUnchecked(Move.fromUci("a7a8$promo"))
                val expected = when (promo) {
                    "q" -> PieceType.QUEEN
                    "r" -> PieceType.ROOK
                    "b" -> PieceType.BISHOP
                    else -> PieceType.KNIGHT
                }
                Test.eq(expected, game.position.board[Square.fromAlgebraic("a8").index]?.type,
                    "pawn became a $expected")
            }
            // Promotion SAN
            val promoSan = fromFen("8/P7/8/8/8/8/k6K/8 w - - 0 1")
            promoSan.applyMoveUnchecked(Move.fromUci("a7a8q"))
            Test.eq("a8=Q+", promoSan.history().last().san, "promotion SAN with check")

            // Black promotion on the h-file
            val blackPromo = fromFen("k7/8/8/8/8/2K5/7p/8 b - - 0 1")
            val blackMoves = blackPromo.legalMoves().map { it.uci() }
            Test.check(blackMoves.contains("h2h1q"), "black promotion available")

            // Black promotion with capture (pawn g2 takes knight h1)
            val blackCapPromo = fromFen("k7/8/8/8/8/2K5/6p1/7N b - - 0 1")
            val capMoves = blackCapPromo.legalMoves().map { it.uci() }
            Test.check(capMoves.contains("g2h1q"), "black promotion capture available")
        }

        Test.suite("Pinned pieces") {
            // Knight pinned by rook along the file; may not move
            val pinned = fromFen("4r1k1/8/8/8/8/8/4N3/4K2R w K - 0 1")
            val moves = pinned.legalMoves().map { it.uci() }
            Test.check(!moves.contains("e2f4"), "pinned knight cannot move")
            Test.check(!moves.contains("e2g3"), "pinned knight cannot move (2)")
            Test.check(!moves.contains("e2g1"), "pinned knight cannot move (3)")
            Test.check(moves.any { it.startsWith("h1") || it.startsWith("e1") }, "unpinned pieces still move")

            // Diagonal pin on a bishop against the king
            val diagPin = fromFen("6k1/8/8/8/8/2B5/8/K7 w - - 0 1")
            Test.check(diagPin.legalMoves().any { it.uci().startsWith("c3") }, "unpinned bishop moves freely")
        }

        Test.suite("Draw rules") {
            // Fifty-move rule
            val fifty = fromFen("8/8/8/8/8/8/R7/4K2k w - - 99 60")
            fifty.applyMoveUnchecked(Move.fromUci("a2a1"))
            Test.eq(GameStatus.DRAW_FIFTY_MOVE, fifty.status(), "fifty-move rule triggers at halfmove 100")
            Test.eq(GameResult.DRAW, fifty.result(), "fifty-move rule is a draw")

            // Insufficient material: K vs K
            val kvk = fromFen("8/8/8/8/8/8/8/4K2k w - - 0 1")
            Test.eq(GameStatus.DRAW_INSUFFICIENT_MATERIAL, kvk.status(), "K vs K is insufficient")

            // K+B vs K
            val kvb = fromFen("8/8/8/8/8/8/8/4KB1k w - - 0 1")
            Test.eq(GameStatus.DRAW_INSUFFICIENT_MATERIAL, kvb.status(), "K+B vs K is insufficient")

            // K+N vs K
            val kvn = fromFen("8/8/8/8/8/8/8/4KN1k w - - 0 1")
            Test.eq(GameStatus.DRAW_INSUFFICIENT_MATERIAL, kvn.status(), "K+N vs K is insufficient")

            // K+B vs K+B same colored bishops (b1 and d1 are the same color)
            val sameColoredBishops = fromFen("7k/8/8/8/8/8/8/1B1b1K2 w - - 0 1")
            Test.eq(GameStatus.DRAW_INSUFFICIENT_MATERIAL, sameColoredBishops.status(), "K+B vs K+B same color drawn")

            // K+B vs K+B opposite colored bishops is NOT auto-drawn
            val oppositeBishops = fromFen("7k/8/8/8/8/8/8/1Bb1K3 w - - 0 1")
            Test.eq(GameStatus.ONGOING, oppositeBishops.status(), "K+B vs K+B opposite color not auto-drawn")

            // K+N vs K+N is NOT insufficient (a mate sequence exists)
            val kvnNvn = fromFen("7k/8/8/8/8/8/8/N4KN1 w - - 0 1")
            Test.eq(GameStatus.ONGOING, kvnNvn.status(), "K+N vs K+N is not auto-drawn")

            // Threefold repetition
            val rep = gameWithMoves("g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8")
            Test.eq(GameStatus.DRAW_REPETITION, rep.status(), "threefold repetition triggers")
            Test.eq(GameResult.DRAW, rep.result(), "repetition is a draw")
        }

        Test.suite("SAN notation") {
            val g = ChessGame()
            g.applyMoveUnchecked(Move.fromUci("e2e4"))
            Test.eq("e4", g.history().last().san, "pawn move SAN")
            g.applyMoveUnchecked(Move.fromUci("c7c5"))
            Test.eq("c5", g.history().last().san, "black pawn SAN")
            g.applyMoveUnchecked(Move.fromUci("g1f3"))
            Test.eq("Nf3", g.history().last().san, "knight SAN")

            val castle = gameWithMoves("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "e1g1")
            Test.eq("O-O", castle.history().last().san, "kingside castle SAN")

            val castleQ = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
            castleQ.applyMoveUnchecked(Move.fromUci("e1c1"))
            Test.eq("O-O-O", castleQ.history().last().san, "queenside castle SAN")

            // Pawn capture SAN includes the originating file
            val pawnCapture = gameWithMoves("e2e4", "d7d5", "e4d5")
            Test.eq("exd5", pawnCapture.history().last().san, "pawn capture SAN")

            // Disambiguation between knights on different files
            val knightDis = fromFen("r3k3/8/8/3p4/8/2N1N3/8/4K3 w - - 0 1")
            knightDis.applyMoveUnchecked(Move.fromUci("c3d5"))
            Test.eq("Ncxd5", knightDis.history().last().san, "knight disambiguation by file")

            // Check and mate suffixes
            val checkSuffix = gameWithMoves("f2f3", "e7e6", "g2g4", "d8h4")
            Test.eq("Qh4#", checkSuffix.history().last().san, "mate suffix")
        }

        Test.suite("Move describe flags") {
            val ep = fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
            val epMove = Move.fromUci("e5d6")
            val plan = ep.position.describeMove(epMove)!!
            Test.eq(true, plan.isEnPassant, "ep plan flagged")
            Test.eq(true, plan.isCapture, "ep is a capture")
            Test.eq("d5", plan.capturedSquare?.algebraic(), "ep captured square")

            val fresh = ChessGame()
            val doublePush = fresh.position.describeMove(Move.fromUci("e2e4"))!!
            Test.eq(true, doublePush.isDoublePush, "double push flagged")

            val castlePlan = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
                .position.describeMove(Move.fromUci("e1g1"))!!
            Test.eq(true, castlePlan.isCastleKingside, "kingside castle flagged")

            val castlePlanQ = fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
                .position.describeMove(Move.fromUci("e1c1"))!!
            Test.eq(true, castlePlanQ.isCastleQueenside, "queenside castle flagged")

            val promoPlan = fromFen("8/P7/8/8/8/8/k6K/8 w - - 0 1")
                .position.describeMove(Move.fromUci("a7a8q"))!!
            Test.eq(PieceType.QUEEN, promoPlan.promotion, "promotion piece carried in plan")
        }

        Test.suite("FEN roundtrip") {
            val fens = listOf(
                Position.START_FEN,
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
                "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
                "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1",
                "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
                "8/8/8/8/8/8/4k3/4K3 b - - 40 72",
            )
            for (fen in fens) {
                val game = fromFen(fen)
                Test.eq(fen, game.toFen(), "FEN roundtrip: $fen")
            }
        }

        Test.suite("Zobrist consistency") {
            val random = java.util.Random(12345)
            val game = ChessGame()
            var consistent = true
            var iterations = 0
            while (iterations < 120 && consistent) {
                iterations++
                val moves = game.legalMoves()
                if (moves.isEmpty() || game.isGameOver()) {
                    game.restart()
                    continue
                }
                val move = moves[random.nextInt(moves.size)]
                game.applyMoveUnchecked(move)
                if (game.position.zobrist != game.position.recomputeZobrist()) {
                    consistent = false
                }
            }
            Test.check(consistent, "incremental Zobrist matches recompute across 120 random moves")
        }

        Test.suite("Restore from move list (autosave resume)") {
            val original = gameWithMoves("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6")
            val ucis = original.moveUcis()
            val restored = ChessGame()
            Test.eq(true, restored.restoreFromMoves(ucis), "restore succeeds")
            Test.eq(original.toFen(), restored.toFen(), "restored game matches FEN")
            Test.eq(original.moveSans(), restored.moveSans(), "restored game matches SAN history")

            val corrupt = ChessGame()
            Test.eq(false, corrupt.restoreFromMoves(listOf("e2e4", "e7e9")), "invalid move rejected")
            Test.eq(Position.START_FEN, corrupt.toFen(), "corrupt save resets to clean start")
        }

        Test.suite("Resignation and restart semantics") {
            val game = gameWithMoves("f2f3", "e7e5", "g2g4", "d8h4")
            Test.eq(GameResult.BLACK_WIN, game.result(), "checkmate result before restart")
            game.restart()
            Test.eq(Position.START_FEN, game.toFen(), "restart resets the board")
            Test.eq(GameStatus.ONGOING, game.status(), "restart resets status")
            Test.eq(0, game.history().size, "restart clears history")
        }

        Test.suite("Captured piece tracking") {
            val game = gameWithMoves("e2e4", "d7d5", "e4d5", "d8d5")
            val whiteCaptures = game.capturedBy(Color.WHITE)
            val blackCaptures = game.capturedBy(Color.BLACK)
            Test.eq(1, whiteCaptures.size, "white captured one piece")
            Test.eq(PieceType.PAWN, whiteCaptures.first().type, "white captured a pawn")
            Test.eq(1, blackCaptures.size, "black captured one piece")
            Test.eq(PieceType.PAWN, blackCaptures.first().type, "black captured a pawn")
        }
    }
}
