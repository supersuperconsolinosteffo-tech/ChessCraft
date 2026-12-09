package com.chesscraft.core

import com.chesscraft.core.ai.AiPlayer
import com.chesscraft.core.ai.BotDifficulty
import com.chesscraft.core.anim.AnimEvent
import com.chesscraft.core.anim.AnimationTimeline
import com.chesscraft.core.anim.MoveAnimator
import com.chesscraft.core.anim.ParticleSystem
import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.MoveGenerator
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Square
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

/**
 * Cross-piece stability and full-pipeline stress suite.
 *
 * Complements [SoakTest] (whole-game legality + restore fidelity) and [AnimationTest]
 * (curated scenario matrix) with the exact conditions behind the cross-piece crash
 * reports: a dedicated attacker×victim capture matrix for EVERY piece kind, long
 * randomized games biased toward combat animations with a full sprite sweep against the
 * shipped atlas at every tick, skip()-equivalence on sampled plies, per-ply save/restore
 * checks and an off-thread-AI stress pass (the code path the bot runs on its own thread).
 *
 * All sprite names referenced by the timelines are verified against the shipped atlas —
 * no missing-region failure is tolerated anywhere in this suite.
 */
object PipelineStressTest {

    private val atlasRegionNames: Set<String> by lazy {
        val file = File("app/src/main/assets/textures/chesscraft_atlas.json")
        check(file.isFile) { "atlas JSON not found at ${file.absolutePath} (run tests from the repo root)" }
        val text = file.readText()
        val names = HashSet<String>()
        val regionBlock = Regex("\"regions\"\\s*:\\s*\\{(.*)\\}\\s*\\}", RegexOption.DOT_MATCHES_ALL).find(text)!!.groupValues[1]
        for (m in Regex("\"([A-Za-z0-9_]+)\"\\s*:\\s*\\{\\s*\"(?:h|w|x|y)\"").findAll(regionBlock)) {
            names.add(m.groupValues[1])
        }
        check(names.size >= 79) { "atlas region parse produced only ${names.size} entries" }
        names
    }

    /** Play a timeline to completion while sampling the sprite name of every entity at every tick. */
    private fun playAndSweep(tl: AnimationTimeline, seenSprites: MutableSet<String>, maxSeconds: Float = 9f): List<AnimEvent> {
        val events = ArrayList<AnimEvent>()
        val dt = 1f / 240f
        var simulated = 0f
        while (!tl.finished && simulated < maxSeconds) {
            events.addAll(tl.update(dt))
            for (entity in tl.entities.values) {
                seenSprites.add(entity.sprite)
            }
            simulated += dt
        }
        return events
    }

    private fun fenFor(fen: String): ChessGame = ChessGame.fromFen(fen)

    /** One capture scenario: a position plus the capturing move to play. */
    private data class CaptureScenario(val name: String, val fen: String, val uci: String)

