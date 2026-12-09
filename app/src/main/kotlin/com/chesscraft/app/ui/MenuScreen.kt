package com.chesscraft.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.chesscraft.app.MainActivity
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated main menu: brick dungeon backdrop with rising ember pixels, the ChessCraft
 * logo, two bobbing combat queens, and the four primary actions.
 */
class MenuScreen(context: Context, hasSave: Boolean) : LinearLayout(context) {

    private val embers = EmberField(46)

    init {
        orientation = VERTICAL
        setBackgroundColor(0xFF0D140D.toInt())

        val background = object : View(context) {
            init { layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.36f) }
            override fun onDraw(canvas: Canvas) {
                drawBrick(canvas, width, height)
                embers.draw(canvas, width, height)
                drawLogo(canvas, width, height)
                postInvalidateOnAnimation()
            }
        }
        addView(background)

        val middle = LinearLayout(context).apply { orientation = VERTICAL }
        addView(middle, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.52f))

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        fun addButton(parent: LinearLayout, button: SpriteButton) {
            parent.addView(button, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply {
                setMargins(dp(28), dp(7), dp(28), dp(7))
            })
        }

        val activity = context as MainActivity
        if (hasSave) {
            addButton(middle, SpriteButton(context, "CONTINUE MATCH", SpriteButton.Panel.GOLD, 0xFF3A2B00.toInt(), icon = "item_ender_pearl") { activity.continueSavedGame() })
        }
        addButton(middle, SpriteButton(context, "PLAY AGAINST BOT", SpriteButton.Panel.EMERALD, 0xFF0E3B22.toInt(), icon = "icon_bot") { activity.showBotSetup() })
        addButton(middle, SpriteButton(context, "PLAY WITH A FRIEND", SpriteButton.Panel.GOLD, 0xFF3A2B00.toInt(), icon = "icon_friends") { activity.startFriendGame() })
        addButton(middle, SpriteButton(context, "SETTINGS", SpriteButton.Panel.STONE, 0xFF202020.toInt(), icon = "icon_settings") { activity.showSettings() })
        addButton(middle, SpriteButton(context, "EXIT", SpriteButton.Panel.CRIMSON, 0xFFFFF2F2.toInt()) { activity.exitApp() })

        val footer = CraftType.create(context, 10f, 0xFF7E8B7E.toInt(), bold = false).apply {
            text = "CHESSCRAFT v1.0  ·  OFFLINE 2D COMBAT CHESS"
            gravity = android.view.Gravity.CENTER
        }
        addView(footer, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.12f))
    }

    private fun drawBrick(canvas: Canvas, w: Int, h: Int) {
        canvas.drawColor(0xFF101A10.toInt())
        val app = context.chessCraftApp
        val atlas = app.atlasBitmap()
        val brick = app.atlas.region("bg_brick")
        val cell = (w / 9f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = false; alpha = 92 }
        val src = Rect(brick.x, brick.y, brick.x + brick.w, brick.y + brick.h)
        var y = 0f
        var row = 0
        while (y < h) {
            var x = if (row % 2 == 0) 0f else -cell / 2f
            while (x < w) {
                canvas.drawBitmap(atlas, src, RectF(x, y, x + cell, y + cell), paint)
                x += cell
            }
            y += cell
            row++
        }
        // soft vignette so the logo pops
        val vignette = android.graphics.RadialGradient(
            w / 2f, h * 0.42f, w * 0.78f,
            intArrayOf(0x00000000, 0x00000000, 0xD0000000.toInt()),
            floatArrayOf(0f, 0.62f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = vignette })
    }

    private fun drawLogo(canvas: Canvas, w: Int, h: Int) {
        val app = context.chessCraftApp
        val t = System.currentTimeMillis() / 1000f
        val logoW = w * 0.88f
        val logoH = logoW * (72f / 256f)
        val logoY = h * 0.34f
        SpriteDraw.drawRegion(canvas, app, "ui_logo", w / 2f, logoY, logoW, logoH)
        // bobbing combat queens flanking the logo
        val bob = sin(t * 2.4f) * h * 0.02f
        val queenW = w * 0.17f
        SpriteDraw.drawRegion(canvas, app, "piece_white_queen", w * 0.13f, h * 0.74f - bob, queenW, queenW)
        SpriteDraw.drawRegion(canvas, app, "piece_black_queen", w * 0.87f, h * 0.74f + bob, queenW, queenW)
        // crossed spear under the queens, like a trophy
        SpriteDraw.drawRegion(canvas, app, "weapon_netherite_spear", w / 2f, h * 0.86f, w * 0.24f, w * 0.24f, rotationDegrees = -38f, alpha = 0.9f)
    }

    /** Rising square embers — the Nether's breath on a calm craft evening. */
    private class EmberField(count: Int) {
        private val paint = Paint()
        private val seeds = List(count) { Random(it * 7919 + 13).nextFloat() }

        fun draw(canvas: Canvas, w: Int, h: Int) {
            val t = System.currentTimeMillis() / 1000f
            for (i in seeds.indices) {
                val seed = seeds[i]
                val speed = 0.05f + (seed * 0.11f)
                val cycle = (t * speed + seed * 7f) % 1f
                val x = ((seed * 997f + sin(t * 0.7f + i) * 0.05f) % 1f) * w
                val y = h - cycle * h * 1.05f
                val size = 4f + seed * 8f
                val fade = sin(cycle * Math.PI.toFloat())
                val hot = seed > 0.55f
                paint.color = if (hot) 0xFFF6C860.toInt() else 0xFFE5484D.toInt()
                paint.alpha = (fade * 200f).toInt()
                canvas.drawRect(x, y, x + size, y + size, paint)
            }
            paint.alpha = 255
        }
    }
}
