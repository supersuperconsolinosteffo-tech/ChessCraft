package com.chesscraft.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.chesscraft.app.MainActivity
import com.chesscraft.app.SaveManager
import com.chesscraft.app.render.BoardGLSurfaceView
import com.chesscraft.core.chess.Color as PieceColor
import com.chesscraft.core.chess.GameResult
import com.chesscraft.core.chess.Piece

/**
 * In-game screen: BLACK panel on top, WHITE panel at the bottom, square board between,
 * move history strip, and full-screen overlays for promotion / results / check flash.
 */
class GameScreen(
    context: Context,
    val mode: SaveManager.Mode,
    private val onRematch: () -> Unit,
    private val onExitToMenu: () -> Unit,
) : FrameLayout(context) {

    val boardView = BoardGLSurfaceView(context)
    private val topPanel: PlayerPanel
    private val bottomPanel: PlayerPanel
    private val historyText: TextView
    private val historyScroll: HorizontalScrollView
    private val turnChip: TextView
    val promotionOverlay: PromotionOverlay
    val resultOverlay: ResultOverlay
    private val checkBanner: TextView
    private val coordinateOverlay = CoordinateOverlay(context)

    init {
        setBackgroundColor(0xFF0D140D.toInt())

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val activity = context as MainActivity
        topPanel = PlayerPanel(context, PieceColor.BLACK)
        bottomPanel = PlayerPanel(context, PieceColor.WHITE)
        column.addView(topPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(84)))

        // board square wrapper
        val squareWrap = SquareFrame(context)
        squareWrap.addView(boardView, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        squareWrap.addView(coordinateOverlay, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        column.addView(squareWrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // history strip
        val strip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF14161A.toInt())
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        turnChip = CraftType.create(context, 10f, 0xFF20301F.toInt())
        turnChip.text = "WHITE TO MOVE"
        turnChip.gravity = Gravity.CENTER
        turnChip.setBackgroundColor(CraftColors.GOLD)
        turnChip.setPadding(dp(8), dp(4), dp(8), dp(4))
        strip.addView(turnChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        historyScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        historyText = CraftType.create(context, 12f, CraftColors.CREAM, bold = false).apply {
            setPadding(dp(12), dp(2), dp(12), dp(2))
            text = "  …"
        }
        historyScroll.addView(historyText, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        strip.addView(historyScroll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(strip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)))

        // bottom panel: player info + action buttons
        val bottom = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(0xFF1B1E14.toInt()) }
        bottom.addView(bottomPanel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        actions.setPadding(dp(6), dp(8), dp(10), dp(8))
        val resign = SpriteButton(context, "RESIGN", SpriteButton.Panel.CRIMSON, 0xFFFFF2F2.toInt()) { activity.resignGame() }
        val restart = SpriteButton(context, "RESTART", SpriteButton.Panel.STONE, 0xFF202020.toInt()) { activity.restartGame() }
        val menu = SpriteButton(context, "MENU", SpriteButton.Panel.STONE, 0xFF202020.toInt()) { activity.exitToMenu() }
        actions.addView(resign, LinearLayout.LayoutParams(dp(92), LinearLayout.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(6) })
        actions.addView(restart, LinearLayout.LayoutParams(dp(92), LinearLayout.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(6) })
        actions.addView(menu, LinearLayout.LayoutParams(dp(76), LinearLayout.LayoutParams.MATCH_PARENT))
        bottom.addView(actions, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        column.addView(bottom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(96)))

        checkBanner = TextView(context).apply {
            text = "CHECK!"
            setTextColor(Color.WHITE)
            textSize = 34f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(34), dp(8), dp(34), dp(8))
            visibility = View.GONE
            isClickable = false
            background = GradientDrawable().apply {
                setColor(0xE0B3202A.toInt())
                cornerRadius = dp(6).toFloat()
                setStroke(dp(3), CraftColors.GOLD)
            }
        }
        val bannerParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        bannerParams.topMargin = dp(110)
        addView(checkBanner, bannerParams)

        promotionOverlay = PromotionOverlay(context) { pieceType -> activity.onPromotionChosen(pieceType) }
        promotionOverlay.visibility = View.GONE
        addView(promotionOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        resultOverlay = ResultOverlay(context, onRematch) { onExitToMenu() }
        resultOverlay.visibility = View.GONE
        addView(resultOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    // ---------------------------------------------------------------- HUD API

    fun setTopPlayer(name: String, subtitle: String) = topPanel.setPlayer(name, subtitle)
    fun setBottomPlayer(name: String, subtitle: String) = bottomPanel.setPlayer(name, subtitle)
    fun setTopCaptured(pieces: List<Piece>) = topPanel.setCaptured(pieces)
    fun setBottomCaptured(pieces: List<Piece>) = bottomPanel.setCaptured(pieces)
    fun setTopActive(active: Boolean) = topPanel.setActive(active)
    fun setBottomActive(active: Boolean) = bottomPanel.setActive(active)
    fun setTurnChip(text: String, gold: Boolean) {
        turnChip.text = text
        turnChip.setBackgroundColor(if (gold) CraftColors.GOLD else 0xFFB9B3A4.toInt())
    }

    fun setHistory(sans: List<String>) {
        val pairs = StringBuilder()
        var i = 0
        while (i < sans.size) {
            val moveNo = i / 2 + 1
            pairs.append(' ').append(moveNo).append('.').append(' ').append(sans[i])
            if (i + 1 < sans.size) pairs.append(' ').append(sans[i + 1])
            i += 2
        }
        historyText.text = pairs.toString().trim()
        historyScroll.post { historyScroll.fullScroll(View.FOCUS_RIGHT) }
    }

    fun flashCheck() {
        checkBanner.visibility = View.VISIBLE
        checkBanner.alpha = 1f
        checkBanner.translationY = 0f
        checkBanner.animate()
            .alpha(0f)
            .translationY(-dp(30).toFloat())
            .setStartDelay(900)
            .setDuration(500)
            .withEndAction { checkBanner.visibility = View.GONE }
            .start()
    }

    fun showPromotion(color: PieceColor) = promotionOverlay.show(color)
    fun hidePromotion() = promotionOverlay.hide()

    fun showResult(artwork: ResultOverlay.Artwork, headline: String, subtitle: String, detail: String) =
        resultOverlay.show(artwork, headline, subtitle, detail)

    fun hideResult() = resultOverlay.hide()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- panels

    /** Square aspect-ratio wrapper: board fills min(width, remaining height). */
    private class SquareFrame(context: Context) : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = MeasureSpec.getSize(heightMeasureSpec)
            val square = minOf(w, h)
            val childSpec = MeasureSpec.makeMeasureSpec(square, MeasureSpec.EXACTLY)
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY),
            )
            for (i in 0 until childCount) getChildAt(i).measure(childSpec, childSpec)
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val w = right - left
            val h = bottom - top
            val square = minOf(w, h)
            val offsetX = (w - square) / 2
            val offsetY = (h - square) / 2
            for (i in 0 until childCount) {
                getChildAt(i).layout(offsetX, offsetY, offsetX + square, offsetY + square)
            }
        }
    }

    /** One player's panel: piece avatar, name, status line and captured tray. */
    private class PlayerPanel(context: Context, private val color: PieceColor) : FrameLayout(context) {
        private val nameView: TextView
        private val subtitleView: TextView
        private val tray = CapturedTrayView(context)
        private val avatar = AvatarView(context, color)
        private val panelBackground = GradientDrawable().apply {
            setColor(0xFF20241C.toInt())
            setStroke(2, 0xFF333B2E.toInt())
        }

        init {
            background = panelBackground
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((10 * resources.displayMetrics.density).toInt(), 0, (10 * resources.displayMetrics.density).toInt(), 0)
            }
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            val avatarSize = (52 * resources.displayMetrics.density).toInt()
            row.addView(avatar, LinearLayout.LayoutParams(avatarSize, avatarSize).apply { marginEnd = dp(10) })
            val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            nameView = CraftType.create(context, 14f, CraftColors.CREAM)
            subtitleView = CraftType.create(context, 9f, 0xFF9AA28F.toInt(), bold = false)
            info.addView(nameView)
            info.addView(subtitleView)
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(tray, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)))
        }

        fun setPlayer(name: String, subtitle: String) {
            nameView.text = name
            subtitleView.text = subtitle
        }

        fun setCaptured(pieces: List<Piece>) {
            tray.setPieces(pieces)
        }

        fun setActive(active: Boolean) {
            panelBackground.setStroke(
                if (active) dp(3) else 2,
                if (active) CraftColors.GOLD else 0xFF333B2E.toInt(),
            )
            nameView.setTextColor(if (active) CraftColors.GOLD else CraftColors.CREAM)
            invalidate()
        }

        private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    }

    /** King avatar drawn from the atlas. */
    private class AvatarView(context: Context, color: PieceColor) : View(context) {
        private val app = context.chessCraftApp
        private val sprite = if (color == PieceColor.WHITE) "piece_white_king" else "piece_black_king"
        override fun onDraw(canvas: Canvas) {
            val pad = width * 0.06f
            SpriteDraw.drawRegion(canvas, app, sprite, width / 2f, height / 2f, width - pad, height - pad)
        }
    }

    /** Row of captured piece sprites (opponent's pieces this side has taken). */
    private class CapturedTrayView(context: Context) : View(context) {
        private var pieces: List<Piece> = emptyList()
        private val app = context.chessCraftApp

        init { minimumWidth = dp(10) }

        fun setPieces(value: List<Piece>) {
            // strongest first, like every serious chess HUD
            pieces = value.sortedByDescending { it.materialValue() }
            requestLayout()
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val item = (30 * resources.displayMetrics.density).toInt()
            val wanted = if (pieces.isEmpty()) dp(10) else pieces.size * item + dp(4)
            setMeasuredDimension(
                resolveSize(wanted, widthMeasureSpec),
                resolveSize((44 * resources.displayMetrics.density).toInt(), heightMeasureSpec),
            )
        }

        override fun onDraw(canvas: Canvas) {
            val item = height * 0.72f
            val step = item * 0.62f
            var x = 0f
            for (piece in pieces) {
                val color = if (piece.color == PieceColor.WHITE) "white" else "black"
                val type = piece.type.name.lowercase()
                SpriteDraw.drawRegion(canvas, app, "piece_${color}_${type}", x + item / 2f, height / 2f, item, item)
                x += step
            }
        }

        private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    }

    /** a–h / 1–8 coordinates drawn just inside the board edge squares. */
    private class CoordinateOverlay(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        override fun onDraw(canvas: Canvas) {
            val size = minOf(width, height)
            if (size == 0) return
            val square = size / 8f
            val textSize = square * 0.17f
            paint.textSize = textSize
            for (file in 0 until 8) {
                // bottom row file letters sit on alternating square colors
                val onLight = file % 2 != 0
                paint.color = if (onLight) 0xAA101010.toInt() else 0xAAF2E9D8.toInt()
                canvas.drawText(
                    ('a' + file).toString(),
                    file * square + square * 0.76f,
                    size - square * 0.07f,
                    paint,
                )
            }
            for (rank in 0 until 8) {
                val onLight = rank % 2 != 0
                paint.color = if (onLight) 0xAA101010.toInt() else 0xAAF2E9D8.toInt()
                // left column rank numbers; rank 8 at the top
                canvas.drawText(
                    (8 - rank).toString(),
                    square * 0.06f,
                    rank * square + textSize * 1.05f,
                    paint,
                )
            }
        }
    }
}
