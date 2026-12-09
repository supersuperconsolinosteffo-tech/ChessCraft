package com.chesscraft.core

import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.GameResult
import com.chesscraft.core.chess.GameStatus

/** Resignation semantics added on top of the rules engine. */
object ResignationTest {
    fun run() {
        Test.suite("Resignation ends the game for the conceding side") {
            val game = ChessGame()
            Test.eq(GameStatus.ONGOING, game.status(), "fresh game is ongoing")
            game.resign(Color.WHITE)
            Test.eq(GameStatus.RESIGNED, game.status(), "status after white resigns")
            Test.eq(GameResult.BLACK_WIN, game.result(), "black wins after white resigns")
            Test.eq(Color.WHITE, game.resignedSide(), "resigned side recorded")

            game.resign(Color.BLACK)
            Test.eq(Color.WHITE, game.resignedSide(), "second resign call is ignored once the game is over")
        }

        Test.suite("Restart clears resignation") {
            val game = ChessGame()
            game.resign(Color.BLACK)
            Test.eq(GameResult.WHITE_WIN, game.result(), "white wins after black resigns")
            game.restart()
            Test.eq(GameStatus.ONGOING, game.status(), "restart restores ongoing state")
            Test.check(game.result() == null, "restart clears the result")
        }

        Test.suite("Restore from move list keeps resignation cleared") {
            val game = ChessGame()
            game.restoreFromMoves(listOf("e2e4", "e7e5", "g1f3"))
            Test.eq(GameStatus.ONGOING, game.status(), "restored game is ongoing")
            Test.check(!game.isGameOver(), "restored game not over")
        }
    }
}