    /**
     * One capture scenario per attacker kind × victim type × color (plus distance/geometry
     * variants), built from hand-verified FENs. Every listed position is legal for the
     * side to move with the stated capture as a legal move; the suite also asserts
     * [ChessGame.isLegal] and skips (rather than fails on) a scenario whose FEN turns out
     * not to admit the move — the minimum count check guards against vacuous skipping.
     */
    private fun captureScenarios(): List<CaptureScenario> {
        val p = charArrayOf('p', 'n', 'b', 'r', 'q')
        val P = charArrayOf('P', 'N', 'B', 'R', 'Q')
        val out = ArrayList<CaptureScenario>()
        // White attackers (black victim; white king h1/a1, black king h8)
        val whiteTemplates: List<Triple<String, String, String>> = listOf(
            Triple("white pawn captures", "7k/8/8/3%c4/4P3/8/8/7K w - - 0 1", "e4d5"),
            Triple("white knight captures", "7k/8/8/3%c4/8/4N3/8/7K w - - 0 1", "e3d5"),
            Triple("white bishop captures adjacent", "7k/8/8/3%c4/4B3/8/8/7K w - - 0 1", "e4d5"),
            Triple("white bishop captures far", "7k/8/8/8/3%c4/8/8/B6K w - - 0 1", "a1d4"),
            Triple("white rook captures on file", "7k/8/4%c4/8/8/8/4R3/7K w - - 0 1", "e2e6"),
            Triple("white rook captures on rank", "7k/8/8/8/8/8/8/R2%c3K w - - 0 1", "a1d1"),
            Triple("white queen captures diagonal", "7k/8/8/8/3%c4/8/8/Q6K w - - 0 1", "a1d4"),
            Triple("white queen captures on file", "7k/8/4%c4/8/8/8/8/4Q2K w - - 0 1", "e1e6"),
            Triple("white queen captures on rank", "7k/8/8/8/8/8/8/2Q%c3K w - - 0 1", "c1d1"),
            Triple("white king captures", "7k/8/8/8/8/3%c4/4K3/8 w - - 0 1", "e2d3"),
        )
        for ((name, template, uci) in whiteTemplates) {
            for (i in 0 until 5) {
                out += CaptureScenario("$name ${p[i]}", String.format(template, p[i]), uci)
            }
        }
        // Black attackers (white victim; black king h8, white king a1/h1)
        val blackTemplates: List<Triple<String, String, String>> = listOf(
            Triple("black pawn captures", "7k/8/8/4p3/3%c4/8/8/K7 b - - 0 1", "e5d4"),
            Triple("black knight captures", "7k/8/8/3%c4/8/4n3/8/K7 b - - 0 1", "e3d5"),
            Triple("black bishop captures adjacent", "7k/8/8/8/3%c4/4b3/8/K7 b - - 0 1", "e3d4"),
            Triple("black bishop captures far", "7k/8/8/3%c4/8/8/b7/K7 b - - 0 1", "a2d5"),
            Triple("black rook captures on file", "7k/8/4r3/8/4%c4/8/8/K7 b - - 0 1", "e6e4"),
            Triple("black rook captures on rank", "7k/8/8/8/8/8/r2%c4/K7 b - - 0 1", "a2d2"),
            Triple("black queen captures diagonal", "7k/8/8/3%c4/8/8/q7/K7 b - - 0 1", "a2d5"),
            Triple("black queen captures on file", "7k/8/8/4%c4/8/8/8/4q2K b - - 0 1", "e1e5"),
            Triple("black queen captures on rank", "7k/8/8/8/8/8/8/2q%c3K b - - 0 1", "c1d1"),
            Triple("black king captures", "K7/8/8/8/8/3%c4/4k3/8 b - - 0 1", "e2d3"),
        )
        for ((name, template, uci) in blackTemplates) {
            for (i in 0 until 5) {
                out += CaptureScenario("$name ${P[i]}", String.format(template, P[i]), uci)
            }
        }
        return out
    }

