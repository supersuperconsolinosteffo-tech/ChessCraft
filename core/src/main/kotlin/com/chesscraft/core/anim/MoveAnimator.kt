package com.chesscraft.core.anim

import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.MoveInfo
import com.chesscraft.core.chess.Piece
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Square
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/**
 * Builds the deterministic animation timeline for every chess move kind.
 *
 * Coordinate system: board units (1 unit = one square), origin at the top-left of the
 * from-White's-view board, y growing downward (screen space). The White side starts at
 * the bottom. All twelve piece variants (six types x two colors) are fully supported;
 * the builders below contain no color-specific branches except sprite lookup, which is
 * what guarantees White/Black animation parity.
 *
 * The chess state is committed by the caller BEFORE the animation runs (see the app
 * GameController); [hiddenStateSquares] tells the renderer which post-move state squares
 * to skip drawing while the timeline owns those sprites.
 */
object MoveAnimator {

    fun squareCenter(sq: Square): Pair<Float, Float> =
        Pair(sq.file + 0.5f, (7 - sq.rank) + 0.5f)

    /** Post-commit state squares that the timeline renders instead of the board. */
    fun hiddenStateSquares(info: MoveInfo): Set<Int> {
        val hidden = HashSet<Int>()
        hidden.add(info.move.to.index)
        if (info.isCastleKingside || info.isCastleQueenside) {
            val rank = if (info.moved.color == Color.WHITE) 0 else 7
            if (info.isCastleKingside) {
                hidden.add(rank * 8 + 5) // f-file rook landing
            } else {
                hidden.add(rank * 8 + 3) // d-file rook landing
            }
        }
        return hidden
    }

    fun build(info: MoveInfo): AnimationTimeline {
        val from = squareCenter(info.move.from)
        val to = squareCenter(info.move.to)
        val rawDx = to.first - from.first
        val rawDy = to.second - from.second
        val dist = hypot(rawDx, rawDy)
        val nx = if (dist > 0.0001f) rawDx / dist else 0f
        val ny = if (dist > 0.0001f) rawDy / dist else -1f
        val angle = Math.toDegrees(atan2(ny.toDouble(), nx.toDouble())).toFloat() + 90f
        val perpX = -ny
        val perpY = nx

        return when (info.moved.type) {
            PieceType.PAWN -> buildPawn(info, from, to, nx, ny, angle, perpX, perpY)
            PieceType.KNIGHT -> buildKnight(info, from, to, nx, ny)
            PieceType.BISHOP -> buildBishop(info, from, to, nx, ny, angle)
            PieceType.ROOK -> buildRook(info, from, to, nx, ny, angle, perpX, perpY, dist)
            PieceType.QUEEN -> buildQueen(info, from, to, nx, ny, angle, dist)
            PieceType.KING -> buildKing(info, from, to, nx, ny, angle, dist)
        }
    }

    /**
     * Pawn promotion transformation, played after the player picks the new piece.
     * The pawn already stands on the promotion square (state committed by the caller).
     */
    fun buildPromotion(toSquare: Square, promotedTo: PieceType, color: Color): AnimationTimeline {
        val tl = AnimationTimeline()
        val at = squareCenter(toSquare)
        val pawnSprite = PieceSprites.pieceByType(PieceType.PAWN, color)
        tl.addEntity("mover", pawnSprite, at.first, at.second)
        tl.addEntity("glow", "fx_impact_flash", at.first, at.second) {
            alpha = 0f
            scaleX = 0.6f
            scaleY = 0.6f
        }
        // Pulsing glow while the choice is dramatized
        tl.tween("mover", TweenProp.ALPHA, 1f, 0.4f, 0.0f, 0.09f, Easing.IN_OUT_SINE)
        tl.tween("mover", TweenProp.ALPHA, 0.4f, 1f, 0.09f, 0.09f, Easing.IN_OUT_SINE)
        tl.tween("mover", TweenProp.ALPHA, 1f, 0.4f, 0.18f, 0.09f, Easing.IN_OUT_SINE)
        tl.tween("mover", TweenProp.ALPHA, 0.4f, 1f, 0.27f, 0.09f, Easing.IN_OUT_SINE)
        tl.event(0.02f, AnimEvent.Sound("promotion", 0.9f))
        tl.event(0.10f, AnimEvent.Particles(ParticleKind.GOLD_PILLAR, at.first, at.second, power = 1.0f))
        tl.event(0.24f, AnimEvent.Particles(ParticleKind.GOLD_PILLAR, at.first, at.second, power = 1.2f))
        tl.setSprite("mover", 0.38f, PieceSprites.pieceByType(promotedTo, color))
        tl.tween("glow", TweenProp.ALPHA, 0f, 0.95f, 0.34f, 0.08f, Easing.OUT_QUAD)
        tl.tween("glow", TweenProp.SCALE_X, 0.6f, 1.6f, 0.34f, 0.2f, Easing.OUT_QUAD)
        tl.tween("glow", TweenProp.SCALE_Y, 0.6f, 1.6f, 0.34f, 0.2f, Easing.OUT_QUAD)
        tl.tween("glow", TweenProp.ALPHA, 0.95f, 0f, 0.54f, 0.22f, Easing.IN_QUAD)
        tl.tween("mover", TweenProp.SCALE_X, 0.45f, 1.5f, 0.38f, 0.17f, Easing.OUT_BACK)
        tl.tween("mover", TweenProp.SCALE_Y, 0.45f, 1.5f, 0.38f, 0.17f, Easing.OUT_BACK)
        tl.tween("mover", TweenProp.SCALE_X, 1.5f, 1.0f, 0.55f, 0.18f, Easing.IN_OUT_SINE)
        tl.tween("mover", TweenProp.SCALE_Y, 1.5f, 1.0f, 0.55f, 0.18f, Easing.IN_OUT_SINE)
        tl.event(0.38f, AnimEvent.Particles(ParticleKind.GOLD_PILLAR, at.first, at.second, power = 1.8f))
        tl.event(0.38f, AnimEvent.Particles(ParticleKind.CONFETTI, at.first, at.second, power = 1.1f))
        tl.setVisible("glow", 0.8f, false)
        return tl
    }

    // ============================================================ shared pieces

    private fun addMover(tl: AnimationTimeline, info: MoveInfo, from: Pair<Float, Float>) {
        tl.addEntity("mover", PieceSprites.piece(info.moved), from.first, from.second)
    }

    private fun addCaptured(tl: AnimationTimeline, info: MoveInfo, at: Pair<Float, Float>) {
        val captured = info.captured ?: return
        tl.addEntity("captured", PieceSprites.piece(captured), at.first, at.second)
    }

    private fun capturedPosition(info: MoveInfo): Pair<Float, Float> =
        squareCenter(info.capturedSquare ?: info.move.to)

