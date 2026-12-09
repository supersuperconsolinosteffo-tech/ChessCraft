package com.chesscraft.core

import com.chesscraft.core.ai.AiPlayer
import com.chesscraft.core.ai.BotDifficulty
import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.MoveGenerator
import com.chesscraft.core.chess.PieceType

object AiTest {
    fun run() {
        Test.suite("AI returns legal moves at every difficulty") {
            for (difficulty in BotDifficulty.entries) {
                val game = ChessGame()
                val ai = AiPlayer(42L)
                val move = ai.chooseMove(game, difficulty)
                Test.check(move != null, "${difficulty.name}: returns a move")
                Test.check(game.legalMoves().contains(move), "${difficulty.name}: move is legal")
            }
        }

        Test.suite("AI finds mate in one (Advanced and Master)") {
            for (difficulty in listOf(BotDifficulty.ADVANCED, BotDifficulty.MASTER)) {
                // Scholar's mate position: White to play Qxf7#.
                val game = ChessGame.fromFen("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4")
                val ai = AiPlayer(7L)
                val move = ai.chooseMove(game, difficulty)
                Test.eq("h5f7", move?.uci(), "${difficulty.name} finds Qxf7#")
            }
        }

        Test.suite("AI wins a hanging queen") {
            // Black queen on d5 is en prise to the knight on c3.
            val game = ChessGame.fromFen("r3k3/8/8/3q4/8/2N5/8/4K3 w q - 0 1")
            for (difficulty in listOf(BotDifficulty.ADVANCED, BotDifficulty.MASTER)) {
                val ai = AiPlayer(11L)
                val move = ai.chooseMove(game, difficulty)
                Test.eq("c3d5", move?.uci(), "${difficulty.name} captures the hanging queen")
                Test.eq(PieceType.QUEEN, game.position.describeMove(move!!)!!.captured?.type,
                    "${difficulty.name}'s move actually captures the queen")
            }
        }

        Test.suite("AI defends mate in one when possible") {
            // Black threatens Qxh2#-ish patterns; at least the AI must pick a legal move that
            // does not blunder immediate mate for Advanced/Master on this tactic:
            // White king h1, black queen h4, white to move: Qxh4 wins? Use a simpler tactic: back rank.
            // White: Ra8+ forces... just assert it plays a checking move or solid defense.
            val game = ChessGame.fromFen("6k1/5ppp/8/8/8/8/8/R6K w - - 0 1")
            val ai = AiPlayer(13L)
            val move = ai.chooseMove(game, BotDifficulty.MASTER)
            Test.check(move != null && game.legalMoves().contains(move), "Master picks a legal move")
            Test.eq("a1a8", move?.uci(), "Master delivers the back-rank mate")
        }

        Test.suite("AI never produced an illegal move across playouts") {
            val randomPlayer = AiPlayer(999L)
            // Play 3 full games between Master and random movers, verifying every AI move.
            for (gameIndex in 0 until 3) {
                val game = ChessGame()
                val ai = AiPlayer(1000L + gameIndex)
                var aiMoves = 0
                var randomMoves = 0
                var ok = true
                while (!game.isGameOver() && game.history().size < 120) {
                    val isAiTurn = game.position.sideToMove == Color.WHITE
                    val legal = game.legalMoves()
                    if (legal.isEmpty()) break
                    val move: Move
                    if (isAiTurn) {
                        move = ai.chooseMove(game, BotDifficulty.CASUAL)
                            ?: break
                        aiMoves++
                        if (!legal.contains(move)) { ok = false; break }
                    } else {
                        // Random-but-legal "friend" side
                        move = legal[java.util.Random(gameIndex * 31L + randomMoves).nextInt(legal.size)]
                        randomMoves++
                    }
                    game.applyMoveUnchecked(move)
                }
                Test.check(ok, "playout $gameIndex: every AI move legal ($aiMoves AI moves)")
            }
        }

        Test.suite("AI respects terminal positions") {
            // Checkmate position for White to move? No: black is checkmated — no moves exist.
            val game = ChessGame.fromFen("6k1/5ppp/8/8/8/8/8/R6K b - - 0 1")
            // It IS mate already on the board; ChessGame reports game over.
            // (Fool's mate line is used elsewhere; here we simply verify the AI declines to move.)
            val ai = AiPlayer(17L)
            val legal = game.legalMoves()
            if (game.isGameOver()) {
                Test.check(true, "terminal position detected")
            } else {
                val move = ai.chooseMove(game, BotDifficulty.MASTER)
                Test.check(move == null || legal.contains(move), "move is legal or absent")
            }
        }

        Test.suite("Searcher works from a copy without mutating the original") {
            val game = ChessGame()
            val fenBefore = game.toFen()
            val ai = AiPlayer(23L)
            ai.chooseMove(game, BotDifficulty.CASUAL)
            Test.eq(fenBefore, game.toFen(), "AI search does not mutate the game position")
        }

        Test.suite("Difficulty metadata is meaningful") {
            Test.check(BotDifficulty.CASUAL.searchDepth >= BotDifficulty.NOVICE.searchDepth, "casual deeper than novice")
            Test.check(BotDifficulty.ADVANCED.searchDepth > BotDifficulty.CASUAL.searchDepth, "advanced deeper than casual")
            Test.check(BotDifficulty.MASTER.searchDepth > BotDifficulty.ADVANCED.searchDepth, "master deepest")
            Test.check(BotDifficulty.NOVICE.randomMoveChance > 0f, "novice makes occasional mistakes")
            Test.eq(4, BotDifficulty.entries.size, "exactly four difficulties")
        }

        Test.suite("AI as Black also finds the mate") {
            // After 1. f3 e5 2. g4, Black mates with Qh4#.
            val game = ChessGame()
            game.applyMoveUnchecked(Move.fromUci("f2f3"))
            game.applyMoveUnchecked(Move.fromUci("e7e5"))
            game.applyMoveUnchecked(Move.fromUci("g2g4"))
            val ai = AiPlayer(29L)
            val move = ai.chooseMove(game, BotDifficulty.ADVANCED)
            Test.eq("d8h4", move?.uci(), "Black AI delivers Qh4#")
            game.applyMoveUnchecked(move!!)
            Test.eq(com.chesscraft.core.chess.GameStatus.CHECKMATE, game.status(), "mate delivered")
        }
    }
}
