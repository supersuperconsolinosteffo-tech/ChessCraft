package com.chesscraft.core

import com.chesscraft.core.anim.AnimationTimeline
import com.chesscraft.core.anim.MoveAnimator
import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Move
import kotlin.random.Random

/**
 * Whole-game soak tests: play full pseudo-random games, build and complete every
 * animation timeline the moves produce, and verify save/restore fidelity on real
 * game sequences. Catches crashes in rare-but-legal position classes that curated
 * scenarios miss (e.g. castling after rook moves, en passant after a double pawn
 * push next to an enemy pawn, promotions mid-combination).
 */
object SoakTest {

    private fun runTimelineToEnd(tl: AnimationTimeline, maxSeconds: Float = 9f) {
        val dt = 1f / 240f
        var simulated = 0f
        while (!tl.finished && simulated < maxSeconds) {
            tl.update(dt)
            simulated += dt
        }
        check(tl.finished) { "animation did not finish within the simulation cap" }
    }

    fun run() {
        Test.suite("Soak: full games with animation construction never crash and restore exactly") {
            var gamesWithCastle = 0
            var gamesWithPromotion = 0
            var gamesWithEnPassant = 0

            for (seed in 1..36) {
                val random = Random(seed * 104729 + 7)
                val game = ChessGame()
                var plies = 0
                var castled = false
                var promoted = false
                var enPassant = false

                while (!game.isGameOver() && plies < 220) {
                    val legal = game.legalMoves()
                    if (legal.isEmpty()) break
                    // Prefer captures/checks sometimes to exercise combat animations.
                    val forcing = legal.filter { move ->
                        game.position.pieceAt(move.to) != null
                    }
                    val pool = if (forcing.isNotEmpty() && random.nextFloat() < 0.55f) forcing else legal
                    val move: Move = pool[random.nextInt(pool.size)]
                    val info = game.applyMove(move)

                    castled = castled || info.isCastle
                    promoted = promoted || info.promotion != null
                    enPassant = enPassant || info.isEnPassant

                    val tl = MoveAnimator.build(info)
                    runTimelineToEnd(tl)
                    if (info.promotion != null) {
                        runTimelineToEnd(MoveAnimator.buildPromotion(info.move.to, info.promotion!!, info.moved.color))
                    }
                    plies++
                }

                gamesWithCastle += if (castled) 1 else 0
                gamesWithPromotion += if (promoted) 1 else 0
                gamesWithEnPassant += if (enPassant) 1 else 0

                // Save/restore fidelity: replaying the UCI list must land on the same FEN.
                val fenBefore = game.toFen()
                val clone = ChessGame()
                val ok = clone.restoreFromMoves(game.moveUcis())
                Test.check(ok, "random game $seed: restoreFromMoves succeeds")
                Test.eq(fenBefore, clone.toFen(), "random game $seed: replay lands on the identical FEN")
            }

            // The soak run as a whole must have exercised the marquee animation families.
            Test.check(gamesWithCastle > 0, "at least one soaked game castled (got $gamesWithCastle)")
            Test.check(gamesWithPromotion > 0, "at least one soaked game promoted (got $gamesWithPromotion)")
            Test.check(gamesWithEnPassant > 0, "at least one soaked game captured en passant (got $gamesWithEnPassant)")
        }
    }
}
