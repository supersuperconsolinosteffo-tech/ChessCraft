package com.chesscraft.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.chesscraft.core.chess.Color as PieceColor
import com.chesscraft.core.chess.PieceType

/**
 * Promotion picker: dimmed scrim + panel with the four promotion choices,
 * drawn from the promoting side's sprite set. Tap a piece to crown it.
 */
class PromotionOverlay(
    context: Context,
    private val onPick: (PieceType) -> Unit,
) : FrameLayout(context) {

    private val app = context.chessCraftApp
    private var color: PieceColor = PieceColor.WHITE
    private val choiceButtons = ArrayList<PromotionChoiceView>()

    init {
        setBackgroundColor(0xCC050505.toInt()) // dim scrim
        isClickable = true // swallow board taps while the modal is open

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val bg = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF23251F.toInt())
                setStroke(dp(3), CraftColors.GOLD)
                cornerRadius = dp(8).toFloat()
            }
            background = bg
            setPadding(dp(18), dp(14), dp(18), dp(18))
        }
        val title = CraftType.create(context, 16f, CraftColors.GOLD)
        title.text = "PROMOTE PAWN"
        title.gravity = Gravity.CENTER
        panel.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val subtitle = CraftType.create(context, 10f, 0xFFB9B3A4.toInt(), bold = false)
        subtitle.text = "Choose its new form"
        subtitle.gravity = Gravity.CENTER
        panel.addView(subtitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(2), 0, dp(12)) })

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (type in listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)) {
            val choice = PromotionChoiceView(context, type) { pick(type) }
            choiceButtons.add(choice)
            row.addView(choice, LinearLayout.LayoutParams(dp(76), dp(88)).apply { setMargins(dp(6), 0, dp(6), 0) })
        }
        panel.addView(row)
        addView(panel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    fun show(color: PieceColor) {
        this.color = color
        choiceButtons.forEach { it.setColor(color) }
        visibility = View.VISIBLE
        alpha = 0f
        animate().alpha(1f).setDuration(140).start()
    }

    fun hide() {
        visibility = View.GONE
    }

    private fun pick(type: PieceType) {
        hide()
        onPick(type)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private inner class PromotionChoiceView(
        context: Context,
        private val type: PieceType,
        onClick: () -> Unit,
    ) : View(context) {

        private var pieceColor: PieceColor = PieceColor.WHITE
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        init {
            isClickable = true
            contentDescription = type.name
            setOnClickListener { onClick() }
        }

        fun setColor(color: PieceColor) {
            pieceColor = color
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val bg = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF2E3A2E.toInt())
                setStroke(dp(2), CraftColors.EMERALD)
                cornerRadius = dp(6).toFloat()
            }
            bg.setBounds(0, 0, width, height)
            bg.draw(canvas)
            val side = h * 0.62f
            val sprite = "piece_${if (pieceColor == PieceColor.WHITE) "white" else "black"}_${type.name.lowercase()}"
            SpriteDraw.drawRegion(canvas, app, sprite, w / 2f, h * 0.40f, side, side)
            labelPaint.color = CraftColors.CREAM
            labelPaint.textSize = h * 0.11f
            canvas.drawText(type.name.lowercase().replaceFirstChar { it.uppercase() }, w / 2f, h * 0.88f, labelPaint)
        }

        private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    }
}