    /** Classic sword-slash death: the sprite splits into two halves that slide apart and dissolve. */
    private fun splitIntoHalves(
        tl: AnimationTimeline,
        info: MoveInfo,
        at: Pair<Float, Float>,
        perpX: Float,
        perpY: Float,
        start: Float,
    ) {
        val captured = info.captured ?: return
        tl.setVisible("captured", start, false)
        tl.addEntity("captured_left", PieceSprites.pieceHalf(captured, "_left"), at.first, at.second)
        tl.addEntity("captured_right", PieceSprites.pieceHalf(captured, "_right"), at.first, at.second)
        tl.tween("captured_left", TweenProp.X, at.first, at.first - perpX * 0.66f, start, 0.62f, Easing.OUT_CUBIC)
        tl.tween("captured_left", TweenProp.Y, at.second, at.second - perpY * 0.66f, start, 0.62f, Easing.OUT_CUBIC)
        tl.tween("captured_right", TweenProp.X, at.first, at.first + perpX * 0.66f, start, 0.62f, Easing.OUT_CUBIC)
        tl.tween("captured_right", TweenProp.Y, at.second, at.second + perpY * 0.66f, start, 0.62f, Easing.OUT_CUBIC)
        tl.tween("captured_left", TweenProp.ROTATION, 0f, -24f, start, 0.62f, Easing.OUT_QUAD)
        tl.tween("captured_right", TweenProp.ROTATION, 0f, 24f, start, 0.62f, Easing.OUT_QUAD)
        tl.tween("captured_left", TweenProp.ALPHA, 1f, 0f, start + 0.22f, 0.4f, Easing.IN_QUAD)
        tl.tween("captured_right", TweenProp.ALPHA, 1f, 0f, start + 0.22f, 0.4f, Easing.IN_QUAD)
        tl.event(start + 0.04f, AnimEvent.Particles(ParticleKind.DISSOLVE, at.first, at.second, power = 1f))
        tl.event(start + 0.3f, AnimEvent.Particles(ParticleKind.DISSOLVE, at.first, at.second, power = 0.7f))
        tl.setVisible("captured_left", start + 0.64f, false)
        tl.setVisible("captured_right", start + 0.64f, false)
    }

    /** Mace-style vertical squash: height collapses toward zero. */
    private fun squashCaptured(tl: AnimationTimeline, start: Float) {
        tl.tween("captured", TweenProp.SCALE_Y, 1f, 0.02f, start, 0.14f, Easing.IN_QUAD)
        tl.tween("captured", TweenProp.SCALE_X, 1f, 1.38f, start, 0.14f, Easing.IN_QUAD)
        tl.setVisible("captured", start + 0.15f, false)
    }

    /** Arrow/fist-style death: launched, spinning, rolling off the board and fading out. */
    private fun launchCaptured(
        tl: AnimationTimeline,
        at: Pair<Float, Float>,
        dirX: Float,
        dirY: Float,
        start: Float,
        distance: Float = 3.6f,
        spin: Float = 560f,
    ) {
        tl.tween("captured", TweenProp.X, at.first, at.first + dirX * distance, start, 0.66f, Easing.OUT_QUAD)
        tl.tween("captured", TweenProp.Y, at.second, at.second + dirY * distance, start, 0.66f, Easing.OUT_QUAD)
        tl.tween("captured", TweenProp.ROTATION, 0f, spin, start, 0.66f, Easing.OUT_QUAD)
        tl.tween("captured", TweenProp.ALPHA, 1f, 0f, start + 0.34f, 0.32f, Easing.LINEAR)
        tl.setVisible("captured", start + 0.66f, false)
    }

    private fun smallBounce(tl: AnimationTimeline, id: String, peak: Float, start: Float, settle: Float) {
        tl.tween(id, TweenProp.HEIGHT, 0f, peak, start, (settle - start) * 0.42f, Easing.OUT_SINE)
        tl.tween(id, TweenProp.HEIGHT, peak, 0f, start + (settle - start) * 0.42f, (settle - start) * 0.58f, Easing.IN_SINE)
    }

    // ============================================================ pawn

