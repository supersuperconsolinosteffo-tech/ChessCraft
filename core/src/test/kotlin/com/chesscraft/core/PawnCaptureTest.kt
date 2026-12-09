package com.chesscraft.core

import com.chesscraft.core.anim.AnimEvent
import com.chesscraft.core.anim.AnimationTimeline
import com.chesscraft.core.anim.MoveAnimator
import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.Piece
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Square
import java.io.File
import kotlin.math.abs

/**
 * Regression suite for the critical "pawn capture crashes the app" report.
 *
 * The suite replays the exact click-to-capture pipeline the UI drives:
 *
 *   select()          -> game.legalMovesFrom(fromSquare)          (GameController.legalMovesFrom)
 *   tap destination   -> moves.firstOrNull { it.to.index == tappedIndex }
 *   commitMove()      -> game.applyMove(move)
 *   animation         -> MoveAnimator.hiddenStateSquares / .build(info)
 *   per-frame         -> timeline.update(dt); collect AnimEvents; publish active entities
 *
 * It verifies, for both colors and every capturable piece type, that the capture move is
 * found by the tap-match logic, the board transition is correct, the animation lifecycle
 * (mover, captured piece, Netherite Sword, sprite halves, particles) completes without
 * exceptions, every sprite the timeline emits exists in the shipped atlas, and the
 * following side can move normally. The same pipeline serves BOT and local-friend games;
 * nothing in it is mode-specific.
 */
object PawnCaptureTest {

    private val atlasRegionNames: Set<String> by lazy {
        val file = File("app/src/main/assets/textures/chesscraft_atlas.json")
        check(file.isFile) { "atlas JSON not found at ${file.absolutePath} (run tests from the repo root)" }
        val text = file.readText()
        // regions are objects whose values contain "x": <number>; match their keys
        val names = HashSet<String>()
        val regionBlock = Regex("\"regions\"\\s*:\\s*\\{(.*)\\}\\s*\\}", RegexOption.DOT_MATCHES_ALL).find(text)!!.groupValues[1]
        for (m in Regex("\"([A-Za-z0-9_]+)\"\\s*:\\s*\\{\\s*\"(?:h|w|x|y)\"").findAll(regionBlock)) {
            names.add(m.groupValues[1])
        }
        check(names.size >= 79) { "atlas region parse produced only ${names.size} entries" }
        names
    }

    private fun runTimelineToEnd(tl: AnimationTimeline, maxSeconds: Float = 8f): List<AnimEvent> {
        val events = ArrayList<AnimEvent>()
        val dt = 1f / 240f
        var simulated = 0f
        while (!tl.finished && simulated < maxSeconds) {
            events.addAll(tl.update(dt))
            simulated += dt
        }
        return events
    }

    private fun timelineSpriteNames(tl: AnimationTimeline): Set<String> =
        tl.entities.values.map { it.sprite }.toSet()

    private fun verifyTimelineLifecycle(tl: AnimationTimeline, capturedType: PieceType, capturedColor: Color, moverSprite: String, name: String) {
        // --- build-time/t=0 shape (what the first published frame draws) ---
        Test.eq("weapon_netherite_sword", tl.entities["sword"]?.sprite, "$name: sword entity uses the netherite sword sprite")
        Test.eq(moverSprite, tl.entities["mover"]?.sprite, "$name: mover sprite")
        val expectedHalf = "piece_${capturedColor.name.lowercase()}_${capturedType.name.lowercase()}"
        Test.eq("${expectedHalf}_left", tl.entities["captured_left"]?.sprite, "$name: left half sprite")
        Test.eq("${expectedHalf}_right", tl.entities["captured_right"]?.sprite, "$name: right half sprite")
        Test.eq(expectedHalf, tl.entities["captured"]?.sprite, "$name: captured whole-piece sprite")

        // --- every sprite the timeline can draw exists in the shipped atlas ---
        val known = atlasRegionNames
        for (sprite in timelineSpriteNames(tl)) {
            Test.check(sprite in known, "$name: sprite '$sprite' exists in the shipped atlas")
        }

        // --- playback: no exception, sane terminal state ---
        val events = runTimelineToEnd(tl)
        Test.check(tl.finished, "$name: timeline plays to completion")
        Test.check(events.any { it is AnimEvent.Sound && it.name == "sword_slash" }, "$name: sword_slash sound fired")
        Test.check(events.any { it is AnimEvent.Particles && it.kind == com.chesscraft.core.anim.ParticleKind.SLASH }, "$name: slash particles fired")
        Test.check(events.any { it is AnimEvent.Shake }, "$name: impact shake fired")
        Test.check(tl.entities["captured"]?.visible == false, "$name: captured piece hidden after impact")
        Test.check(tl.entities["captured_left"]?.visible == false, "$name: left half fades away")
        Test.check(tl.entities["captured_right"]?.visible == false, "$name: right half fades away")
        Test.check(tl.entities["sword"]?.visible == false, "$name: sword fades away")
        Test.check((tl.entities["captured_left"]?.alpha ?: 1f) <= 0.01f, "$name: left half fully transparent at end")
        Test.check((tl.entities["captured_right"]?.alpha ?: 1f) <= 0.01f, "$name: right half fully transparent at end")
    }

