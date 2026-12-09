package com.chesscraft.app.render

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.GLSurfaceView
import com.chesscraft.app.Atlas
import com.chesscraft.app.ChessCraftApplication
import com.chesscraft.core.chess.Piece
import com.chesscraft.core.chess.PieceType
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * GL ES 2.0 renderer for the 8x8 top-down board. Pure 2D: one atlas texture,
 * one batched draw call configuration, camera = orthographic with shake offsets.
 * All game state arrives as an immutable [SceneState] snapshot; this class never
 * mutates chess or animation state.
 */
class ChessRenderer(context: Context) : GLSurfaceView.Renderer {

    private val app = context.applicationContext as ChessCraftApplication
    private val atlas = Atlas(app.assets)
    private val batch = SpriteBatch()
    private val camera = BoardCamera()

    @Volatile
    var scene: SceneState = SceneState.empty()

    private var textureId = 0
    private var frameTime = 0f
    private var lastNanos = 0L

    // ------------------------------------------------------------------ GL setup

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.03f, 0.06f, 0.03f, 1f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        batch.compile()

        val bitmap = app.atlasBitmap()
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        textureId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        lastNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        camera.setViewport(width, height)
    }

    // ------------------------------------------------------------------ frame

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        frameTime += ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastNanos = now

        val s = scene
        val clear = s.clearColor
        GLES20.glClearColor(((clear shr 16) and 255) / 255f, ((clear shr 8) and 255) / 255f, (clear and 255) / 255f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)

        camera.centerX = 4.0f + s.shakeX
        camera.centerY = 4.0f + s.shakeY

        val halfW = camera.halfW
        val halfH = camera.halfH
        // column-major orthographic projection, y-axis flipped for top-down board space
        val proj = floatArrayOf(
            1f / halfW, 0f, 0f, 0f,
            0f, -1f / halfH, 0f, 0f,
            0f, 0f, 1f, 0f,
            -camera.centerX / halfW, camera.centerY / halfH, 0f, 1f,
        )

        batch.begin(proj)
        drawBackground(halfW, halfH)
        drawFrame(s.tintFrame)
        drawSquares(s)
        drawHighlights(s)
        drawBoardPieces(s)
        drawAnimatedSprites(s.sprites)
        batch.end()
    }

    // ------------------------------------------------------------------ layers

    private fun region(name: String) = atlas.region(name)

    private fun drawSprite(
        name: String, cx: Float, cy: Float, w: Float, h: Float,
        rotation: Float = 0f, alpha: Float = 1f,
        r: Float = 1f, g: Float = 1f, b: Float = 1f,
        flipX: Boolean = false,
    ) {
        if (alpha <= 0.01f) return
        val reg = region(name)
        batch.drawSprite(cx, cy, w, h, reg.u0, reg.v0, reg.u1, reg.v1, rotation, flipX, r, g, b, alpha)
    }

    private fun drawBackground(halfW: Float, halfH: Float) {
        val x0 = (camera.centerX - halfW - 1f)
        val x1 = (camera.centerX + halfW + 1f)
        val y0 = (camera.centerY - halfH - 1f)
        val y1 = (camera.centerY + halfH + 1f)
        val reg = region("bg_brick")
        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                // deep dungeon brick, dimmed so the board pops
                batch.drawSprite(x + 0.5f, y + 0.5f, 1.02f, 1.02f, reg.u0, reg.v0, reg.u1, reg.v1, 0f, false, 0.38f, 0.34f, 0.36f, 1f)
                x += 1f
            }
            y += 1f
        }
    }

    private fun drawFrame(tint: FloatArray) {
        // 4 edge strips + 4 corners around the 8x8 board, ~0.8u wide
        val fw = 0.8f
        val reg = region("board_frame")
        val lo = -fw / 2f - 0.4f
        val hi = 8f + fw / 2f + 0.4f
        // edges (stretched 1-tile)
        batch.drawSprite(4f, lo, 8f + 2 * fw + 1.6f, fw, reg.u0, reg.v0, reg.u1, reg.v1, 0f, false, tint[0], tint[1], tint[2], 1f)
        batch.drawSprite(4f, hi, 8f + 2 * fw + 1.6f, fw, reg.u0, reg.v0, reg.u1, reg.v1, 0f, false, tint[0], tint[1], tint[2], 1f)
        batch.drawSprite(lo, 4f, fw, 8f, reg.u0, reg.v0, reg.u1, reg.v1, 0f, false, tint[0], tint[1], tint[2], 1f)
        batch.drawSprite(hi, 4f, fw, 8f, reg.u0, reg.v0, reg.u1, reg.v1, 0f, false, tint[0], tint[1], tint[2], 1f)
        // corners
        val cr = fw + 0.8f
        batch.drawSprite(lo, lo, cr, cr, reg.u0, reg.v0, reg.u1, reg.v1, 0f, false, tint[0] * 0.85f, tint[1] * 0.85f, tint[2] * 0.85f, 1f)
        batch.drawSprite(hi, lo, cr, cr, reg.u0, reg.v0, reg.u1, reg.v1, 90f, false, tint[0] * 0.85f, tint[1] * 0.85f, tint[2] * 0.85f, 1f)
        batch.drawSprite(hi, hi, cr, cr, reg.u0, reg.v0, reg.u1, reg.v1, 180f, false, tint[0] * 0.85f, tint[1] * 0.85f, tint[2] * 0.85f, 1f)
        batch.drawSprite(lo, hi, cr, cr, reg.u0, reg.v0, reg.u1, reg.v1, 270f, false, tint[0] * 0.85f, tint[1] * 0.85f, tint[2] * 0.85f, 1f)
    }

    private fun drawSquares(s: SceneState) {
        val light = region("board_light")
        val dark = region("board_dark")
        for (rank in 0 until 8) {
            for (file in 0 until 8) {
                val isLight = (file + rank) % 2 != 0
                val reg = if (isLight) light else dark
                val t = if (isLight) s.tintLight else s.tintDark
                val cy = 7 - rank + 0.5f
                batch.drawSprite(file + 0.5f, cy, 1.001f, 1.001f, reg.u0, reg.v0, reg.u1, reg.v1, 0f, false, t[0], t[1], t[2], 1f)
            }
        }
    }

    private fun drawHighlights(s: SceneState) {
        val pulse = 0.62f + 0.30f * sin((s.timeSeconds * 3.6f).coerceIn(0f, 40f))
        val strong = 0.72f + 0.28f * sin(s.timeSeconds * 6.4f)

        if (s.lastFrom >= 0) drawHighlight("hl_last_move", s.lastFrom, 1f)
        if (s.lastTo >= 0) drawHighlight("hl_last_move", s.lastTo, 1f)
        if (s.selected >= 0) drawHighlight("hl_selected", s.selected, pulse)
        for ((target, isCapture) in s.targets) {
            drawHighlight(if (isCapture) "hl_legal_capture" else "hl_legal_move", target, pulse)
        }
        if (s.checkSquare >= 0) drawHighlight("hl_check", s.checkSquare, strong)
    }

    private fun drawHighlight(name: String, squareIndex: Int, alpha: Float) {
        val file = squareIndex and 7
        val rank = squareIndex ushr 3
        val cy = 7 - rank + 0.5f
        drawSprite(name, file + 0.5f, cy, 1.0f, 1.0f, 0f, alpha.coerceIn(0f, 1f))
    }

    private fun drawBoardPieces(s: SceneState) {
        for (index in 0 until 64) {
            if (index in s.hidden) continue
            val piece = s.board[index] ?: continue
            val file = index and 7
            val rank = index ushr 3
            val cy = 7 - rank + 0.5f
            drawShadow(file + 0.5f, cy, 1f, 0f)
            drawPiece(piece, file + 0.5f, cy, 1f, 1f, 0f, 1f, 0f)
        }
    }

    private fun drawShadow(cx: Float, groundY: Float, groundScale: Float, height: Float) {
        val shadowScale = groundScale * (1f + height * 0.32f)
        val alpha = (0.5f * (1f - (height / 3.2f).coerceIn(0f, 0.85f))).coerceIn(0f, 0.5f)
        if (alpha <= 0.02f) return
        drawSprite("piece_shadow", cx, groundY + 0.34f, 0.78f * shadowScale, 0.3f * shadowScale, 0f, alpha)
    }

    private fun drawPiece(piece: Piece, cx: Float, cy: Float, scaleX: Float, scaleY: Float, rotation: Float, alpha: Float, height: Float) {
        val lift = height * 0.55f
        val hover = 1f + height * 0.17f
        val w = 0.9f * scaleX * hover
        val h = 0.9f * scaleY * hover
        drawSprite(pieceSprite(piece), cx, cy - lift, w, h, rotation, alpha, 1f, 1f, 1f, false)
    }

    private fun pieceSprite(piece: Piece): String {
        val color = if (piece.color.isWhite()) "white" else "black"
        val type = pieceTypeName(piece.type)
        return "piece_${color}_${type}"
    }

    private fun pieceTypeName(type: PieceType): String = when (type) {
        PieceType.PAWN -> "pawn"
        PieceType.KNIGHT -> "knight"
        PieceType.BISHOP -> "bishop"
        PieceType.ROOK -> "rook"
        PieceType.QUEEN -> "queen"
        PieceType.KING -> "king"
    }

    private fun drawAnimatedSprites(sprites: List<SpriteDrawCall>) {
        // shadows first so every airborne sprite hovers above its shadow
        for (call in sprites) {
            if (call.shadow && call.height > 0.02f) {
                drawShadow(call.x, call.y, (call.w + call.h) * 0.5f / 0.9f, call.height)
            }
        }
        for (call in sprites) {
            val lift = call.height * 0.55f
            val hover = 1f + call.height * 0.17f
            drawSprite(
                call.sprite, call.x, call.y - lift, call.w * hover, call.h * hover,
                call.rotation, call.alpha, call.r, call.g, call.b, call.flipX,
            )
        }
    }
}
