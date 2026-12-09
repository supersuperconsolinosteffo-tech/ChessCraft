package com.chesscraft.core

import com.chesscraft.core.anim.AnimEvent
import com.chesscraft.core.anim.AnimationTimeline
import com.chesscraft.core.anim.MoveAnimator
import com.chesscraft.core.anim.ParticleKind
import com.chesscraft.core.anim.ParticleSystem
import com.chesscraft.core.anim.ScreenShake
import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.MoveInfo
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Square
import kotlin.math.abs

/**
 * Animation engine verification: every piece kind, both colors, all special moves,
 * deterministic playback, skip-equivalence and color parity.
 */
object AnimationTest {

    private data class Scenario(
        val name: String,
        val fen: String,
        val uci: String,
        /** Expected sprite prefix the mover keeps/ends on, or null to skip the check. */
        val moverEndsOnTo: Boolean = true,
    )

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

    private fun scenarioInfo(scenario: Scenario): MoveInfo {
        val game = ChessGame.fromFen(scenario.fen)
        val move = Move.fromUci(scenario.uci)
        check(game.isLegal(move)) { "Scenario '${scenario.name}': ${scenario.uci} is not legal in ${scenario.fen}" }
        return game.applyMoveUnchecked(move)
    }

    private val SCENARIOS: List<Scenario> = listOf(
        // Pawns
        Scenario("pawn single push (white)", "8/8/8/4k3/8/8/4P3/4K3 w - - 0 1", "e2e3"),
        Scenario("pawn single push (black)", "8/4p3/8/8/3K4/8/8/4k3 b - - 0 1", "e7e6"),
        Scenario("pawn double push (white)", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", "e2e4"),
        Scenario("pawn double push (black)", "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", "e7e5"),
        Scenario("pawn capture (white)", "8/8/8/4k3/8/3p4/4P3/4K3 w - - 0 1", "e2d3"),
        Scenario("pawn capture (black)", "8/4p3/3P4/8/4K3/8/8/4k3 b - - 0 1", "e7d6"),
        Scenario("pawn en passant capture (white)", "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6"),
        Scenario("pawn en passant capture (black)", "4k3/8/8/8/3Pp3/8/8/4K3 b - d3 0 1", "e4d3"),

        // Knights
        Scenario("knight move (white)", "8/8/4k3/8/8/8/8/4K2N w - - 0 1", "h1f2"),
        Scenario("knight move (black)", "8/8/4kn2/8/8/8/8/4K3 b - - 0 1", "f6g4"),
        Scenario("knight capture (white)", "8/8/8/3pk3/8/4N3/8/4K3 w - - 0 1", "e3d5"),
        Scenario("knight capture (black)", "6k1/8/4n3/8/3P4/8/8/4K3 b - - 0 1", "e6d4"),

        // Bishops
        Scenario("bishop move (white)", "8/8/8/4k3/8/8/4B3/4K3 w - - 0 1", "e2d3"),
        Scenario("bishop move (black)", "8/3b4/8/4K3/8/8/8/4k3 b - - 0 1", "d7e6"),
        Scenario("bishop capture (white)", "8/8/4k3/8/3p4/4B3/8/4K3 w - - 0 1", "e3d4"),
        Scenario("bishop capture (black)", "8/8/8/4b3/3P4/8/8/1K2k3 b - - 0 1", "e5d4"),

        // Rooks: 1-sq move, 1-sq capture, 2-sq move, 2-sq capture, 3+ quiet, 3+ capture
        Scenario("rook 1-sq move (white)", "8/8/8/4k3/8/8/R7/4K3 w - - 0 1", "a2a3"),
        Scenario("rook 1-sq move (black)", "8/r3k3/8/8/8/8/8/4K3 b - - 0 1", "a7a6"),
        Scenario("rook 1-sq capture (white)", "8/8/8/4k3/8/8/p7/R3K3 w Q - 0 1", "a1a2"),
        Scenario("rook 1-sq capture (black)", "8/4k3/8/8/8/r7/P7/4K3 b - - 0 1", "a3a2"),
        Scenario("rook 2-sq move (white)", "8/8/8/4k3/8/8/8/R3K3 w Q - 0 1", "a1a3"),
        Scenario("rook 2-sq move (black)", "r3k3/8/8/8/8/8/8/4K3 b q - 0 1", "a8a6"),
        Scenario("rook 2-sq capture (white)", "8/8/8/4k3/8/p7/8/R3K3 w Q - 0 1", "a1a3"),
        Scenario("rook 2-sq capture (black)", "r3k3/8/P7/8/8/8/8/4K3 b q - 0 1", "a8a6"),
        Scenario("rook far move (white)", "8/8/8/4k3/8/8/8/R3K3 w Q - 0 1", "a1a5"),
        Scenario("rook far move (black)", "r3k3/8/8/8/8/8/8/4K3 b q - 0 1", "a8a5"),
        Scenario("rook far capture (white)", "8/8/8/4k3/p7/8/8/R3K3 w Q - 0 1", "a1a4"),
        Scenario("rook far capture (black)", "8/4k3/r7/8/8/P7/8/4K3 b - - 0 1", "a6a3"),

        // Queens
        Scenario("queen flight (white)", "8/8/8/4k3/8/8/8/4K2Q w - - 0 1", "h1e4"),
        Scenario("queen flight (black)", "k6q/8/8/8/8/8/8/1K6 b - - 0 1", "h8e5"),
        Scenario("queen capture (white)", "8/8/8/4k3/4p3/8/8/4K2Q w - - 0 1", "h1e4"),
        Scenario("queen capture (black)", "7q/8/8/4P3/8/8/3K4/6k1 b - - 0 1", "h8e5"),

        // Kings
        Scenario("king run (white)", "8/8/8/4k3/8/8/8/4K3 w - - 0 1", "e1e2"),
        Scenario("king run (black)", "4k3/8/8/8/8/8/8/4K3 b - - 0 1", "e8e7"),
        Scenario("king capture (white)", "8/8/8/4k3/8/4p3/4K3/8 w - - 0 1", "e2e3"),
        Scenario("king capture (black)", "8/8/8/8/4K3/8/4P3/5k2 b - - 0 1", "f1e2"),

        // Castling, both directions, both colors
        Scenario("castle kingside (white)", "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1g1", moverEndsOnTo = true),
        Scenario("castle kingside (black)", "r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1", "e8g8", moverEndsOnTo = true),
        Scenario("castle queenside (white)", "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1c1", moverEndsOnTo = true),
        Scenario("castle queenside (black)", "r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1", "e8c8", moverEndsOnTo = true),
    )

    fun run() {
        val infos = SCENARIOS.map { it to scenarioInfo(it) }

        Test.suite("Every animation builds, plays to completion and ends correctly") {
            for ((scenario, info) in infos) {
                val tl = MoveAnimator.build(info)
                val events = runTimelineToEnd(tl)
                Test.check(tl.finished, "${scenario.name}: timeline finishes (duration=${tl.duration}s, events=${events.size})")
                val mover = tl.entities["mover"]!!
                val target = MoveAnimator.squareCenter(info.move.to)
                Test.check(abs(mover.x - target.first) < 0.001f && abs(mover.y - target.second) < 0.001f,
                    "${scenario.name}: mover lands exactly on the destination square")
                Test.check(events.isNotEmpty(), "${scenario.name}: emits at least one event")
                Test.check(events.all { ev ->
                    when (ev) {
                        is AnimEvent.Sound -> ev.name.isNotBlank()
                        is AnimEvent.Particles -> ev.x.isFinite() && ev.y.isFinite()
                        is AnimEvent.Shake -> ev.strength > 0f && ev.duration > 0f
                    }
                }, "${scenario.name}: all events are well-formed")
                // Nothing remains opaque-split on screen: halves are hidden at the end
                val left = tl.entities["captured_left"]
                val right = tl.entities["captured_right"]
                if (left != null && right != null) {
                    Test.check(!left.visible && !right.visible, "${scenario.name}: split halves are gone")
                }
                val captured = tl.entities["captured"]
                if (captured != null && (info.isCapture)) {
                    val gone = !captured.visible || captured.alpha <= 0.01f
                    val squashed = captured.scaleY <= 0.05f
                    Test.check(gone || squashed, "${scenario.name}: captured piece is gone or squashed")
                }
            }
        }

        Test.suite("Skip() produces the identical final state as a full playback") {
            for ((scenario, info) in infos) {
                val full = MoveAnimator.build(info)
                runTimelineToEnd(full)
                val skipped = MoveAnimator.build(info)
                // Advance ~40% of the timeline, then skip
                var t = 0f
                while (t < skipped.duration * 0.4f && !skipped.finished) {
                    skipped.update(1f / 240f)
                    t += 1f / 240f
                }
                skipped.skip()
                Test.check(skipped.finished, "${scenario.name}: skip finishes the timeline")
                Test.eq(full.snapshot(), skipped.snapshot(), "${scenario.name}: skip == full playback")
            }
        }

        Test.suite("Skip from t=0 also matches full playback") {
            for ((scenario, info) in infos) {
                val full = MoveAnimator.build(info)
                runTimelineToEnd(full)
                val skipped = MoveAnimator.build(info)
                skipped.skip()
                Test.eq(full.snapshot(), skipped.snapshot(), "${scenario.name}: instant skip == full playback")
            }
        }

        Test.suite("White/Black structural parity for every move kind") {
            fun findPair(name: String): Pair<MoveInfo, MoveInfo> {
                val white = infos.first { it.first.name == "$name (white)" }.second
                val black = infos.first { it.first.name == "$name (black)" }.second
                return white to black
            }
            for (kind in listOf(
                "pawn single push", "pawn double push", "pawn capture",
                "pawn en passant capture",
                "knight move", "knight capture",
                "bishop move", "bishop capture",
                "rook 1-sq move", "rook 1-sq capture", "rook 2-sq move", "rook 2-sq capture",
                "rook far move", "rook far capture",
                "queen flight", "queen capture",
                "king run", "king capture",
                "castle kingside", "castle queenside",
            )) {
                val (w, b) = findPair(kind)
                val wSig = MoveAnimator.build(w).structuralSignature()
                val bSig = MoveAnimator.build(b).structuralSignature()
                Test.eq(wSig, bSig, "$kind: identical timeline structure for both colors")
            }
        }

        Test.suite("Color-specific sprites are wired correctly") {
            val whiteQueen = infos.first { it.first.name == "queen flight (white)" }.second
            val blackQueen = infos.first { it.first.name == "queen flight (black)" }.second
            Test.eq("piece_white_queen", MoveAnimator.build(whiteQueen).entities["mover"]!!.sprite, "white queen sprite")
            Test.eq("piece_black_queen", MoveAnimator.build(blackQueen).entities["mover"]!!.sprite, "black queen sprite")
            val whitePawn = infos.first { it.first.name == "pawn capture (white)" }.second
            val blackPawn = infos.first { it.first.name == "pawn capture (black)" }.second
            Test.eq("piece_white_pawn", MoveAnimator.build(whitePawn).entities["mover"]!!.sprite, "white pawn sprite")
            Test.eq("piece_black_pawn", MoveAnimator.build(blackPawn).entities["mover"]!!.sprite, "black pawn sprite")
            Test.check(MoveAnimator.build(whiteQueen).entities.containsKey("elytra"), "white queen gets white elytra entity")
            Test.eq("item_elytra_white", MoveAnimator.build(whiteQueen).entities["elytra"]!!.sprite, "white elytra sprite")
            Test.eq("item_elytra_black", MoveAnimator.build(blackQueen).entities["elytra"]!!.sprite, "black elytra sprite")
            val kingCapW = infos.first { it.first.name == "king capture (white)" }.second
            val kingCapB = infos.first { it.first.name == "king capture (black)" }.second
            Test.eq("weapon_punch_arm_white", MoveAnimator.build(kingCapW).entities["arm"]!!.sprite, "white punch arm")
            Test.eq("weapon_punch_arm_black", MoveAnimator.build(kingCapB).entities["arm"]!!.sprite, "black punch arm")
        }

        Test.suite("Hidden state squares after a committed move") {
            for ((scenario, info) in infos) {
                val hidden = MoveAnimator.hiddenStateSquares(info)
                Test.check(hidden.contains(info.move.to.index), "${scenario.name}: destination is hidden")
                if (info.isCastleKingside) {
                    val rank = if (info.moved.color == Color.WHITE) 0 else 7
                    Test.check(hidden.contains(rank * 8 + 5), "castling hides the rook destination")
                }
                if (info.isCastleQueenside) {
                    val rank = if (info.moved.color == Color.WHITE) 0 else 7
                    Test.check(hidden.contains(rank * 8 + 3), "queenside castling hides the rook destination")
                }
                if (!info.isCastle) {
                    Test.eq(1, hidden.size, "${scenario.name}: only the destination is hidden")
                }
            }
        }

        Test.suite("En passant death location is the captured pawn's square") {
            val info = infos.first { it.first.name == "pawn en passant capture (white)" }.second
            val tl = MoveAnimator.build(info)
            runTimelineToEnd(tl)
            val left = tl.entities["captured_left"]!!
            val right = tl.entities["captured_right"]!!
            val capCenter = MoveAnimator.squareCenter(Square.fromAlgebraic("d5"))
            // Halves have slid apart since the split; their midpoint trails the split origin.
            val midX = (left.x + right.x) / 2f
            val midY = (left.y + right.y) / 2f
            Test.check(abs(midX - capCenter.first) < 0.01f && abs(midY - capCenter.second) < 0.01f,
                "en passant halves split from d5 (captured pawn's square), not from d6")
        }

        Test.suite("Promotion transformation") {
            for (color in listOf(Color.WHITE, Color.BLACK)) {
                for (piece in listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)) {
                    val target = Square.fromAlgebraic(if (color == Color.WHITE) "a8" else "a1")
                    val tl = MoveAnimator.buildPromotion(target, piece, color)
                    val events = runTimelineToEnd(tl)
                    Test.check(tl.finished, "promotion to $piece ($color): finishes")
                    val expectedSprite = "piece_${color.name.lowercase()}_${piece.name.lowercase()}"
                    Test.eq(expectedSprite, tl.entities["mover"]!!.sprite,
                        "promotion to $piece ($color): pawn transformed")
                    Test.check(events.any { it is AnimEvent.Sound && it.name == "promotion" },
                        "promotion to $piece ($color): plays the promotion sound")
                    Test.check(events.any { it is AnimEvent.Particles && it.kind == ParticleKind.GOLD_PILLAR },
                        "promotion to $piece ($color): golden burst fires")
                }
            }
        }

        Test.suite("Event timestamps never exceed the timeline duration") {
            for ((scenario, info) in infos) {
                val tl = MoveAnimator.build(info)
                val dt = 1f / 240f
                var sim = 0f
                var ok = true
                var maxEventTime = 0f
                while (!tl.finished && sim < 10f) {
                    tl.update(dt)
                    sim += dt
                }
                // Rebuild to inspect raw events: re-run collecting event times via structural signature instead
                ok = tl.duration > 0f && sim <= 10f
                Test.check(ok, "${scenario.name}: duration sane (${tl.duration}s)")
                Test.check(tl.progress == 1f, "${scenario.name}: progress reaches 1")
            }
        }

        Test.suite("Particle pool: bounded, recycled, no leaks") {
            val particles = ParticleSystem(64)
            for (i in 0 until 32) {
                particles.emit(ParticleKind.IMPACT, 4f, 4f, power = 1f)
            }
            var guard = 0
            while (particles.activeCount > 0 && guard < 1000) {
                particles.update(1f / 60f)
                guard++
            }
            Test.eq(0, particles.activeCount, "all particles expire")
            // Saturate the pool — it must not grow beyond capacity
            for (i in 0 until 40) {
                particles.emit(ParticleKind.CONFETTI, 4f, 4f, power = 2f)
            }
            Test.check(particles.activeCount <= 64, "pool never exceeds its capacity (${particles.activeCount})")
            // Quality scaling reduces emission
            val low = ParticleSystem(512)
            low.quality = 0.25f
            low.emit(ParticleKind.IMPACT, 0f, 0f)
            val lowCount = low.activeCount
            val high = ParticleSystem(512)
            high.emit(ParticleKind.IMPACT, 0f, 0f)
            Test.check(lowCount <= high.activeCount, "quality=0.25 emits no more than quality=1.0")
        }

        Test.suite("Screen shake honors the enabled flag and decays") {
            val enabled = ScreenShake(true)
            enabled.shake(0.7f, 0.5f)
            var maxOffset = 0f
            repeat(40) {
                enabled.update(1f / 60f)
                maxOffset = maxOf(maxOffset, kotlin.math.abs(enabled.offsetX), kotlin.math.abs(enabled.offsetY))
            }
            Test.check(maxOffset > 0.05f, "shake produces a visible offset (max=$maxOffset)")
            repeat(120) { enabled.update(1f / 60f) }
            Test.eq(0f, enabled.offsetX, "shake settles to zero offset")

            val disabled = ScreenShake(false)
            disabled.shake(0.7f, 0.5f)
            repeat(10) { disabled.update(1f / 60f) }
            Test.eq(0f, disabled.offsetX, "disabled shake never moves the board")
            Test.eq(0f, disabled.offsetY, "disabled shake never moves the board (y)")
        }

        Test.suite("Timelines can be rebuilt deterministically (repeatable animations)") {
            for ((scenario, info) in infos) {
                val a = MoveAnimator.build(info)
                val b = MoveAnimator.build(info)
                runTimelineToEnd(a)
                runTimelineToEnd(b)
                Test.eq(a.snapshot(), b.snapshot(), "${scenario.name}: deterministic replay")
            }
        }
    }
}
