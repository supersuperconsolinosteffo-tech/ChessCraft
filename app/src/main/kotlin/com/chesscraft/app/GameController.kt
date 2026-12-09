package com.chesscraft.app

import android.view.Choreographer
import android.view.HapticFeedbackConstants
import com.chesscraft.app.render.BoardGLSurfaceView
import com.chesscraft.app.render.SceneState
import com.chesscraft.app.render.SpriteDrawCall
import com.chesscraft.app.ui.GameScreen
import com.chesscraft.app.ui.ResultOverlay
import com.chesscraft.core.ai.AiPlayer
import com.chesscraft.core.ai.BotDifficulty
import com.chesscraft.core.anim.AnimEvent
import com.chesscraft.core.anim.AnimationTimeline
import com.chesscraft.core.anim.MoveAnimator
import com.chesscraft.core.anim.ParticleKind
import com.chesscraft.core.anim.ParticleShape
import com.chesscraft.core.anim.ParticleSystem
import com.chesscraft.core.anim.ScreenShake
import com.chesscraft.core.chess.ChessGame
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.GameResult
import com.chesscraft.core.chess.GameStatus
import com.chesscraft.core.chess.Move
import com.chesscraft.core.chess.MoveInfo
import com.chesscraft.core.chess.Piece
import com.chesscraft.core.chess.PieceType
import com.chesscraft.core.chess.Square
import java.util.concurrent.Executors

/**
 * Orchestrates a single match: owns the authoritative [ChessGame], drives the
 * deterministic animation timelines on the UI thread (60 FPS via Choreographer),
 * dispatches bot searches off-thread, synchronizes audio with animation events and
 * refreshes the HUD. The chess state is always committed before its animation plays,
 * so skipping an animation can never corrupt the game.
 */
