package com.chesscraft.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.chesscraft.app.Atlas
import com.chesscraft.app.ChessCraftApplication

/**
 * Draws a sprite-atlas region on a Canvas with optional rotation/scale/tint/alpha.
 * All Canvas screens (menu, HUD trays, promotion modal) use this one code path so the
 * whole UI shares the same pixel-art pipeline as the GL board.
 */
object SpriteDraw {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = false // crisp pixels
    }
    private val src = Rect()
    private val dst = Rect()

    fun drawRegion(
        canvas: Canvas,
        app: ChessCraftApplication,
        name: String,
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
        rotationDegrees: Float = 0f,
        alpha: Float = 1f,
        tint: Int? = null,
    ) {
        val region = app.atlas.region(name)
        val atlas = app.atlasBitmap()
        src.set(region.x, region.y, region.x + region.w, region.y + region.h)
        val hw = width / 2f
        val hh = height / 2f
        canvas.save()
        canvas.translate(cx, cy)
        if (rotationDegrees != 0f) canvas.rotate(rotationDegrees)
        dst.set((-hw).toInt(), (-hh).toInt(), hw.toInt(), hh.toInt())
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        if (tint != null) {
            paint.colorFilter = android.graphics.PorterDuffColorFilter(tint, android.graphics.PorterDuff.Mode.MULTIPLY)
        } else {
            paint.colorFilter = null
        }
        canvas.drawBitmap(atlas, src, dst, paint)
        canvas.restore()
    }

    fun has(app: ChessCraftApplication, name: String): Boolean = app.atlas.has(name)
}

/** Resolves the shared [Atlas] once per call site. */
val Context.chessCraftApp: ChessCraftApplication
    get() = applicationContext as ChessCraftApplication

/**
 * A chunky Minecraft-style button: stretched atlas panel + centered bold label with
 * drop shadow. Panel variant selects the artwork (stone/emerald/gold/crimson).
 */
@SuppressLint("ViewConstructor")
class SpriteButton(
    context: Context,
    private val label: String,
    private val panel: Panel = Panel.STONE,
    private val textColor: Int = 0xFFF5EFE3.toInt(),
    private val icon: String? = null,
    private val onPress: () -> Unit,
) : View(context) {

    enum class Panel(val region: String) {
        STONE("ui_btn_stone"),
        EMERALD("ui_btn_emerald"),
        GOLD("ui_btn_gold"),
        CRIMSON("ui_btn_crimson"),
    }

    private val app = context.chessCraftApp
    private var pressed = false
    private var enabledState = true

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = false
    }
    private val shadowPaint = Paint(textPaint).apply { color = 0xCC000000.toInt() }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = 640
        val desiredHeight = 120
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val alpha = if (enabledState) 1f else 0.45f
        val pressOffset = if (pressed) h * 0.06f else 0f
        val panelTint = if (pressed) 0xFFBDBDBD.toInt() else 0xFFFFFFFF.toInt()
        SpriteDraw.drawRegion(canvas, app, panel.region, w / 2f, h / 2f + pressOffset, w, h, 0f, alpha, panelTint)
        val textSize = (h * 0.34f).coerceAtMost(w * 0.075f)
        textPaint.textSize = textSize
        shadowPaint.textSize = textSize
        val baselineY = h / 2f + pressOffset + textSize * 0.36f
        canvas.drawText(label, w / 2f + 2f, baselineY + 2f, shadowPaint)
        canvas.drawText(label, w / 2f, baselineY, textPaint)
        if (icon != null && SpriteDraw.has(app, icon)) {
            val iconSize = h * 0.52f
            val metrics = textPaint.measureText(label)
            val iconX = w / 2f - metrics / 2f - iconSize * 0.85f
            val alphaNow = if (enabledState) 1f else 0.45f
            SpriteDraw.drawRegion(canvas, app, icon, iconX, h / 2f + pressOffset, iconSize, iconSize, 0f, alphaNow)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!enabledState) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = true
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val wasPressed = pressed
                pressed = false
                invalidate()
                if (wasPressed && event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()) {
                    (context as? com.chesscraft.app.MainActivity)?.playClick()
                    onPress()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                pressed = false
                invalidate()
                return true
            }
        }
        return true
    }

    override fun setEnabled(enabled: Boolean) {
        enabledState = enabled
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.55f
        invalidate()
    }
}
