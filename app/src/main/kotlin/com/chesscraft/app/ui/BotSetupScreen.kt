package com.chesscraft.app.ui

import android.content.Context
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.FrameLayout
import android.view.View
import android.widget.ScrollView
import android.graphics.Paint
import android.view.ViewGroup
import com.chesscraft.app.MainActivity
import com.chesscraft.core.ai.BotDifficulty
import com.chesscraft.core.chess.Color

/**
 * Pre-game setup for BOT matches: pick your color (White or Black — full animation
 * parity either way) and one of the four strength levels.
 */
class BotSetupScreen(context: Context) : ScrollView(context) {

    private val activity = context as MainActivity
    private var side = Color.WHITE
    private var difficulty: BotDifficulty = activity.settings().botDifficulty()

    private val whiteCard: SideCard
    private val blackCard: SideCard
    private val difficultyRows = ArrayList<DifficultyRow>()
    private val playButton: SpriteButton

    init {
        setBackgroundColor(0xFF0D140D.toInt())
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
        }
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val topRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        val back = SpriteButton(context, "< BACK", SpriteButton.Panel.STONE, 0xFF202020.toInt()) { activity.showMenu() }
        topRow.addView(back, LinearLayout.LayoutParams(dp(150), dp(48)))
        val title = CraftType.create(context, 17f, CraftColors.GOLD)
        title.text = "BOT SETUP"
        title.gravity = android.view.Gravity.CENTER
        topRow.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val spacer = View(context)
        topRow.addView(spacer, LinearLayout.LayoutParams(dp(150), dp(1)))
        column.addView(topRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        column.addView(SectionHeader(context, "Your side"))

        val sideRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        whiteCard = SideCard(context, Color.WHITE, "PLAY AS WHITE", "You move first", true) { pickSide(Color.WHITE) }
        blackCard = SideCard(context, Color.BLACK, "PLAY AS BLACK", "The bot opens", false) { pickSide(Color.BLACK) }
        sideRow.addView(whiteCard, LinearLayout.LayoutParams(0, dp(150), 1f).apply { marginEnd = dp(8) })
        sideRow.addView(blackCard, LinearLayout.LayoutParams(0, dp(150), 1f).apply { marginStart = dp(8) })
        column.addView(sideRow)

        column.addView(SectionHeader(context, "Difficulty"))
        for (level in BotDifficulty.entries) {
            val row = DifficultyRow(context, level.displayName, level.description, level == difficulty) {
                pickDifficulty(level)
            }
            difficultyRows.add(row)
            column.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(3), 0, dp(3)) })
        }

        playButton = SpriteButton(context, "START MATCH", SpriteButton.Panel.EMERALD, 0xFF0E3B22.toInt()) {
            activity.startBotGame(side, difficulty)
        }
        column.addView(playButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(68)).apply { setMargins(0, dp(18), 0, 0) })

        val hint = CraftType.create(context, 11f, 0xFF8A948A.toInt(), bold = false)
        hint.text = "Animation speed, particles, screen shake and more live in Settings."
        hint.gravity = android.view.Gravity.CENTER
        column.addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(10), 0, 0) })
    }

    private fun pickSide(color: Color) {
        side = color
        whiteCard.setPicked(color == Color.WHITE)
        blackCard.setPicked(color == Color.BLACK)
        activity.playClick()
    }

    private fun pickDifficulty(level: BotDifficulty) {
        difficulty = level
        activity.settings().setBotDifficulty(level)
        difficultyRows.forEachIndexed { index, row ->
            row.setChecked(BotDifficulty.entries[index] == level)
        }
        activity.playClick()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Tappable card showing the piece sprite of the selectable side. */
    private class SideCard(
        context: Context,
        private val color: Color,
        private val title: String,
        private val subtitle: String,
        selected: Boolean,
        onSelect: () -> Unit,
    ) : FrameLayout(context) {

        private var isSelected = selected
        private val app = context.chessCraftApp

        init {
            isClickable = true
            setWillNotDraw(false)
            setOnClickListener { onSelect() }
            contentDescription = title
            background = backgroundFor(selected)
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val piece = if (color == Color.WHITE) "piece_white_king" else "piece_black_king"
            val centerX = width / 2f
            val sprite = height * 0.46f
            SpriteDraw.drawRegion(canvas, app, piece, centerX, height * 0.40f, sprite, sprite)
            val titlePaint = PaintHolder.titlePaint
            titlePaint.textSize = height * 0.085f
            titlePaint.color = if (isSelected) CraftColors.GOLD else CraftColors.CREAM
            titlePaint.textAlign = android.graphics.Paint.Align.CENTER
            canvas.drawText(title, centerX, height * 0.76f, titlePaint)
            val subPaint = PaintHolder.subPaint
            subPaint.textSize = height * 0.058f
            subPaint.color = 0xFFB9B3A4.toInt()
            subPaint.textAlign = android.graphics.Paint.Align.CENTER
            canvas.drawText(subtitle, centerX, height * 0.885f, subPaint)
        }

        fun setPicked(value: Boolean) {
            isSelected = value
            background = backgroundFor(value)
            invalidate()
        }

        private fun backgroundFor(selected: Boolean) =
            android.graphics.drawable.GradientDrawable().apply {
                setColor(if (selected) 0xFF2E3A2E.toInt() else 0xFF1F2126.toInt())
                cornerRadius = 10f
                setStroke(4, if (selected) CraftColors.EMERALD else 0xFF34363C.toInt())
            }
    }

    private object PaintHolder {
        val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
        }
        val subPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.NORMAL)
        }
    }
}
