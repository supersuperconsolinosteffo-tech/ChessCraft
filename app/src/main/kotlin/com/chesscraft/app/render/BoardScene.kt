package com.chesscraft.app.render

import com.chesscraft.core.chess.Piece

/** One textured quad to draw this frame (board pieces, animation entities, particles). */
class SpriteDrawCall(
    val sprite: String,
    val x: Float, val y: Float,
    val w: Float, val h: Float,
    val rotation: Float = 0f,
    val alpha: Float = 1f,
    val r: Float = 1f, val g: Float = 1f, val b: Float = 1f,
    val flipX: Boolean = false,
    /** Altitude above the board (drives lift + shadow). */
    val height: Float = 0f,
    /** Whether to draw a drop shadow at the ground position. */
    val shadow: Boolean = false,
)

/**
 * Immutable snapshot of everything the GL renderer needs for one frame.
 * Rebuilt every frame by the controller (main thread); the GL thread only reads it.
 */
class SceneState(
    /** 64 board slots; index = rank*8 + file. Null = empty. */
    val board: Array<Piece?>,
    /** Post-move squares hidden while the animation timeline owns them. */
    val hidden: Set<Int>,
    val selected: Int,
    /** Target square -> true when it's a capture (brackets) vs a quiet move (dot). */
    val targets: Map<Int, Boolean>,
    val lastFrom: Int,
    val lastTo: Int,
    /** Square index of the side-to-move king when in check, else -1. */
    val checkSquare: Int,
    /** Animation-layer sprites (above the board). */
    val sprites: List<SpriteDrawCall>,
    /** Seconds since game start (drives highlight pulses). */
    val timeSeconds: Float,
    val shakeX: Float,
    val shakeY: Float,
    val tintLight: FloatArray,
    val tintDark: FloatArray,
    val tintFrame: FloatArray,
    val clearColor: Int,
) {
    companion object {
        fun empty(): SceneState = SceneState(
            board = Array(64) { null },
            hidden = emptySet(),
            selected = -1,
            targets = emptyMap(),
            lastFrom = -1,
            lastTo = -1,
            checkSquare = -1,
            sprites = emptyList(),
            timeSeconds = 0f,
            shakeX = 0f,
            shakeY = 0f,
            tintLight = floatArrayOf(1f, 1f, 1f),
            tintDark = floatArrayOf(1f, 1f, 1f),
            tintFrame = floatArrayOf(1f, 1f, 1f),
            clearColor = 0xFF0D140D.toInt(),
        )
    }
}