    private fun buildPawn(
        info: MoveInfo,
        from: Pair<Float, Float>,
        to: Pair<Float, Float>,
        nx: Float,
        ny: Float,
        angle: Float,
        perpX: Float,
        perpY: Float,
    ): AnimationTimeline {
        val tl = AnimationTimeline()
        addMover(tl, info, from)
        val capturePos = capturedPosition(info)
        if (info.isCapture) addCaptured(tl, info, capturePos)

        val isTwoSquarePush = info.isDoublePush
        val isCapture = info.isCapture

        when {
            isCapture -> {
                // Slide diagonally onto the victim with a hop, then the Netherite Sword slash.
                tl.tween("mover", TweenProp.X, from.first, to.first, 0.0f, 0.22f, Easing.OUT_QUAD)
                tl.tween("mover", TweenProp.Y, from.second, to.second, 0.0f, 0.22f, Easing.OUT_QUAD)
                smallBounce(tl, "mover", 0.16f, 0.0f, 0.24f)
                // Sword appears and chops down
                tl.addEntity("sword", PieceSprites.SWORD, capturePos.first, capturePos.second) {
                    alpha = 0f
                    rotation = angle - 62f
                }
                tl.tween("sword", TweenProp.ALPHA, 0f, 1f, 0.2f, 0.09f, Easing.OUT_QUAD)
                tl.tween("sword", TweenProp.ROTATION, angle - 62f, angle + 24f, 0.28f, 0.15f, Easing.IN_CUBIC)
                tl.event(0.31f, AnimEvent.Sound("sword_slash", 0.95f))
                // Impact: split, particles, shake
                tl.event(0.42f, AnimEvent.Particles(ParticleKind.SLASH, capturePos.first, capturePos.second, nx, ny, 1.0f))
                tl.event(0.42f, AnimEvent.Particles(ParticleKind.IMPACT, capturePos.first, capturePos.second, nx, ny, 0.85f))
                tl.event(0.42f, AnimEvent.Sound("heavy_impact", 0.75f))
                tl.event(0.42f, AnimEvent.Shake(0.2f, 0.24f))
                splitIntoHalves(tl, info, capturePos, perpX, perpY, 0.42f)
                // Mover settles with a confident bounce
                tl.tween("mover", TweenProp.SCALE_Y, 1f, 0.88f, 0.42f, 0.08f, Easing.OUT_QUAD)
                tl.tween("mover", TweenProp.SCALE_Y, 0.88f, 1f, 0.5f, 0.12f, Easing.OUT_BACK)
                // Sword fades
                tl.tween("sword", TweenProp.ALPHA, 1f, 0f, 0.52f, 0.14f, Easing.LINEAR)
                tl.setVisible("sword", 0.68f, false)
            }

            isTwoSquarePush -> {
                // Netherite Spear forward lunge with energy trail
                val dashStart = 0.12f
                val dashDur = 0.4f
                val dashEnd = dashStart + dashDur
                tl.addEntity("spear", PieceSprites.SPEAR, from.first + nx * 0.42f, from.second + ny * 0.42f) {
                    alpha = 0f
                    rotation = angle
                }
                tl.tween("spear", TweenProp.ALPHA, 0f, 1f, 0.02f, 0.09f, Easing.OUT_QUAD)
                tl.event(dashStart, AnimEvent.Sound("spear_lunge", 0.9f))
                tl.event(dashStart + dashDur - 0.04f, AnimEvent.Sound("move_step", 0.8f))
                // Cyan/white energy trail behind the spear
                val trailSteps = 6
                for (i in 1..trailSteps) {
                    val s = i.toFloat() / (trailSteps + 1)
                    tl.event(
                        dashStart + s * dashDur,
                        AnimEvent.Particles(
                            ParticleKind.SPEAR_TRAIL,
                            from.first + (to.first - from.first) * s,
                            from.second + (to.second - from.second) * s,
                            nx, ny, 0.85f,
                        ),
                    )
                }
                tl.tween("mover", TweenProp.X, from.first, to.first, dashStart, dashDur, Easing.IN_OUT_CUBIC)
                tl.tween("mover", TweenProp.Y, from.second, to.second, dashStart, dashDur, Easing.IN_OUT_CUBIC)
                smallBounce(tl, "mover", 0.15f, dashStart, dashEnd)
                tl.tween("mover", TweenProp.SCALE_X, 1f, 1.12f, dashStart, dashDur * 0.45f, Easing.OUT_QUAD)
                tl.tween("mover", TweenProp.SCALE_Y, 1f, 1.12f, dashStart, dashDur * 0.45f, Easing.OUT_QUAD)
                tl.tween("mover", TweenProp.SCALE_X, 1.12f, 1f, dashStart + dashDur * 0.45f, dashDur * 0.55f, Easing.IN_OUT_SINE)
                tl.tween("mover", TweenProp.SCALE_Y, 1.12f, 1f, dashStart + dashDur * 0.45f, dashDur * 0.55f, Easing.IN_OUT_SINE)
                tl.tween("spear", TweenProp.ALPHA, 1f, 0f, dashEnd - 0.06f, 0.12f, Easing.LINEAR)
                tl.event(dashEnd - 0.04f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.6f))
                tl.setVisible("spear", dashEnd + 0.08f, false)
            }

            else -> {
                // One-square Minecraft hop
                val total = 0.46f
                val peakAt = total * 0.45f
                tl.tween("mover", TweenProp.X, from.first, to.first, 0f, total, Easing.IN_OUT_SINE)
                tl.tween("mover", TweenProp.Y, from.second, to.second, 0f, total, Easing.IN_OUT_SINE)
                tl.tween("mover", TweenProp.HEIGHT, 0f, 0.42f, 0f, peakAt, Easing.OUT_SINE)
                tl.tween("mover", TweenProp.HEIGHT, 0.42f, 0f, peakAt, total - peakAt, Easing.IN_SINE)
                tl.tween("mover", TweenProp.SCALE_X, 1f, 1.18f, 0f, peakAt, Easing.OUT_SINE)
                tl.tween("mover", TweenProp.SCALE_Y, 1f, 1.18f, 0f, peakAt, Easing.OUT_SINE)
                tl.tween("mover", TweenProp.SCALE_X, 1.18f, 1f, peakAt, total - peakAt, Easing.IN_SINE)
                tl.tween("mover", TweenProp.SCALE_Y, 1.18f, 1f, peakAt, total - peakAt, Easing.IN_SINE)
                tl.event(0.02f, AnimEvent.Sound("jump", 0.65f))
                tl.event(0.30f, AnimEvent.Sound("move_step", 0.75f))
                tl.event(0.33f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.55f))
            }
        }
        return tl
    }

    // ============================================================ knight

    private fun buildKnight(
        info: MoveInfo,
        from: Pair<Float, Float>,
        to: Pair<Float, Float>,
        nx: Float,
        ny: Float,
    ): AnimationTimeline {
        val tl = AnimationTimeline()
        addMover(tl, info, from)
        val capturePos = capturedPosition(info)
        if (info.isCapture) addCaptured(tl, info, capturePos)

        val isCapture = info.isCapture
        val total = if (isCapture) 0.94f else 0.74f
        val peakHeight = if (isCapture) 1.3f else 1.02f
        val peakAt = total * 0.47f

        // Curved L-hop: x and y eased differently gives an arcing path.
        tl.tween("mover", TweenProp.X, from.first, to.first, 0f, total, Easing.IN_OUT_CUBIC)
        tl.tween("mover", TweenProp.Y, from.second, to.second, 0f, total, Easing.IN_OUT_SINE)
        tl.tween("mover", TweenProp.HEIGHT, 0f, peakHeight, 0.04f, peakAt - 0.04f, Easing.OUT_SINE)
        tl.tween("mover", TweenProp.HEIGHT, peakHeight, 0f, peakAt, total - peakAt, Easing.IN_SINE)
        tl.tween("mover", TweenProp.SCALE_X, 1f, 1.62f, 0f, peakAt, Easing.OUT_SINE)
        tl.tween("mover", TweenProp.SCALE_Y, 1f, 1.62f, 0f, peakAt, Easing.OUT_SINE)
        tl.tween("mover", TweenProp.SCALE_X, 1.62f, 1f, peakAt, total - peakAt, Easing.IN_SINE)
        tl.tween("mover", TweenProp.SCALE_Y, 1.62f, 1f, peakAt, total - peakAt, Easing.IN_SINE)
        // Subtle forward tilt through the jump
        tl.tween("mover", TweenProp.ROTATION, 0f, 8f, 0.1f, peakAt * 0.6f, Easing.OUT_SINE)
        tl.tween("mover", TweenProp.ROTATION, 8f, -5f, peakAt * 0.7f, total * 0.35f, Easing.IN_OUT_SINE)
        tl.tween("mover", TweenProp.ROTATION, -5f, 0f, total * 0.72f, total * 0.28f, Easing.IN_OUT_SINE)

        tl.event(0.04f, AnimEvent.Sound("jump", 0.85f))

        if (isCapture) {
            // Mace appears during the descent and strikes the victim on landing
            tl.addEntity("mace", PieceSprites.MACE, capturePos.first, capturePos.second) {
                alpha = 0f
                scaleX = 0.3f
                scaleY = 0.3f
                height = 1.5f
                rotation = Math.toDegrees(atan2(ny.toDouble(), nx.toDouble())).toFloat() + 90f
            }
            val maceIn = total * 0.56f
            tl.tween("mace", TweenProp.ALPHA, 0f, 1f, maceIn, 0.06f, Easing.OUT_QUAD)
            tl.tween("mace", TweenProp.SCALE_X, 0.3f, 1.45f, maceIn, 0.13f, Easing.OUT_BACK)
            tl.tween("mace", TweenProp.SCALE_Y, 0.3f, 1.45f, maceIn, 0.13f, Easing.OUT_BACK)
            tl.tween("mace", TweenProp.HEIGHT, 1.5f, 0.15f, maceIn + 0.13f, 0.11f, Easing.IN_QUAD)
            tl.event(maceIn + 0.06f, AnimEvent.Sound("mace_strike", 1f))
            val impactAt = maceIn + 0.22f
            tl.event(impactAt, AnimEvent.Sound("heavy_impact", 1f))
            tl.event(impactAt, AnimEvent.Particles(ParticleKind.IMPACT, capturePos.first, capturePos.second, nx, ny, 1.3f))
            tl.event(impactAt, AnimEvent.Shake(0.55f, 0.42f))
            squashCaptured(tl, impactAt)
            tl.tween("mace", TweenProp.ALPHA, 1f, 0f, impactAt + 0.08f, 0.12f, Easing.LINEAR)
            tl.setVisible("mace", impactAt + 0.21f, false)
            tl.event(impactAt + 0.02f, AnimEvent.Particles(ParticleKind.DUST, capturePos.first, capturePos.second, power = 0.9f))
        } else {
            tl.event(total - 0.2f, AnimEvent.Sound("move_step", 0.8f))
            tl.event(total - 0.16f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.7f))
        }
        return tl
    }

    // ============================================================ bishop

    private fun buildBishop(
        info: MoveInfo,
        from: Pair<Float, Float>,
        to: Pair<Float, Float>,
        nx: Float,
        ny: Float,
        angle: Float,
    ): AnimationTimeline {
        val tl = AnimationTimeline()
        addMover(tl, info, from)
        val capturePos = capturedPosition(info)
        if (info.isCapture) addCaptured(tl, info, capturePos)

        val color = info.moved.color
        val isCapture = info.isCapture
        val arrowDur = 0.16f + 0.085f * hypot((to.first - from.first), (to.second - from.second))

        // 1) Bow draw on the starting square
        tl.addEntity("bow", PieceSprites.BOW, from.first, from.second) { alpha = 0f }
        tl.event(0.02f, AnimEvent.Sound("bow_draw", 0.85f))
        tl.tween("bow", TweenProp.ALPHA, 0f, 1f, 0.04f, 0.15f, Easing.OUT_QUAD)

        // 2) Bishop spins horizontally while drawing back
        tl.tween("mover", TweenProp.ROTATION, 0f, angle + 720f, 0.13f, 0.35f, Easing.IN_CUBIC)

        // 3) Transform into an arrow and accelerate down the diagonal
        val launch = 0.5f
        tl.setSprite("mover", launch, PieceSprites.arrow(color))
        tl.tween("bow", TweenProp.ALPHA, 1f, 0f, 0.38f, 0.14f, Easing.LINEAR)
        tl.setVisible("bow", launch + 0.06f, false)
        tl.event(launch, AnimEvent.Sound("arrow_launch", 0.95f))
        tl.tween("mover", TweenProp.X, from.first, to.first, launch, arrowDur, Easing.IN_QUAD)
        tl.tween("mover", TweenProp.Y, from.second, to.second, launch, arrowDur, Easing.IN_QUAD)
        // Directional trail along the flight
        val trailSteps = 6
        for (i in 1..trailSteps) {
            val s = i.toFloat() / (trailSteps + 1)
            tl.event(
                launch + s * arrowDur,
                AnimEvent.Particles(
                    ParticleKind.ARROW_TRAIL,
                    from.first + (to.first - from.first) * s,
                    from.second + (to.second - from.second) * s,
                    nx, ny, 0.7f,
                ),
            )
        }
        val flightEnd = launch + arrowDur

        if (isCapture) {
            // 4) Arrow impacts and the victim is launched off the board, spinning
            tl.event(flightEnd, AnimEvent.Sound("arrow_impact", 1f))
            tl.event(flightEnd, AnimEvent.Particles(ParticleKind.IMPACT, to.first, to.second, nx, ny, 1.15f))
            tl.event(flightEnd, AnimEvent.Shake(0.28f, 0.25f))
            launchCaptured(tl, to, nx, ny, flightEnd + 0.02f, distance = 3.7f, spin = 620f)
            // 5) The bishop materializes on the destination after the launch
            val reform = flightEnd + 0.17f
            tl.setSprite("mover", reform, PieceSprites.piece(info.moved))
            tl.tween("mover", TweenProp.ROTATION, angle + 720f, 720f, reform, 0.2f, Easing.IN_OUT_SINE)
            tl.tween("mover", TweenProp.SCALE_X, 0.45f, 1.35f, reform, 0.14f, Easing.OUT_BACK)
            tl.tween("mover", TweenProp.SCALE_Y, 0.45f, 1.35f, reform, 0.14f, Easing.OUT_BACK)
            tl.tween("mover", TweenProp.SCALE_X, 1.35f, 1f, reform + 0.14f, 0.13f, Easing.IN_OUT_SINE)
            tl.tween("mover", TweenProp.SCALE_Y, 1.35f, 1f, reform + 0.14f, 0.13f, Easing.IN_OUT_SINE)
            tl.event(reform + 0.02f, AnimEvent.Sound("move_step", 0.7f))
            tl.event(flightEnd + 0.04f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.5f))
        } else {
            // 4) Arrow transforms back into the bishop
            tl.setSprite("mover", flightEnd, PieceSprites.piece(info.moved))
            tl.tween("mover", TweenProp.ROTATION, angle + 720f, 720f, flightEnd, 0.22f, Easing.IN_OUT_SINE)
            tl.tween("mover", TweenProp.SCALE_X, 0.55f, 1.35f, flightEnd, 0.11f, Easing.OUT_BACK)
            tl.tween("mover", TweenProp.SCALE_Y, 0.55f, 1.35f, flightEnd, 0.11f, Easing.OUT_BACK)
            tl.tween("mover", TweenProp.SCALE_X, 1.35f, 1f, flightEnd + 0.11f, 0.12f, Easing.IN_OUT_SINE)
            tl.tween("mover", TweenProp.SCALE_Y, 1.35f, 1f, flightEnd + 0.11f, 0.12f, Easing.IN_OUT_SINE)
            tl.event(flightEnd, AnimEvent.Sound("move_step", 0.85f))
            tl.event(flightEnd + 0.04f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.5f))
        }
        return tl
    }

    // ============================================================ rook

    private fun buildRook(
        info: MoveInfo,
        from: Pair<Float, Float>,
        to: Pair<Float, Float>,
        nx: Float,
        ny: Float,
        angle: Float,
        perpX: Float,
        perpY: Float,
        dist: Float,
    ): AnimationTimeline {
        val tl = AnimationTimeline()
        addMover(tl, info, from)
        val capturePos = capturedPosition(info)
        if (info.isCapture) addCaptured(tl, info, capturePos)

        val isCapture = info.isCapture

        when {
            // ---- A: one square (small hop; squash on capture landing)
            dist < 1.5f -> {
                val total = 0.5f
                val peakAt = total * 0.45f
                tl.tween("mover", TweenProp.X, from.first, to.first, 0f, total, Easing.IN_OUT_SINE)
                tl.tween("mover", TweenProp.Y, from.second, to.second, 0f, total, Easing.IN_OUT_SINE)
                tl.tween("mover", TweenProp.HEIGHT, 0f, 0.36f, 0f, peakAt, Easing.OUT_SINE)
                tl.tween("mover", TweenProp.HEIGHT, 0.36f, 0f, peakAt, total - peakAt, Easing.IN_SINE)
                tl.tween("mover", TweenProp.SCALE_X, 1f, 1.14f, 0f, peakAt, Easing.OUT_SINE)
                tl.tween("mover", TweenProp.SCALE_Y, 1f, 1.14f, 0f, peakAt, Easing.OUT_SINE)
                tl.tween("mover", TweenProp.SCALE_X, 1.14f, 1f, peakAt, total - peakAt, Easing.IN_SINE)
                tl.tween("mover", TweenProp.SCALE_Y, 1.14f, 1f, peakAt, total - peakAt, Easing.IN_SINE)
                tl.event(0.02f, AnimEvent.Sound("jump", 0.7f))
                if (isCapture) {
                    val land = total - 0.12f
                    squashCaptured(tl, land)
                    tl.event(land, AnimEvent.Sound("heavy_impact", 0.9f))
                    tl.event(land, AnimEvent.Particles(ParticleKind.IMPACT, to.first, to.second, nx, ny, 0.9f))
                    tl.event(land, AnimEvent.Shake(0.3f, 0.28f))
                } else {
                    tl.event(total - 0.14f, AnimEvent.Sound("move_step", 0.8f))
                    tl.event(total - 0.1f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.55f))
                }
            }

            // ---- B: two squares (Netherite Spear lunge; capture = pushed off the board)
            dist < 2.5f -> {
                val dashStart = 0.1f
                val dashDur = 0.4f
                val dashEnd = dashStart + dashDur
                tl.addEntity("spear", PieceSprites.SPEAR, from.first + nx * 0.42f, from.second + ny * 0.42f) {
                    alpha = 0f
                    rotation = angle
                }
                tl.tween("spear", TweenProp.ALPHA, 0f, 1f, 0.02f, 0.08f, Easing.OUT_QUAD)
                tl.event(dashStart, AnimEvent.Sound("spear_lunge", 0.9f))
                val trailSteps = 6
                for (i in 1..trailSteps) {
                    val s = i.toFloat() / (trailSteps + 1)
                    tl.event(
                        dashStart + s * dashDur,
                        AnimEvent.Particles(
                            ParticleKind.SPEAR_TRAIL,
                            from.first + (to.first - from.first) * s,
                            from.second + (to.second - from.second) * s,
                            nx, ny, 0.85f,
                        ),
                    )
                }
                tl.tween("mover", TweenProp.X, from.first, to.first, dashStart, dashDur, Easing.IN_OUT_CUBIC)
                tl.tween("mover", TweenProp.Y, from.second, to.second, dashStart, dashDur, Easing.IN_OUT_CUBIC)
                smallBounce(tl, "mover", 0.12f, dashStart, dashEnd)
                tl.tween("mover", TweenProp.SCALE_X, 1f, 1.14f, dashStart, dashDur * 0.45f, Easing.OUT_QUAD)
                tl.tween("mover", TweenProp.SCALE_Y, 1f, 1.14f, dashStart, dashDur * 0.45f, Easing.OUT_QUAD)
                tl.tween("mover", TweenProp.SCALE_X, 1.14f, 1f, dashStart + dashDur * 0.45f, dashDur * 0.55f, Easing.IN_OUT_SINE)
                tl.tween("mover", TweenProp.SCALE_Y, 1.14f, 1f, dashStart + dashDur * 0.45f, dashDur * 0.55f, Easing.IN_OUT_SINE)
                if (isCapture) {
                    launchCaptured(tl, to, nx, ny, dashEnd - 0.04f, distance = 3.5f, spin = 330f)
                    tl.event(dashEnd - 0.02f, AnimEvent.Sound("heavy_impact", 0.95f))
                    tl.event(dashEnd - 0.02f, AnimEvent.Particles(ParticleKind.IMPACT, to.first, to.second, nx, ny, 1.05f))
                    tl.event(dashEnd - 0.02f, AnimEvent.Particles(ParticleKind.SLASH, to.first, to.second, nx, ny, 0.8f))
                    tl.event(dashEnd - 0.02f, AnimEvent.Shake(0.32f, 0.3f))
                } else {
                    tl.event(dashEnd - 0.04f, AnimEvent.Sound("move_step", 0.8f))
                    tl.event(dashEnd - 0.02f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.6f))
                }
                tl.tween("spear", TweenProp.ALPHA, 1f, 0f, dashEnd - 0.06f, 0.12f, Easing.LINEAR)
                tl.setVisible("spear", dashEnd + 0.08f, false)
            }

            // ---- C: three or more squares, quiet (Ender Pearl teleport)
            !isCapture -> {
                tl.event(0.02f, AnimEvent.Sound("ender_pearl", 0.9f))
                tl.addEntity("pearl", PieceSprites.ENDER_PEARL, from.first + nx * 0.15f, from.second + ny * 0.15f) {
                    scaleX = 0.85f
                    scaleY = 0.85f
                }
                val throwDur = 0.6f
                tl.tween("pearl", TweenProp.X, from.first + nx * 0.15f, to.first, 0.04f, throwDur, Easing.IN_OUT_SINE)
                tl.tween("pearl", TweenProp.Y, from.second + ny * 0.15f, to.second, 0.04f, throwDur, Easing.IN_OUT_SINE)
                tl.tween("pearl", TweenProp.HEIGHT, 0f, 1.3f, 0.04f, throwDur * 0.45f, Easing.OUT_SINE)
                tl.tween("pearl", TweenProp.HEIGHT, 1.3f, 0f, 0.04f + throwDur * 0.45f, throwDur * 0.55f, Easing.IN_SINE)
                tl.tween("pearl", TweenProp.ROTATION, 0f, 720f, 0.04f, throwDur, Easing.LINEAR)
                val trailSteps = 6
                for (i in 1..trailSteps) {
                    val s = i.toFloat() / (trailSteps + 1)
                    tl.event(
                        0.04f + s * throwDur,
                        AnimEvent.Particles(
                            ParticleKind.ENDER_PURPLE,
                            from.first + (to.first - from.first) * s,
                            from.second + (to.second - from.second) * s,
                            nx, ny, 0.75f,
                        ),
                    )
                }
                val vanishAt = 0.16f
                tl.event(vanishAt, AnimEvent.Particles(ParticleKind.TELEPORT_BURST, from.first, from.second, power = 1.1f))
                tl.setVisible("mover", vanishAt, false)
                val arriveAt = 0.04f + throwDur
                tl.event(arriveAt, AnimEvent.Sound("teleport", 1f))
                tl.event(arriveAt, AnimEvent.Particles(ParticleKind.TELEPORT_BURST, to.first, to.second, power = 1.25f))
                tl.setVisible("mover", arriveAt, true)
                tl.setX("mover", arriveAt, to.first)
                tl.setY("mover", arriveAt, to.second)
                tl.tween("mover", TweenProp.SCALE_X, 0.4f, 1.35f, arriveAt, 0.13f, Easing.OUT_BACK)
                tl.tween("mover", TweenProp.SCALE_Y, 0.4f, 1.35f, arriveAt, 0.13f, Easing.OUT_BACK)
                tl.tween("mover", TweenProp.SCALE_X, 1.35f, 1f, arriveAt + 0.13f, 0.13f, Easing.IN_OUT_SINE)
                tl.tween("mover", TweenProp.SCALE_Y, 1.35f, 1f, arriveAt + 0.13f, 0.13f, Easing.IN_OUT_SINE)
                tl.setVisible("pearl", arriveAt, false)
            }

            // ---- D: three or more squares, capture (Pearl Catch + Mace)
            else -> {
                tl.event(0.02f, AnimEvent.Sound("ender_pearl", 0.9f))
                tl.addEntity("pearl", PieceSprites.ENDER_PEARL, from.first + nx * 0.15f, from.second + ny * 0.15f) {
                    scaleX = 0.85f
                    scaleY = 0.85f
                }
                val throwDur = 0.54f
                tl.tween("pearl", TweenProp.X, from.first + nx * 0.15f, to.first, 0.04f, throwDur, Easing.IN_OUT_SINE)
                tl.tween("pearl", TweenProp.Y, from.second + ny * 0.15f, to.second, 0.04f, throwDur, Easing.IN_OUT_SINE)
                tl.tween("pearl", TweenProp.HEIGHT, 0f, 1.3f, 0.04f, throwDur * 0.45f, Easing.OUT_SINE)
                tl.tween("pearl", TweenProp.HEIGHT, 1.3f, 0f, 0.04f + throwDur * 0.45f, throwDur * 0.55f, Easing.IN_SINE)
                tl.tween("pearl", TweenProp.ROTATION, 0f, 720f, 0.04f, throwDur, Easing.LINEAR)
                val trailSteps = 6
                for (i in 1..trailSteps) {
                    val s = i.toFloat() / (trailSteps + 1)
                    tl.event(
                        0.04f + s * throwDur,
                        AnimEvent.Particles(
                            ParticleKind.ENDER_PURPLE,
                            from.first + (to.first - from.first) * s,
                            from.second + (to.second - from.second) * s,
                            nx, ny, 0.75f,
                        ),
                    )
                }
                // Wind Charge launches the rook skyward
                tl.event(0.14f, AnimEvent.Sound("wind_charge", 0.9f))
                tl.addEntity("wind", PieceSprites.WIND_CHARGE, from.first, from.second) {
                    alpha = 0f
                    scaleX = 0f
                    scaleY = 0f
                }
                tl.tween("wind", TweenProp.ALPHA, 0f, 1f, 0.12f, 0.05f, Easing.OUT_QUAD)
                tl.tween("wind", TweenProp.SCALE_X, 0f, 1.75f, 0.12f, 0.16f, Easing.OUT_BACK)
                tl.tween("wind", TweenProp.SCALE_Y, 0f, 1.75f, 0.12f, 0.16f, Easing.OUT_BACK)
                tl.tween("wind", TweenProp.HEIGHT, 0f, 1.6f, 0.16f, 0.2f, Easing.OUT_SINE)
                tl.tween("wind", TweenProp.ALPHA, 1f, 0f, 0.26f, 0.18f, Easing.IN_QUAD)
                tl.event(0.16f, AnimEvent.Particles(ParticleKind.WIND_BURST, from.first, from.second, power = 1.4f))
                tl.setVisible("mover", 0.16f, false)
                tl.setVisible("wind", 0.46f, false)
                // Pearl lands; the rook follows it to a point above the victim
                val arriveAt = 0.04f + throwDur
                tl.event(arriveAt, AnimEvent.Sound("teleport", 0.9f))
                tl.event(arriveAt, AnimEvent.Particles(ParticleKind.TELEPORT_BURST, to.first, to.second, power = 1.2f))
                tl.setVisible("pearl", arriveAt, false)
                tl.setVisible("mover", arriveAt + 0.03f, true)
                tl.setX("mover", arriveAt + 0.03f, to.first)
                tl.setY("mover", arriveAt + 0.03f, to.second)
                tl.setHeight("mover", arriveAt + 0.03f, 2.05f)
                tl.tween("mover", TweenProp.SCALE_X, 0.55f, 1.35f, arriveAt + 0.03f, 0.1f, Easing.OUT_BACK)
                tl.tween("mover", TweenProp.SCALE_Y, 0.55f, 1.35f, arriveAt + 0.03f, 0.1f, Easing.OUT_BACK)
                // Suspended above the pearl, mace in hands
                tl.addEntity("mace", PieceSprites.MACE, to.first, to.second) {
                    alpha = 0f
                    scaleX = 0f
                    scaleY = 0f
                    height = 2.4f
                    rotation = angle
                }
                tl.tween("mace", TweenProp.ALPHA, 0f, 1f, arriveAt + 0.06f, 0.06f, Easing.OUT_QUAD)
                tl.tween("mace", TweenProp.SCALE_X, 0f, 1.3f, arriveAt + 0.06f, 0.13f, Easing.OUT_BACK)
                tl.tween("mace", TweenProp.SCALE_Y, 0f, 1.3f, arriveAt + 0.06f, 0.13f, Easing.OUT_BACK)
                // Hang, then the dive
                val hangEnd = arriveAt + 0.32f
                tl.tween("mover", TweenProp.HEIGHT, 2.05f, 2.24f, arriveAt + 0.1f, hangEnd - arriveAt - 0.1f, Easing.OUT_SINE)
                val diveStart = hangEnd
                val diveDur = 0.17f
                tl.tween("mover", TweenProp.HEIGHT, 2.24f, 0f, diveStart, diveDur, Easing.IN_QUAD)
                tl.tween("mover", TweenProp.SCALE_X, 1.35f, 1f, diveStart, diveDur, Easing.IN_QUAD)
                tl.tween("mover", TweenProp.SCALE_Y, 1.35f, 1f, diveStart, diveDur, Easing.IN_QUAD)
                tl.tween("mace", TweenProp.HEIGHT, 2.4f, 0.12f, diveStart, diveDur, Easing.IN_QUAD)
                val impactAt = diveStart + diveDur
                tl.event(impactAt - 0.02f, AnimEvent.Sound("mace_strike", 1f))
                tl.event(impactAt, AnimEvent.Sound("heavy_impact", 1f))
                tl.event(impactAt, AnimEvent.Particles(ParticleKind.IMPACT, to.first, to.second, nx, ny, 1.35f))
                tl.event(impactAt, AnimEvent.Particles(ParticleKind.TELEPORT_BURST, to.first, to.second, nx, ny, 1.1f))
                tl.event(impactAt, AnimEvent.Shake(0.7f, 0.55f))
                squashCaptured(tl, impactAt)
                smallBounce(tl, "mover", 0.16f, impactAt + 0.02f, impactAt + 0.22f)
                tl.tween("mace", TweenProp.ALPHA, 1f, 0f, impactAt + 0.02f, 0.13f, Easing.LINEAR)
                tl.setVisible("mace", impactAt + 0.16f, false)
                tl.event(impactAt + 0.02f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.8f))
            }
        }
        return tl
    }

    // ============================================================ queen

    private fun buildQueen(
        info: MoveInfo,
        from: Pair<Float, Float>,
        to: Pair<Float, Float>,
        nx: Float,
        ny: Float,
        angle: Float,
        dist: Float,
    ): AnimationTimeline {
        val tl = AnimationTimeline()
        addMover(tl, info, from)
        val capturePos = capturedPosition(info)
        if (info.isCapture) addCaptured(tl, info, capturePos)

        val color = info.moved.color
        val isCapture = info.isCapture

        // 1) Elytra deploy + firework ignition
        tl.addEntity("elytra", PieceSprites.elytra(color), from.first, from.second) { alpha = 0f }
        tl.event(0.02f, AnimEvent.Sound("elytra_open", 0.9f))
        tl.tween("elytra", TweenProp.ALPHA, 0f, 1f, 0.02f, 0.12f, Easing.OUT_QUAD)
        // Wing flutter pulses
        tl.tween("elytra", TweenProp.SCALE_X, 1f, 1.22f, 0.04f, 0.11f, Easing.IN_OUT_SINE)
        tl.tween("elytra", TweenProp.SCALE_X, 1.22f, 1f, 0.15f, 0.11f, Easing.IN_OUT_SINE)
        tl.tween("elytra", TweenProp.SCALE_X, 1f, 1.22f, 0.26f, 0.11f, Easing.IN_OUT_SINE)
        tl.tween("elytra", TweenProp.SCALE_X, 1.22f, 1f, 0.37f, 0.11f, Easing.IN_OUT_SINE)

        tl.addEntity("rocket", PieceSprites.FIREWORK_ROCKET, from.first, from.second) {
            alpha = 0f
            scaleX = 0f
            scaleY = 0f
        }
        tl.tween("rocket", TweenProp.ALPHA, 0f, 1f, 0.1f, 0.05f, Easing.OUT_QUAD)
        tl.tween("rocket", TweenProp.SCALE_X, 0f, 1.05f, 0.1f, 0.13f, Easing.OUT_BACK)
        tl.tween("rocket", TweenProp.SCALE_Y, 0f, 1.05f, 0.1f, 0.13f, Easing.OUT_BACK)
        tl.event(0.14f, AnimEvent.Sound("firework_launch", 0.85f))
        tl.event(0.14f, AnimEvent.Particles(ParticleKind.FIREWORK_BURST, from.first, from.second, power = 0.8f))
        tl.event(0.16f, AnimEvent.Sound("queen_flight", 0.8f))

        // 2) Takeoff — rise and grow
        val takeoffStart = 0.17f
        val cruiseHeight = 2.0f
        val takeoffDur = 0.4f
        tl.tween("mover", TweenProp.HEIGHT, 0f, cruiseHeight, takeoffStart, takeoffDur, Easing.OUT_QUAD)
        tl.tween("mover", TweenProp.SCALE_X, 1f, 1.55f, takeoffStart, takeoffDur, Easing.OUT_QUAD)
        tl.tween("mover", TweenProp.SCALE_Y, 1f, 1.55f, takeoffStart, takeoffDur, Easing.OUT_QUAD)
        tl.tween("elytra", TweenProp.SCALE_X, 1f, 1.55f, takeoffStart, takeoffDur, Easing.OUT_QUAD)
        tl.tween("elytra", TweenProp.SCALE_Y, 1f, 1.55f, takeoffStart, takeoffDur, Easing.OUT_QUAD)
        tl.tween("elytra", TweenProp.HEIGHT, 0f, cruiseHeight, takeoffStart, takeoffDur, Easing.OUT_QUAD)
        tl.setVisible("rocket", takeoffStart + 0.12f, false)

        // 3) Flight across the board (passing above the destination) with a firework trail
        val flyStart = takeoffStart + takeoffDur
        val flyDur = 0.34f + dist * 0.14f
        val overshoot = if (isCapture) 1.15f else 0.45f
        val flyToX = to.first + nx * overshoot
        val flyToY = to.second + ny * overshoot
        tl.tween("mover", TweenProp.X, from.first, flyToX, flyStart, flyDur, Easing.IN_QUAD)
        tl.tween("mover", TweenProp.Y, from.second, flyToY, flyStart, flyDur, Easing.IN_QUAD)
        tl.tween("elytra", TweenProp.X, from.first, flyToX, flyStart, flyDur, Easing.IN_QUAD)
        tl.tween("elytra", TweenProp.Y, from.second, flyToY, flyStart, flyDur, Easing.IN_QUAD)
        if (isCapture) {
            tl.tween("mover", TweenProp.ROTATION, 0f, angle, flyStart, flyDur * 0.55f, Easing.IN_OUT_SINE)
            tl.tween("elytra", TweenProp.ROTATION, 0f, angle, flyStart, flyDur * 0.55f, Easing.IN_OUT_SINE)
        }
        val trailSteps = max(6, (dist * 2.2f).toInt())
        for (i in 1..trailSteps) {
            val s = i.toFloat() / (trailSteps + 1)
            tl.event(
                flyStart + s * flyDur,
                AnimEvent.Particles(
                    ParticleKind.FIREWORK_TRAIL,
                    from.first + (flyToX - from.first) * s,
                    from.second + (flyToY - from.second) * s,
                    nx, ny, 0.85f,
                ),
            )
        }

        if (isCapture) {
            // 4) Turn toward the victim, mace in hand, aggressive dive
            val maceIn = flyStart + flyDur - 0.14f
            tl.addEntity("mace", PieceSprites.MACE, to.first, to.second) {
                alpha = 0f
                scaleX = 0f
                scaleY = 0f
                height = cruiseHeight + 0.4f
                rotation = angle
            }
            tl.tween("mace", TweenProp.ALPHA, 0f, 1f, maceIn, 0.06f, Easing.OUT_QUAD)
            tl.tween("mace", TweenProp.SCALE_X, 0f, 1.35f, maceIn, 0.12f, Easing.OUT_BACK)
            tl.tween("mace", TweenProp.SCALE_Y, 0f, 1.35f, maceIn, 0.12f, Easing.OUT_BACK)
            val diveStart = flyStart + flyDur
            val diveDur = 0.2f
            tl.tween("mover", TweenProp.X, flyToX, to.first, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("mover", TweenProp.Y, flyToY, to.second, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("elytra", TweenProp.X, flyToX, to.first, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("elytra", TweenProp.Y, flyToY, to.second, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("mover", TweenProp.HEIGHT, cruiseHeight, 0f, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("mover", TweenProp.SCALE_X, 1.55f, 1f, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("mover", TweenProp.SCALE_Y, 1.55f, 1f, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("elytra", TweenProp.HEIGHT, cruiseHeight, 0f, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("elytra", TweenProp.SCALE_X, 1.55f, 0.4f, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("elytra", TweenProp.SCALE_Y, 1.55f, 0.4f, diveStart, diveDur, Easing.IN_QUAD)
            tl.tween("mace", TweenProp.HEIGHT, cruiseHeight + 0.4f, 0.12f, diveStart, diveDur, Easing.IN_QUAD)
            val impactAt = diveStart + diveDur
            tl.event(impactAt - 0.02f, AnimEvent.Sound("mace_strike", 1f))
            tl.event(impactAt, AnimEvent.Sound("heavy_impact", 1f))
            tl.event(impactAt, AnimEvent.Particles(ParticleKind.IMPACT, to.first, to.second, nx, ny, 1.35f))
            tl.event(impactAt, AnimEvent.Shake(0.65f, 0.5f))
            squashCaptured(tl, impactAt)
            smallBounce(tl, "mover", 0.17f, impactAt + 0.02f, impactAt + 0.22f)
            tl.setVisible("elytra", impactAt, false)
            tl.tween("mace", TweenProp.ALPHA, 1f, 0f, impactAt + 0.02f, 0.13f, Easing.LINEAR)
            tl.setVisible("mace", impactAt + 0.16f, false)
            tl.event(impactAt + 0.02f, AnimEvent.Sound("move_step", 0.75f))
            tl.event(impactAt + 0.02f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.75f))
        } else {
            // 4) Glide past the destination, then settle down gracefully
            val flyEnd = flyStart + flyDur
            val settleDur = 0.27f
            tl.tween("mover", TweenProp.X, flyToX, to.first, flyEnd, settleDur, Easing.OUT_CUBIC)
            tl.tween("mover", TweenProp.Y, flyToY, to.second, flyEnd, settleDur, Easing.OUT_CUBIC)
            tl.tween("elytra", TweenProp.X, flyToX, to.first, flyEnd, settleDur, Easing.OUT_CUBIC)
            tl.tween("elytra", TweenProp.Y, flyToY, to.second, flyEnd, settleDur, Easing.OUT_CUBIC)
            val landStart = flyEnd
            tl.tween("mover", TweenProp.HEIGHT, cruiseHeight, 0f, landStart, 0.34f, Easing.OUT_SINE)
            tl.tween("mover", TweenProp.SCALE_X, 1.55f, 1f, landStart, 0.34f, Easing.OUT_SINE)
            tl.tween("mover", TweenProp.SCALE_Y, 1.55f, 1f, landStart, 0.34f, Easing.OUT_SINE)
            tl.tween("elytra", TweenProp.HEIGHT, cruiseHeight, 0f, landStart, 0.34f, Easing.OUT_SINE)
            tl.tween("elytra", TweenProp.SCALE_X, 1.55f, 1f, landStart, 0.34f, Easing.OUT_SINE)
            tl.tween("elytra", TweenProp.SCALE_Y, 1.55f, 1f, landStart, 0.34f, Easing.OUT_SINE)
            val touchdown = landStart + 0.34f
            tl.event(touchdown - 0.02f, AnimEvent.Sound("move_step", 0.8f))
            tl.event(touchdown - 0.04f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.7f))
            tl.tween("elytra", TweenProp.ALPHA, 1f, 0f, touchdown, 0.16f, Easing.LINEAR)
            tl.setVisible("elytra", touchdown + 0.17f, false)
        }
        return tl
    }

    // ============================================================ king

    private fun buildKing(
        info: MoveInfo,
        from: Pair<Float, Float>,
        to: Pair<Float, Float>,
        nx: Float,
        ny: Float,
        angle: Float,
        dist: Float,
    ): AnimationTimeline {
        if (info.isCastleKingside || info.isCastleQueenside) {
            return buildCastle(info, from, to, nx, ny)
        }
        val tl = AnimationTimeline()
        addMover(tl, info, from)
        val capturePos = capturedPosition(info)
        if (info.isCapture) addCaptured(tl, info, capturePos)

        val isCapture = info.isCapture
        // Clamped lean toward the direction of travel (unreadable for pure vertical runs, subtle anyway)
        val lean = (nx * 11f).coerceIn(-12f, 12f)

        if (isCapture) {
            // 1) Run up to the victim and stop short of it
            val stopX = to.first - nx * 0.42f
            val stopY = to.second - ny * 0.42f
            tl.tween("mover", TweenProp.X, from.first, stopX, 0f, 0.3f, Easing.IN_OUT_QUAD)
            tl.tween("mover", TweenProp.Y, from.second, stopY, 0f, 0.3f, Easing.IN_OUT_QUAD)
            smallBounce(tl, "mover", 0.13f, 0.02f, 0.15f)
            smallBounce(tl, "mover", 0.13f, 0.15f, 0.28f)
            tl.tween("mover", TweenProp.ROTATION, 0f, lean, 0f, 0.18f, Easing.OUT_SINE)
            tl.event(0.05f, AnimEvent.Sound("move_step", 0.85f))
            tl.event(0.17f, AnimEvent.Sound("move_step", 0.85f))
            // 2) Arm extends and punches
            val armX = stopX + nx * 0.32f
            val armY = stopY + ny * 0.32f
            tl.addEntity("arm", PieceSprites.punchArm(info.moved.color), armX, armY) {
                alpha = 0f
                scaleX = 0f
                rotation = angle
            }
            tl.tween("arm", TweenProp.ALPHA, 0f, 1f, 0.32f, 0.04f, Easing.OUT_QUAD)
            tl.tween("arm", TweenProp.SCALE_X, 0f, 1.45f, 0.32f, 0.16f, Easing.OUT_BACK)
            tl.event(0.44f, AnimEvent.Sound("punch", 0.95f))
            // 3) Victim is launched away
            launchCaptured(tl, to, nx, ny, 0.46f, distance = 3.3f, spin = 700f)
            tl.event(0.48f, AnimEvent.Sound("heavy_impact", 0.85f))
            tl.event(0.48f, AnimEvent.Particles(ParticleKind.IMPACT, to.first, to.second, nx, ny, 1.15f))
            tl.event(0.48f, AnimEvent.Shake(0.4f, 0.32f))
            // 4) Arm retracts; the king steps into the square
            tl.tween("arm", TweenProp.SCALE_X, 1.45f, 0f, 0.52f, 0.16f, Easing.IN_CUBIC)
            tl.setVisible("arm", 0.7f, false)
            tl.tween("mover", TweenProp.ROTATION, lean, 0f, 0.4f, 0.18f, Easing.IN_OUT_SINE)
            tl.tween("mover", TweenProp.X, stopX, to.first, 0.56f, 0.18f, Easing.IN_OUT_QUAD)
            tl.tween("mover", TweenProp.Y, stopY, to.second, 0.56f, 0.18f, Easing.IN_OUT_QUAD)
            tl.event(0.71f, AnimEvent.Sound("move_step", 0.8f))
        } else {
            // Grounded sprint with rapid steps
            val runDur = 0.34f
            tl.tween("mover", TweenProp.X, from.first, to.first, 0f, runDur, Easing.IN_OUT_QUAD)
            tl.tween("mover", TweenProp.Y, from.second, to.second, 0f, runDur, Easing.IN_OUT_QUAD)
            smallBounce(tl, "mover", 0.13f, 0.01f, 0.13f)
            smallBounce(tl, "mover", 0.13f, 0.13f, 0.25f)
            smallBounce(tl, "mover", 0.11f, 0.24f, 0.36f)
            tl.tween("mover", TweenProp.ROTATION, 0f, lean, 0f, 0.14f, Easing.OUT_SINE)
            tl.tween("mover", TweenProp.ROTATION, lean, 0f, 0.22f, 0.16f, Easing.IN_OUT_SINE)
            // Heavy stop: squash, then settle
            tl.tween("mover", TweenProp.SCALE_Y, 1f, 0.86f, runDur, 0.06f, Easing.OUT_QUAD)
            tl.tween("mover", TweenProp.SCALE_X, 1f, 1.15f, runDur, 0.06f, Easing.OUT_QUAD)
            tl.tween("mover", TweenProp.SCALE_Y, 0.86f, 1f, runDur + 0.06f, 0.11f, Easing.OUT_BACK)
            tl.tween("mover", TweenProp.SCALE_X, 1.15f, 1f, runDur + 0.06f, 0.11f, Easing.OUT_BACK)
            tl.event(0.06f, AnimEvent.Sound("move_step", 0.85f))
            tl.event(0.18f, AnimEvent.Sound("move_step", 0.85f))
            tl.event(0.3f, AnimEvent.Sound("move_step", 0.85f))
            tl.event(runDur + 0.02f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.65f))
        }
        return tl
    }

    private fun buildCastle(
        info: MoveInfo,
        from: Pair<Float, Float>,
        to: Pair<Float, Float>,
        nx: Float,
        ny: Float,
    ): AnimationTimeline {
        val tl = AnimationTimeline()
        val rank = if (info.moved.color == Color.WHITE) 0 else 7
        val kingside = info.isCastleKingside
        val rookFrom = squareCenter(Square(rank * 8 + if (kingside) 7 else 0))
        val rookTo = squareCenter(Square(rank * 8 + if (kingside) 5 else 3))
        val rookSprite = PieceSprites.pieceByType(PieceType.ROOK, info.moved.color)

        // Rook entity first so the king draws on top of it
        tl.addEntity("rook", rookSprite, rookFrom.first, rookFrom.second)
        addMover(tl, info, from)

        // 1) Wind Charge detonates at the king's feet
        tl.addEntity("wind", PieceSprites.WIND_CHARGE, from.first, from.second) {
            alpha = 0f
            scaleX = 0f
            scaleY = 0f
        }
        tl.event(0.02f, AnimEvent.Sound("wind_charge", 0.9f))
        tl.event(0.05f, AnimEvent.Particles(ParticleKind.WIND_BURST, from.first, from.second, power = 1.6f))
        tl.event(0.08f, AnimEvent.Sound("castle", 0.95f))
        tl.tween("wind", TweenProp.ALPHA, 0f, 1f, 0.02f, 0.05f, Easing.OUT_QUAD)
        tl.tween("wind", TweenProp.SCALE_X, 0f, 1.7f, 0.02f, 0.18f, Easing.OUT_BACK)
        tl.tween("wind", TweenProp.SCALE_Y, 0f, 1.7f, 0.02f, 0.18f, Easing.OUT_BACK)
        tl.tween("wind", TweenProp.HEIGHT, 0f, 1.3f, 0.08f, 0.2f, Easing.OUT_SINE)
        tl.tween("wind", TweenProp.ALPHA, 1f, 0f, 0.24f, 0.2f, Easing.IN_QUAD)
        tl.setVisible("wind", 0.46f, false)
        // 2) King's parabolic jump
        tl.tween("mover", TweenProp.X, from.first, to.first, 0.14f, 0.74f, Easing.IN_OUT_CUBIC)
        tl.tween("mover", TweenProp.HEIGHT, 0f, 1.0f, 0.14f, 0.36f, Easing.OUT_SINE)
        tl.tween("mover", TweenProp.HEIGHT, 1.0f, 0f, 0.5f, 0.38f, Easing.IN_SINE)
        tl.tween("mover", TweenProp.SCALE_X, 1f, 1.3f, 0.14f, 0.36f, Easing.OUT_SINE)
        tl.tween("mover", TweenProp.SCALE_Y, 1f, 1.3f, 0.14f, 0.36f, Easing.OUT_SINE)
        tl.tween("mover", TweenProp.SCALE_X, 1.3f, 1f, 0.5f, 0.38f, Easing.IN_SINE)
        tl.tween("mover", TweenProp.SCALE_Y, 1.3f, 1f, 0.5f, 0.38f, Easing.IN_SINE)
        // 3) The rook slides beneath the jumping king
        tl.tween("rook", TweenProp.X, rookFrom.first, rookTo.first, 0.26f, 0.56f, Easing.IN_OUT_CUBIC)
        smallBounce(tl, "rook", 0.1f, 0.3f, 0.56f)
        tl.event(0.3f, AnimEvent.Sound("jump", 0.7f))
        // 4) Touchdown
        tl.event(0.88f, AnimEvent.Sound("move_step", 0.85f))
        tl.event(0.9f, AnimEvent.Particles(ParticleKind.DUST, to.first, to.second, power = 0.7f))
        tl.event(0.9f, AnimEvent.Particles(ParticleKind.DUST, rookTo.first, rookTo.second, power = 0.6f))
        return tl
    }
}
