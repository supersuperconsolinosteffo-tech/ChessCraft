package com.chesscraft.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * End-of-game overlay: victory/defeat/draw banner artwork, headline, match stats,
 * and the two ways forward (rematch or main menu).
 */
class ResultOverlay(
    context: Context,
    private val onRematch: () -> Unit,
    private val onMenu: () -> Unit,
) : FrameLayout(context) {

    private val app = context.chessCraftApp
    private val banner = BannerView(context)
    private val headline: TextView
    private val detail: TextView
    private val stats: TextView

    init {
        setBackgroundColor(0xB0000000.toInt())
        isClickable = true

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val bg = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xF01A1C22.toInt())
                setStroke(dp(3), CraftColors.GOLD)
                cornerRadius = dp(10).toFloat()
            }
            background = bg
            setPadding(dp(26), dp(18), dp(26), dp(20))
        }

        banner.layoutParams = LinearLayout.LayoutParams(dp(340), dp(104))
        panel.addView(banner)

        headline = CraftType.create(context, 15f, CraftColors.CREAM)
        headline.gravity = Gravity.CENTER
        panel.addView(headline, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(10), 0, 0) })

        detail = CraftType.create(context, 11f, 0xFFB9B3A4.toInt(), bold = false)
        detail.gravity = Gravity.CENTER
        panel.addView(detail, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(4), 0, 0) })

        stats = CraftType.create(context, 10f, 0xFF8A948A.toInt(), bold = false)
        stats.gravity = Gravity.CENTER
        panel.addView(stats, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(8), 0, dp(14)) })

        val buttonRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val rematch = SpriteButton(context, "REMATCH", SpriteButton.Panel.EMERALD, 0xFF0E3B22.toInt()) { onRematch() }
        buttonRow.addView(rematch, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginEnd = dp(8) })
        val menu = SpriteButton(context, "MAIN MENU", SpriteButton.Panel.STONE, 0xFF202020.toInt()) { onMenu() }
        buttonRow.addView(menu, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginStart = dp(8) })
        panel.addView(buttonRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        addView(panel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    enum class Artwork { VICTORY, DEFEAT, DRAW }

    fun show(artwork: Artwork, headlineText: String, subtitle: String, statsText: String) {
        banner.setArtwork(artwork)
        headline.text = headlineText
        detail.text = subtitle
        stats.text = statsText
        visibility = View.VISIBLE
        alpha = 0f
        scaleX = 0.82f
        scaleY = 0.82f
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(280).start()
    }

    fun hide() {
        visibility = View.GONE
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private inner class BannerView(context: Context) : View(context) {
        private var artwork: Artwork = Artwork.DRAW
        fun setArtwork(value: Artwork) {
            artwork = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val region = when (artwork) {
                Artwork.VICTORY -> "banner_victory"
                Artwork.DEFEAT -> "banner_defeat"
                Artwork.DRAW -> "banner_draw"
            }
            SpriteDraw.drawRegion(canvas, app, region, width / 2f, height / 2f, width.toFloat(), height.toFloat())
        }
    }
}