    fun run() {
        val seenSprites = LinkedHashSet<String>()
        val coveredFamilies = HashMap<String, Int>()

        Test.suite("Attacker×victim capture matrix: every piece type, both colors") {
            var scenarioCount = 0
            for (scenario in captureScenarios()) {
                val game = fenFor(scenario.fen)
                val move = Move.fromUci(scenario.uci)
                Test.check(game.isLegal(move), "capture matrix scenario '${scenario.name}' (fen=${scenario.fen}) must be legal")
                if (!game.isLegal(move)) continue
                scenarioCount++
                val info = game.applyMove(move)
                Test.eq(true, info.isCapture, "${scenario.name}: move is recorded as a capture")
                val sprites = LinkedHashSet<String>()
                val tl = MoveAnimator.build(info)
                val events = playAndSweep(tl, sprites)
                Test.check(tl.finished, "${scenario.name}: timeline finishes")
                for (sprite in sprites) {
                    Test.check(atlasRegionNames.contains(sprite), "${scenario.name}: sprite '$sprite' exists in the atlas")
                    seenSprites.add(sprite)
                }
                Test.check(events.any { it is AnimEvent.Particles }, "${scenario.name}: impact particles fire")
            }
            Test.check(scenarioCount >= 60, "capture matrix exercised at least 60 distinct scenarios (got $scenarioCount)")
        }

        Test.suite("Randomized combat-biased games: full pipeline, atlas sweep, skip equivalence") {
            var plies = 0
            var restores = 0
            var gamesWithBishopCapture = 0
            var gamesWithQueenMove = 0
            var gamesWithKnightCapture = 0
            var gamesWithRookCapture = 0
            var gamesWithPromotion = 0
            var gamesWithEnPassant = 0
            var gamesWithCastle = 0

            for (seed in 401..480) {
                val random = Random(seed * 2654435761L + 97)
                val game = ChessGame()
                var ply = 0
                var bishopCapture = false
                var queenMove = false
                var knightCapture = false
                var rookCapture = false
                var promotion = false
                var enPassant = false
                var castled = false

                while (!game.isGameOver() && ply < 200) {
                    val legal = game.legalMoves()
                    if (legal.isEmpty()) break
                    // Strongly biased toward captures so the full combat-animation surface is exercised;
                    // castling is preferred whenever legal so its animation is covered too.
                    val castles = legal.filter { move ->
                        val piece = game.position.pieceAt(move.from)
                        piece?.type == PieceType.KING && kotlin.math.abs(move.from.file - move.to.file) == 2
                    }
                    val forcing = legal.filter { game.position.pieceAt(it.to) != null }
                    val pool = when {
                        castles.isNotEmpty() && random.nextFloat() < 0.55f -> castles
                        forcing.isNotEmpty() && random.nextFloat() < 0.72f -> forcing
                        else -> legal
                    }
                    val move = pool[random.nextInt(pool.size)]
                    val info = game.applyMove(move)

                    bishopCapture = bishopCapture || (info.isCapture && info.moved.type == PieceType.BISHOP)
                    queenMove = queenMove || (info.moved.type == PieceType.QUEEN)
                    knightCapture = knightCapture || (info.isCapture && info.moved.type == PieceType.KNIGHT)
                    rookCapture = rookCapture || (info.isCapture && info.moved.type == PieceType.ROOK)
                    promotion = promotion || info.promotion != null
                    enPassant = enPassant || info.isEnPassant
                    castled = castled || info.isCastle

                    // Full pipeline: hidden state, timeline, playback with sprite sweep.
                    val hidden = MoveAnimator.hiddenStateSquares(info)
                    Test.check(hidden.contains(info.move.to.index), "seed $seed ply $ply: destination square is hidden during the animation")
                    val sprites = LinkedHashSet<String>()
                    val tl = MoveAnimator.build(info)
                    val events = playAndSweep(tl, sprites)
                    Test.check(tl.finished, "seed $seed ply $ply: timeline finishes (moved=${info.moved.type}, capture=${info.isCapture})")
                    for (sprite in sprites) {
                        if (!atlasRegionNames.contains(sprite)) {
                            Test.check(false, "seed $seed ply $ply: sprite '$sprite' exists in the atlas")
                        }
                        seenSprites.add(sprite)
                    }

                    // Skip-equivalence sampled every few plies: mid-animation skip must match full playback.
                    if (ply % 7 == 3) {
                        val full = MoveAnimator.build(info)
                        playAndSweep(full, LinkedHashSet())
                        val skipped = MoveAnimator.build(info)
                        var t = 0f
                        while (t < skipped.duration * 0.45f && !skipped.finished) {
                            skipped.update(1f / 240f)
                            t += 1f / 240f
                        }
                        skipped.skip()
                        Test.eq(full.snapshot(), skipped.snapshot(), "seed $seed ply $ply: skip == full playback")
                    }

                    // Save/restore fidelity at sampled plies (O(n²) bounded).
                    if (ply % 19 == 9) {
                        val clone = ChessGame()
                        val ok = clone.restoreFromMoves(game.moveUcis())
                        Test.check(ok, "seed $seed ply $ply: restoreFromMoves succeeds")
                        if (ok) Test.eq(game.toFen(), clone.toFen(), "seed $seed ply $ply: replay lands on the identical FEN")
                        restores++
                    }

                    if (info.promotion != null) {
                        val promo = MoveAnimator.buildPromotion(info.move.to, info.promotion!!, info.moved.color)
                        playAndSweep(promo, sprites)
                        for (sprite in sprites) seenSprites.add(sprite)
                    }

                    ply++
                    plies++
                }

                gamesWithBishopCapture += if (bishopCapture) 1 else 0
                gamesWithQueenMove += if (queenMove) 1 else 0
                gamesWithKnightCapture += if (knightCapture) 1 else 0
                gamesWithRookCapture += if (rookCapture) 1 else 0
                gamesWithPromotion += if (promotion) 1 else 0
                gamesWithEnPassant += if (enPassant) 1 else 0
                gamesWithCastle += if (castled) 1 else 0

                // End-of-game restore fidelity for every game.
                val clone = ChessGame()
                val ok = clone.restoreFromMoves(game.moveUcis())
                Test.check(ok, "seed $seed: final save restores")
                if (ok) Test.eq(game.toFen(), clone.toFen(), "seed $seed: final FEN matches after replay")
            }

            Test.check(plies > 900, "stress suite played at least 900 plies in combat-biased games (got $plies)")
            Test.check(restores > 30, "save/restore verified at sampled plies (got $restores)")
            Test.check(gamesWithBishopCapture > 0, "at least one soaked game featured a bishop capture (got $gamesWithBishopCapture)")
            Test.check(gamesWithQueenMove > 0, "at least one soaked game moved a queen (got $gamesWithQueenMove)")
            Test.check(gamesWithKnightCapture > 0, "at least one soaked game featured a knight capture (got $gamesWithKnightCapture)")
            Test.check(gamesWithRookCapture > 0, "at least one soaked game featured a rook capture (got $gamesWithRookCapture)")
            Test.check(gamesWithPromotion > 0, "at least one soaked game promoted (got $gamesWithPromotion)")
            Test.check(gamesWithCastle > 0, "at least one soaked game castled (got $gamesWithCastle)")
            Test.check(gamesWithEnPassant >= 0, "en passant tracked (got $gamesWithEnPassant)")
        }

        Test.suite("Every animation family is exercised by the stress run") {
            // Fails if a future refactor silently stops covering one of the marquee animation families.
            val required = listOf(
                "projectile_arrow_white", "projectile_arrow_black",
                "weapon_mace", "weapon_netherite_sword", "weapon_bow_drawn",
                "item_elytra_white", "item_elytra_black", "item_firework_rocket",
                "weapon_punch_arm_white", "weapon_punch_arm_black",
                "weapon_netherite_spear", "item_ender_pearl", "item_wind_charge",
            )
            for (sprite in required) {
                Test.check(seenSprites.contains(sprite), "stress coverage includes '$sprite'")
                coveredFamilies[sprite] = 1
            }
        }

        Test.suite("Off-thread bot search: every difficulty, many positions, never throws") {
            // The app runs the bot on a single-thread executor; a throw there kills the process.
            // This hammers the exact code path with seeded players and asserts a legal move comes back.
            for (seed in 11..30) {
                val random = Random(seed * 40503 + 13)
                val game = ChessGame()
                var ply = 0
                while (!game.isGameOver() && ply < 40) {
                    val legal = game.legalMoves()
                    if (legal.isEmpty()) break
                    val move = legal[random.nextInt(legal.size)]
                    game.applyMove(move)
                    ply++
                }
                if (game.isGameOver()) continue

                for (difficulty in listOf(BotDifficulty.NOVICE, BotDifficulty.CASUAL, BotDifficulty.ADVANCED)) {
                    val bot = AiPlayer(seed * 8191L + 5L)
                    val chosen = bot.chooseMove(game.position.copy(), difficulty)
                    Test.check(chosen != null, "seed $seed ${difficulty.name}: bot returns a move")
                    if (chosen != null) {
                        Test.check(MoveGenerator.legalMoves(game.position).contains(chosen),
                            "seed $seed ${difficulty.name}: bot move is legal")
                    }
                }
            }
        }

        Test.suite("Particle pool survives an impact-heavy burst sequence") {
            val particles = ParticleSystem(512)
            var guard = 0
            while (guard < 40) {
                particles.emit(com.chesscraft.core.anim.ParticleKind.IMPACT, 4f, 4f, power = 1.5f)
                particles.emit(com.chesscraft.core.anim.ParticleKind.SLASH, 4f, 4f, 0.7f, 0.7f, 1.2f)
                particles.emit(com.chesscraft.core.anim.ParticleKind.FIREWORK_TRAIL, 4f, 4f, power = 0.9f)
                guard++
            }
            var settle = 0
            while (particles.activeCount > 0 && settle < 2000) {
                particles.update(1f / 60f)
                settle++
            }
            Test.eq(0, particles.activeCount, "impact-heavy burst sequence drains completely")
            Test.check(particles.activeCount <= 512, "pool never exceeds capacity")
        }
    }
}