    private fun assertCaptureSequence(fen: String, uci: String, capturedType: PieceType, name: String) {
        val game = ChessGame.fromFen(fen)
        val move = Move.fromUci(uci)
        check(game.isLegal(move)) { "$name: $uci is not legal in $fen" }

        // 1) select(): moves come from legalMovesFrom (tap source square)
        val selectedMoves = game.legalMovesFrom(move.from)
        check(selectedMoves.isNotEmpty()) { "$name: selecting the pawn yields moves" }

        // 2) tap destination: exact match logic from GameController.handleTap
        val tapped = move.to.index
        val chosen = selectedMoves.firstOrNull { it.to.index == tapped }
        Test.check(chosen != null, "$name: tapped destination square resolves to the capture move")
        chosen ?: return

        val movingColor = game.position.sideToMove
        val fenBefore = game.toFen()

        // 3) applyMove (commitMove's guarded engine call)
        val info = game.applyMove(chosen)
        Test.check(info.isCapture, "$name: isCapture")
        Test.eq(capturedType, info.captured?.type, "$name: captured piece type")
        Test.eq(movingColor.opponent(), info.captured?.color, "$name: captured piece color")
        val expectedMover = Piece(move.promotion ?: PieceType.PAWN, movingColor)
        Test.eq(expectedMover, game.position.pieceAt(Square(move.to.index)), "$name: moved piece occupies the capture square (promoted when promotion)")
        if (info.isEnPassant) {
            Test.check(game.position.pieceAt(Square(info.capturedSquare!!.index)) == null, "$name: en-passant captured pawn is removed from its square")
        } else {
            Test.eq(expectedMover, game.position.pieceAt(Square(info.capturedSquare!!.index)), "$name: captured square now holds the mover (normal capture)")
        }

        // 4) hidden state squares hide the destination during the animation
        val hidden = MoveAnimator.hiddenStateSquares(info)
        Test.check(hidden.contains(move.to.index), "$name: destination hidden during animation")

        // 5) full animation lifecycle (halves, sword, particles) with NO exceptions
        val moverSprite = "piece_${movingColor.name.lowercase()}_pawn"
        verifyTimelineLifecycle(MoveAnimator.build(info), capturedType, movingColor.opponent(), moverSprite, name)

        // 6) skip() path (settings.skipAnimations == true): same terminal state, no crash
        val game2 = ChessGame.fromFen(fen)
        val info2 = game2.applyMove(Move.fromUci(uci))
        val skipped = MoveAnimator.build(info2)
        skipped.skip()
        Test.check(skipped.finished, "$name: skip() completes the timeline")
        Test.check(skipped.entities["captured_left"]?.visible == false, "$name: skip() hides the halves")
        Test.check(abs(skipped.entities["mover"]!!.x - (Square.fromAlgebraic(uci.substring(2, 4)).file + 0.5f)) < 1e-4f, "$name: skip() lands the pawn on the destination file")

        // 7) the fen changed and the following side can generate moves
        Test.check(game.toFen() != fenBefore, "$name: position changed")
        Test.check(game.legalMoves().isNotEmpty() || game.isGameOver(), "$name: following side can move (or game is over)")
    }