class GameController(
    private val activity: MainActivity,
    private val screen: GameScreen,
    private val mode: SaveManager.Mode,
    private val playerColor: Color,
    private val difficulty: BotDifficulty,
) {

    private val app = activity.application as ChessCraftApplication
    private val settings: SettingsManager = app.settings
    private val audio: AudioManager = app.audioManager
    private val saveManager = SaveManager(activity)

    private val game = ChessGame()
    private val ai = AiPlayer()
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "chesscraft-ai").apply { isDaemon = true } }

    private val particles = ParticleSystem(512)
    private val shake = ScreenShake(settings.screenShakeEnabled())

    private var generation = 0
    private var attached = false
    private var lastFrameNanos = 0L
    private var timeSeconds = 0f

    private var selected = -1
    private var selectedMoves: List<Move> = emptyList()
    private var lastMoveFrom = -1
    private var lastMoveTo = -1

    private var activeTimeline: AnimationTimeline? = null
    private var hiddenSquares: Set<Int> = emptySet()
    private var lastInfo: MoveInfo? = null
    private var awaitingPromotion = false
    private var pendingPromotionMove: Move? = null
    private var queuedPromotion: MoveInfo? = null
    private var animating = false
    private var gameOver = false
    private var botThinking = false

    private val botColor: Color = playerColor.opponent()

    private val frameCallback = Choreographer.FrameCallback { frameTimeNanos -> frame(frameTimeNanos) }

    val isBotMode: Boolean get() = mode == SaveManager.Mode.BOT

    // ------------------------------------------------------------- lifecycle

    fun start(saved: SaveManager.SavedGame? = null) {
        if (saved != null) {
            if (!game.restoreFromMoves(saved.uciMoves)) {
                // corrupt save — start fresh rather than crash
                game.restart()
            }
        }
        particles.clear()
        shake.reset()
        selected = -1
        selectedMoves = emptyList()
        lastMoveFrom = -1
        lastMoveTo = -1
        // Discard any animation/promotion/selection state carried over from a previous match:
        // a restart or a fresh game must never inherit a live timeline from an old board.
        activeTimeline = null
        hiddenSquares = emptySet()
        queuedPromotion = null
        awaitingPromotion = false
        pendingPromotionMove = null
        lastInfo = null
        botThinking = false
        screen.hidePromotion()
        animating = false
        gameOver = game.isGameOver()
        timeSeconds = 0f

        screen.boardView.onSquareTap = { handleTap(it) }
        configurePlayers()
        refreshHud()
        audio.playSfx("game_start")
        if (saved != null && game.history().isNotEmpty()) {
            lastMoveFrom = game.history().last().move.from.index
            lastMoveTo = game.history().last().move.to.index
        }
        attach()
        if (gameOver) {
            onGameOver()
        } else if (isBotMode && game.position.sideToMove == botColor) {
            scheduleBotMove()
        }
    }

    fun detach() {
        // Invalidate pending bot results targeted at this controller before tearing down;
        // otherwise a search that completes after the user leaves can still mutate the
        // (possibly detached) screen and write a stale autosave.
        generation++
        attached = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        executor.shutdown()
    }

    // ------------------------------------------------------------- frame loop

    private fun attach() {
        attached = true
        lastFrameNanos = 0L
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    /** Human-side resignation: the player concedes in BOT mode; the side to move concedes in friend matches. */
    fun resignHuman() {
        if (gameOver) return
        val loser = if (isBotMode) playerColor else game.position.sideToMove
        game.resign(loser)
        saveManager.clear()
        onGameOver()
    }

    /** Reset the board and replay from the initial position. */
    fun restartMatch() {
        generation++ // invalidate any pending bot results
        game.restart()
        screen.hideResult()
        start(null)
    }

    private fun frame(frameTimeNanos: Long) {
        // The frame callback must never throw — an exception here kills the process from the
        // Choreographer path. On failure the timeline is dropped (the chess state is already
        // committed) and the full trace is persisted for analysis; rendering keeps going.
        try {
            frameBody(frameTimeNanos)
        } catch (t: Throwable) {
            CrashReporter.recordRecovered(app, "frame", t)
            val committedInfo = lastInfo
            activeTimeline = null
            hiddenSquares = emptySet()
            queuedPromotion = null
            animating = false
            if (committedInfo != null) {
                // Move was committed but its animation never completed: finish the sequence
                // (refresh HUD, check/checkmate feedback, game-over detection, bot scheduling).
                try {
                    finishMoveSequence()
                } catch (t2: Throwable) {
                    CrashReporter.recordRecovered(app, "frame-finish", t2)
                }
            } else {
                try {
                    publishScene()
                } catch (t2: Throwable) {
                    CrashReporter.recordRecovered(app, "frame-recovery", t2)
                }
            }
        }
        if (attached) Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun frameBody(frameTimeNanos: Long) {
        val dt = if (lastFrameNanos == 0L) 1f / 60f else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
        }
        lastFrameNanos = frameTimeNanos
        timeSeconds += dt

        activeTimeline?.let { tl ->
            val speed = settings.animationSpeed().scale
            val events = tl.update(dt * speed)
            for (event in events) handleAnimEvent(event)
            if (tl.finished) onTimelineFinished()
        }

        particles.quality = settings.animationQuality().particleScale
        particles.update(dt)
        shake.enabled = settings.screenShakeEnabled()
        shake.update(dt)
        publishScene()
    }

    // ------------------------------------------------------------- input

    private fun handleTap(index: Int) {
        if (awaitingPromotion) return
        if (gameOver) return
        if (animating) {
            skipAnimation()
            return
        }
        if (isBotMode && game.position.sideToMove == botColor) {
            audio.playSfx("ui_error")
            return
        }

        val piece = game.position.pieceAt(Square(index))
        if (selected == -1) {
            if (piece != null && piece.color == game.position.sideToMove) select(index)
            return
        }
        if (index == selected) {
            deselect()
            audio.playSfx("ui_click")
            return
        }
        val move = selectedMoves.firstOrNull { it.to.index == index }
        if (move == null) {
            if (piece != null && piece.color == game.position.sideToMove) {
                select(index)
            } else {
                deselect()
                audio.playSfx("ui_error")
            }
            return
        }
        attemptMove(move)
    }

    private fun select(index: Int) {
        selected = index
        selectedMoves = game.legalMovesFrom(Square(index))
        audio.playSfx("ui_click")
        publishScene()
    }

    private fun deselect() {
        selected = -1
        selectedMoves = emptyList()
    }

    private fun attemptMove(move: Move) {
        if (move.promotion == null && isPromotionMove(move)) {
            awaitingPromotion = true
            pendingPromotionMove = move
            screen.showPromotion(game.position.sideToMove)
            return
        }
        commitMove(move)
    }

    private fun isPromotionMove(move: Move): Boolean {
        val pawn = game.position.pieceAt(move.from) ?: return false
        if (pawn.type != PieceType.PAWN) return false
        val targetRank = move.to.rank
        return targetRank == 0 || targetRank == 7
    }

    fun onPromotionChosen(type: PieceType) {
        val base = pendingPromotionMove ?: return
        awaitingPromotion = false
        pendingPromotionMove = null
        screen.hidePromotion()
        commitMove(Move(base.from, base.to, type))
    }

    // ------------------------------------------------------------- move flow

    private fun commitMove(move: Move) {
        deselect()
        val info = try {
            game.applyMove(move)
        } catch (e: IllegalArgumentException) {
            // defensive: UI should never emit illegal moves; recover gracefully
            refreshHud()
            return
        }
        lastInfo = info
        lastMoveFrom = info.move.from.index
        lastMoveTo = info.move.to.index
        saveGame()

        val timeline = try {
            MoveAnimator.build(info)
        } catch (t: Throwable) {
            // Move is already committed; the animation is presentation. Never die here —
            // record the trace and continue with the move visible (state-driven rendering).
            CrashReporter.recordRecovered(app, "commitMove-build", t)
            activeTimeline = null
            hiddenSquares = emptySet()
            queuedPromotion = null
            animating = false
            try {
                finishMoveSequence()
            } catch (t2: Throwable) {
                CrashReporter.recordRecovered(app, "commitMove-finish", t2)
            }
            return
        }
        hiddenSquares = MoveAnimator.hiddenStateSquares(info)
        queuedPromotion = if (info.promotion != null) info else null

        if (settings.skipAnimations()) {
            timeline.skip()
            onTimelineFinished() // consumes queued promotion if any (plays instantly too)
            return
        }
        activeTimeline = timeline
        animating = true
        publishScene()
    }

    private fun skipAnimation() {
        activeTimeline?.skip()
        // onTimelineFinished runs inside the next frame tick
    }

    private fun handleAnimEvent(event: AnimEvent) {
        when (event) {
            is AnimEvent.Sound -> audio.playSfx(event.name)
            is AnimEvent.Particles -> {
                if (settings.particlesEnabled()) {
                    particles.emit(event.kind, event.x, event.y, event.dirX, event.dirY, event.power)
                }
            }
            is AnimEvent.Shake -> {
                shake.shake(event.strength, event.duration)
                screen.boardView.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            }
        }
    }

    private fun onTimelineFinished() {
        activeTimeline = null
        hiddenSquares = emptySet()

        val promotion = queuedPromotion
        if (promotion != null) {
            queuedPromotion = null
            // keep the destination hidden until the transformation completes
            hiddenSquares = setOf(promotion.move.to.index)
            val transformation = MoveAnimator.buildPromotion(
                promotion.move.to,
                promotion.promotion!!,
                promotion.moved.color,
            )
            if (settings.skipAnimations()) {
                transformation.skip()
                finishMoveSequence()
            } else {
                activeTimeline = transformation
                animating = true
            }
            return
        }
        finishMoveSequence()
    }

    private fun finishMoveSequence() {
        animating = false
        refreshHud()

        val info = lastInfo
        if (info != null && info.isCheckmate) {
            audio.playSfx("checkmate")
        } else if (info != null && info.givesCheck) {
            audio.playSfx("check")
            screen.flashCheck()
        }
        lastInfo = null

        if (game.isGameOver()) {
            onGameOver()
            return
        }
        if (isBotMode && game.position.sideToMove == botColor) {
            scheduleBotMove()
        }
    }

    private fun scheduleBotMove() {
        botThinking = true
        refreshPlayers()
        val snapshot = game.position.copy()
        val difficultySnapshot = difficulty
        val gen = ++generation
        executor.execute {
            val outcome = runCatching { ai.chooseMove(snapshot, difficultySnapshot) }
            activity.runOnUiThread {
                if (gen != generation) return@runOnUiThread
                botThinking = false
                if (gameOver) return@runOnUiThread
                outcome.fold(
                    onSuccess = { chosen -> if (chosen != null) commitMove(chosen) else onGameOver() },
                    onFailure = { t ->
                        // The search blew up off-thread. Persist the full trace, keep the match
                        // alive with a deterministic legal fallback, and surface it on next launch.
                        CrashReporter.recordRecovered(app, "bot-search", t)
                        val fallback = try {
                            com.chesscraft.core.chess.MoveGenerator.legalMoves(snapshot).firstOrNull()
                        } catch (t2: Throwable) {
                            CrashReporter.recordRecovered(app, "bot-search-fallback", t2)
                            null
                        }
                        if (fallback != null) commitMove(fallback) else onGameOver()
                    },
                )
            }
        }
    }

    // ------------------------------------------------------------- game over

    private fun onGameOver() {
        gameOver = true
        botThinking = false
        saveManager.clear()
        val result = game.result() ?: return
        val sans = game.moveSans()
        val moves = (sans.size + 1) / 2
        val whiteCaptures = game.capturedBy(Color.WHITE).size
        val blackCaptures = game.capturedBy(Color.BLACK).size

        val winner = when (result) {
            GameResult.WHITE_WIN -> Color.WHITE
            GameResult.BLACK_WIN -> Color.BLACK
            GameResult.DRAW -> null
        }

        val reason = when (game.status()) {
            GameStatus.CHECKMATE -> "Checkmate"
            GameStatus.STALEMATE -> "Stalemate"
            GameStatus.DRAW_FIFTY_MOVE -> "Fifty-move rule"
            GameStatus.DRAW_REPETITION -> "Threefold repetition"
            GameStatus.DRAW_INSUFFICIENT_MATERIAL -> "Insufficient material"
            GameStatus.RESIGNED -> "Resignation"
            else -> "Game over"
        }

        val headline: String
        val subtitle: String
        val artwork: ResultOverlay.Artwork
        if (winner == null) {
            headline = "DRAW"
            subtitle = reason
            artwork = ResultOverlay.Artwork.DRAW
            audio.playSfx("draw")
        } else if (isBotMode) {
            val playerWon = winner == playerColor
            headline = if (playerWon) "VICTORY!" else "DEFEAT"
            subtitle = "$reason — ${if (playerWon) "You win" else "${difficulty.displayName} bot wins"}"
            artwork = if (playerWon) ResultOverlay.Artwork.VICTORY else ResultOverlay.Artwork.DEFEAT
            audio.playSfx(if (playerWon) "victory" else "defeat")
            if (playerWon && settings.particlesEnabled()) celebrationBurst()
        } else {
            headline = if (winner == Color.WHITE) "WHITE WINS" else "BLACK WINS"
            subtitle = reason
            artwork = ResultOverlay.Artwork.VICTORY
            audio.playSfx("victory")
            if (settings.particlesEnabled()) celebrationBurst()
        }

        screen.setTurnChip("GAME OVER", gold = false)
        screen.setTopActive(false)
        screen.setBottomActive(false)

        val detail = "$moves moves · White captured $whiteCaptures · Black captured $blackCaptures"
        screen.showResult(artwork, headline, subtitle, detail)
    }

    private fun celebrationBurst() {
        // confetti storm from the center of the board
        val boardCenter = 4f
        particles.emit(ParticleKind.CONFETTI, boardCenter, boardCenter - 1.5f, power = 1.6f)
        particles.emit(ParticleKind.CONFETTI, boardCenter - 2f, boardCenter, power = 1.2f)
        particles.emit(ParticleKind.CONFETTI, boardCenter + 2f, boardCenter, power = 1.2f)
        particles.emit(ParticleKind.GOLD_PILLAR, boardCenter, boardCenter, power = 1.4f)
        shake.shake(0.25f, 0.5f)
    }

    // ------------------------------------------------------------- hud/scene

    private fun configurePlayers() {
        if (isBotMode) {
            val botName = "BOT · ${difficulty.displayName.uppercase()}"
            if (playerColor == Color.WHITE) {
                screen.setBottomPlayer("YOU · WHITE", "Your battle standard")
                screen.setTopPlayer(botName, difficulty.description)
            } else {
                screen.setTopPlayer("YOU · BLACK", "Your battle standard")
                screen.setBottomPlayer(botName, difficulty.description)
            }
        } else {
            screen.setBottomPlayer("WHITE", "Local player one")
            screen.setTopPlayer("BLACK", "Local player two")
        }
    }

    private fun refreshPlayers() {
        if (isBotMode) {
            val botSubtitle = if (botThinking) "Calculating the perfect line…" else difficulty.description
            if (playerColor == Color.WHITE) {
                screen.setTopPlayer("BOT · ${difficulty.displayName.uppercase()}", botSubtitle)
            } else {
                screen.setBottomPlayer("BOT · ${difficulty.displayName.uppercase()}", botSubtitle)
            }
        }
    }

    private fun refreshHud() {
        screen.setHistory(game.moveSans())
        screen.setBottomCaptured(game.capturedBy(Color.WHITE))
        screen.setTopCaptured(game.capturedBy(Color.BLACK))
        val whiteToMove = game.position.sideToMove == Color.WHITE
        screen.setTurnChip(if (whiteToMove) "WHITE TO MOVE" else "BLACK TO MOVE", gold = true)
        screen.setBottomActive(whiteToMove && !gameOver)
        screen.setTopActive(!whiteToMove && !gameOver)
        refreshPlayers()
        publishScene()
    }

    private fun publishScene() {
        val board = Array(64) { i -> game.position.pieceAt(Square(i)) }
        val targets: Map<Int, Boolean> = if (settings.moveHints() && selected != -1) {
            selectedMoves
                .map { move ->
                    val isCapture = game.position.pieceAt(move.to) != null ||
                        (game.position.pieceAt(move.from)?.type == PieceType.PAWN && move.to.file != move.from.file)
                    move.to.index to isCapture
                }
                .toMap()
        } else emptyMap()

        val theme = settings.theme()
        val sprites = ArrayList<SpriteDrawCall>(32)

        activeTimeline?.activeEntities()?.forEach { entity ->
            sprites.add(
                SpriteDrawCall(
                    sprite = entity.sprite,
                    x = entity.x,
                    y = entity.y,
                    w = 0.92f * entity.scaleX,
                    h = 0.92f * entity.scaleY,
                    rotation = entity.rotation,
                    alpha = entity.alpha,
                    flipX = entity.flipX,
                    height = entity.height,
                    shadow = entity.height > 0.04f,
                ),
            )
        }

        if (settings.particlesEnabled() || particles.activeCount > 0) {
            particles.forEach { p ->
                sprites.add(
                    SpriteDrawCall(
                        sprite = when (p.shape) {
                            ParticleShape.PIXEL -> "particle_pixel"
                            ParticleShape.STAR -> "particle_star"
                            ParticleShape.PUFF -> "particle_puff"
                        },
                        x = p.x,
                        y = p.y,
                        w = p.sizeAtLife() * 2.4f,
                        h = p.sizeAtLife() * 2.4f,
                        rotation = p.spin * 57.2958f,
                        alpha = p.alphaAtLife(),
                        r = p.r, g = p.g, b = p.b,
                        shadow = false,
                    ),
                )
            }
        }

        val checkSquare = findCheckSquare()

        screen.boardView.publishScene(
            SceneState(
                board = board,
                hidden = hiddenSquares,
                selected = selected,
                targets = targets,
                lastFrom = lastMoveFrom,
                lastTo = lastMoveTo,
                checkSquare = checkSquare,
                sprites = sprites,
                timeSeconds = timeSeconds,
                shakeX = shake.offsetX,
                shakeY = shake.offsetY,
                tintLight = theme.squareTintLight(),
                tintDark = theme.squareTintDark(),
                tintFrame = theme.frameTint(),
                clearColor = theme.clearColor(),
            ),
        )
    }

    private fun findCheckSquare(): Int {
        val status = game.status()
        if (status != GameStatus.CHECK && status != GameStatus.CHECKMATE) return -1
        val side = game.position.sideToMove
        for (i in 0 until 64) {
            val piece = game.position.pieceAt(Square(i)) ?: continue
            if (piece.type == PieceType.KING && piece.color == side) return i
        }
        return -1
    }

    private fun saveGame() {
        saveManager.save(mode, playerColor, difficulty, game.moveUcis())
    }

}