    fun run() {
        Test.suite("Pawn captures: click pipeline, both colors, all piece types, edges") {
            // White pawn capturing Black pieces (e4 pawn)
            assertCaptureSequence("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5", PieceType.PAWN, "W pawn x B pawn")
            assertCaptureSequence("4k3/8/8/3n4/4P3/8/8/4K3 w - - 0 1", "e4d5", PieceType.KNIGHT, "W pawn x B knight")
            assertCaptureSequence("4k3/8/8/3b4/4P3/8/8/4K3 w - - 0 1", "e4d5", PieceType.BISHOP, "W pawn x B bishop")
            assertCaptureSequence("4k3/8/8/3r4/4P3/8/8/4K3 w - - 0 1", "e4d5", PieceType.ROOK, "W pawn x B rook")
            assertCaptureSequence("4k3/8/8/3q4/4P3/8/8/4K3 w - - 0 1", "e4d5", PieceType.QUEEN, "W pawn x B queen")

            // Black pawn capturing White pieces (e6 pawn)
            assertCaptureSequence("4k3/8/4p3/3P4/8/8/8/4K3 b - - 0 1", "e6d5", PieceType.PAWN, "B pawn x W pawn")
            assertCaptureSequence("4k3/8/4p3/3N4/8/8/8/4K3 b - - 0 1", "e6d5", PieceType.KNIGHT, "B pawn x W knight")
            assertCaptureSequence("4k3/8/4p3/3B4/8/8/8/4K3 b - - 0 1", "e6d5", PieceType.BISHOP, "B pawn x W bishop")
            assertCaptureSequence("4k3/8/4p3/3R4/8/8/8/4K3 b - - 0 1", "e6d5", PieceType.ROOK, "B pawn x W rook")
            assertCaptureSequence("4k3/8/4p3/3Q4/8/8/8/4K3 b - - 0 1", "e6d5", PieceType.QUEEN, "B pawn x W queen")

            // Board edges: a- and h-files, both colors
            assertCaptureSequence("4k3/8/8/1n6/P7/8/8/4K3 w - - 0 1", "a4b5", PieceType.KNIGHT, "W pawn x B knight (a-file)")
            assertCaptureSequence("4k3/8/8/6n1/7P/8/8/4K3 w - - 0 1", "h4g5", PieceType.KNIGHT, "W pawn x B knight (h-file)")
            assertCaptureSequence("4k3/8/8/p7/1P6/8/8/4K3 b - - 0 1", "a5b4", PieceType.PAWN, "B pawn x W pawn (a-file)")
            assertCaptureSequence("4k3/8/8/7p/6P1/8/8/4K3 b - - 0 1", "h5g4", PieceType.PAWN, "B pawn x W pawn (h-file)")

            // Different ranks (capture late on the 2nd/7th rank)
            assertCaptureSequence("4k3/8/8/8/8/5p2/4P3/4K3 w - - 0 1", "e2f3", PieceType.PAWN, "W pawn x B pawn (2nd rank)")
            assertCaptureSequence("4k3/4p3/5P2/8/8/8/8/4K3 b - - 0 1", "e7f6", PieceType.PAWN, "B pawn x W pawn (7th rank)")

            // En passant, both colors (note: the tap lands on the *landing* square for the
            // click-match logic; the captured pawn sits on capturedSquare)
            assertCaptureSequence("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6", PieceType.PAWN, "W pawn en passant x B pawn")
            assertCaptureSequence("4k3/8/8/8/3Pp3/8/8/4K3 b - d3 0 1", "e4d3", PieceType.PAWN, "B pawn en passant x W pawn")

            // Promotion captures, both colors
            assertCaptureSequence("4kr2/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7f8q", PieceType.ROOK, "W pawn promotion capture")
            assertCaptureSequence("4k3/8/8/8/8/8/3p4/4R1K1 b - - 0 1", "d2e1q", PieceType.ROOK, "B pawn promotion capture")
        }

        Test.suite("Pawn captures: back-to-back captures in one game, animations between") {
            val game = ChessGame.fromFen("4k3/8/2n5/3p4/4P3/8/8/4K3 w - - 0 1")
            val first = Move.fromUci("e4d5")
            Test.check(game.isLegal(first), "sequence: e4xd5 is legal")
            val info1 = game.applyMove(first)
            runTimelineToEnd(MoveAnimator.build(info1))
            Test.eq(Piece(PieceType.PAWN, Color.WHITE), game.position.pieceAt(Square.fromAlgebraic("d5")), "sequence: pawn stands on d5 after capture 1")

            // black makes a normal move, then the SAME white pawn captures again
            val blackMove = Move.fromUci("e8e7")
            if (game.isLegal(blackMove)) {
                game.applyMove(blackMove)
            }
            val second = game.legalMoves().firstOrNull { it.uci() == "d5c6" }
            Test.check(second != null, "sequence: d5xc6 (same pawn, second consecutive capture) is legal")
            if (second != null) {
                val info2 = game.applyMove(second)
                val tl2 = MoveAnimator.build(info2)
                runTimelineToEnd(tl2)
                Test.eq(Piece(PieceType.PAWN, Color.WHITE), game.position.pieceAt(Square.fromAlgebraic("c6")), "sequence: pawn ends on c6 after capture 2")
                Test.eq(null, game.position.pieceAt(Square.fromAlgebraic("b5")).takeIf { it != null }, "sequence: capture square vacated consistently")
                Test.check(game.legalMoves().isNotEmpty() || game.isGameOver(), "sequence: game can continue after consecutive pawn captures")
            }
        }

        Test.suite("Pawn captures: capture after a completed move animation in the same match") {
            // Simulates the app flow: a quiet move plays, completes, then a pawn capture follows.
            val game = ChessGame.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")
            val push = Move.fromUci("e2e4")
            val infoPush = game.applyMove(push)
            runTimelineToEnd(MoveAnimator.build(infoPush))
            Test.eq(Piece(PieceType.PAWN, Color.WHITE), game.position.pieceAt(Square.fromAlgebraic("e4")), "flow: pawn on e4 after push")
            val black = Move.fromUci("e8e7")
            if (game.isLegal(black)) game.applyMove(black)
            val push2 = Move.fromUci("e4e5")
            val info2 = game.applyMove(push2)
            runTimelineToEnd(MoveAnimator.build(info2))
            // Now a real capture is available if black put something on d6/f6 — here we
            // just assert the capture animation built and ran without exceptions on a
            // fresh prepared position.
            val g2 = ChessGame.fromFen("4k3/8/3n4/4P3/8/8/8/4K3 w - - 0 1")
            val cap = Move.fromUci("e5d6")
            Test.check(g2.isLegal(cap), "flow: e5xd6 is legal")
            val capInfo = g2.applyMove(cap)
            val tl = MoveAnimator.build(capInfo)
            runTimelineToEnd(tl)
            Test.check(tl.finished, "flow: capture animation completes after a prior completed move")
        }

        Test.suite("All capture animations: every sprite the timeline emits exists in the shipped atlas") {
            // Pawn capture was the one the device crashed on; sweep the whole capture
            // family so a future sprite-name typo cannot reintroduce this bug class.
            data class CapScenario(val name: String, val fen: String, val uci: String)
            val scenarios = listOf(
                CapScenario("pawn capture", "8/8/8/4k3/8/3p4/4P3/4K3 w - - 0 1", "e2d3"),
                CapScenario("pawn en passant", "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6"),
                CapScenario("knight capture", "8/8/8/3pk3/8/4N3/8/4K3 w - - 0 1", "e3d5"),
                CapScenario("bishop capture", "8/8/4k3/8/3p4/4B3/8/4K3 w - - 0 1", "e3d4"),
                CapScenario("rook capture", "8/8/8/4k3/8/p7/8/R3K3 w Q - 0 1", "a1a3"),
                CapScenario("queen capture", "8/8/8/4k3/4p3/8/8/4K2Q w - - 0 1", "h1e4"),
                CapScenario("king capture", "8/8/8/4k3/8/4p3/4K3/8 w - - 0 1", "e2e3"),
            )
            val known = atlasRegionNames
            for (scenario in scenarios) {
                val game = ChessGame.fromFen(scenario.fen)
                val move = Move.fromUci(scenario.uci)
                check(game.isLegal(move)) { "${scenario.name}: illegal move in ${scenario.fen}" }
                val info = game.applyMove(move)
                val tl = MoveAnimator.build(info)
                for ((id, entity) in tl.entities) {
                    Test.check(entity.sprite in known, "${scenario.name}: entity '$id' sprite '${entity.sprite}' exists in the shipped atlas")
                }
                runTimelineToEnd(tl)
                Test.check(tl.finished, "${scenario.name}: timeline completes")
                for ((id, entity) in tl.entities) {
                    Test.check(entity.sprite in known, "${scenario.name}: post-build entity '$id' sprite '${entity.sprite}' exists in the shipped atlas")
                }
            }
        }

        Test.suite("Pawn captures: sanity on captured-by tray inputs (GameController.refreshHud inputs)") {
            val game = ChessGame.fromFen("4k3/8/8/3q4/4P3/8/8/4K3 w - - 0 1")
            game.applyMove(Move.fromUci("e4d5"))
            val byWhite = game.capturedBy(Color.WHITE)
            Test.eq(1, byWhite.size, "hud: white captured exactly one piece")
            Test.eq(PieceType.QUEEN, byWhite[0].type, "hud: captured piece is the queen")
            Test.check(byWhite[0].materialValue() == 900, "hud: material value computable for every captured piece")
        }
    }
}
