package com.chesscraft.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** Design tokens shared by every Canvas/View screen. */
object CraftColors {
    const val CREAM = 0xFFF2E9D8.toInt()
    const val GOLD = 0xFFF6C860.toInt()
    const val GOLD_DIM = 0xFFC7A24B.toInt()
    const val EMERALD = 0xFF43B581.toInt()
    const val CRIMSON = 0xFFE5484D.toInt()
    const val STONE = 0xFF8A8A8A.toInt()
    const val PANEL = 0xFF1D1F24.toInt()
    const val PANEL_LIGHT = 0xFF2B2D33.toInt()
    const val SHADOW = 0xCC000000.toInt()
}

object CraftType {
    fun create(context: Context, sizeSp: Float, color: Int = CraftColors.CREAM, bold: Boolean = true): TextView =
        TextView(context).apply {
            setTextColor(color)
            textSize = sizeSp
            typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
            includeFontPadding = false
        }
}

/** Section header: small gold caps with a stone divider line. */
class SectionHeader(context: Context, text: String) : LinearLayout(context) {
    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val label = CraftType.create(context, 13f, CraftColors.GOLD)
        label.text = text.uppercase()
        addView(label)
        val line = View(context).apply { setBackgroundColor(0xFF3A3A3A.toInt()) }
        addView(line, LayoutParams(0, 2, 1f).apply { setMargins(dp(16), 0, 0, 0) })
        setPadding(0, dp(10), 0, dp(4))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}

/** Pixel-art style toggle switch with a text label; whole row is clickable. */
class PixelToggle(context: Context, label: String, initial: Boolean, onChange: (Boolean) -> Unit) : LinearLayout(context) {

    private var checked = initial
    private val onChangeCb = onChange
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF5F5F5.toInt() }
    private val track: TrackView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        setPadding(dp(4), dp(6), dp(4), dp(6))
        val text = CraftType.create(context, 15f, CraftColors.CREAM, bold = false)
        text.text = label
        addView(text, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        track = TrackView(context)
        addView(track, LayoutParams(dp(56), dp(30)))
        setOnClickListener {
            checked = !checked
            track.invalidate()
            onChangeCb(checked)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private inner class TrackView(context: Context) : View(context) {
        init { isClickable = false }
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val r = h / 2f
            // track
            trackPaint.color = if (checked) CraftColors.EMERALD else 0xFF4A4D55.toInt()
            canvas.drawRoundRect(RectF(0f, 0f, w, h), r, r, trackPaint)
            // chunky border
            trackPaint.color = if (checked) 0xFF2E8B57.toInt() else 0xFF2E3036.toInt()
            trackPaint.style = Paint.Style.STROKE
            trackPaint.strokeWidth = 3f
            canvas.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r - 1f, r - 1f, trackPaint)
            trackPaint.style = Paint.Style.FILL
            // square knob (pixel style)
            val knob = h * 0.62f
            val cx = if (checked) w - h * 0.34f else h * 0.34f
            canvas.drawRect(cx - knob / 2f, h / 2f - knob / 2f, cx + knob / 2f, h / 2f + knob / 2f, knobPaint)
        }
    }
}

/** Labeled volume row: label, slider, percentage readout. */
class VolumeSliderRow(
    context: Context,
    private val label: String,
    initial: Float,
    onChange: (Float) -> Unit,
) : LinearLayout(context) {

    private val valueText: TextView
    private val onChangeCb = onChange

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(2), dp(4), dp(2))

        val name = CraftType.create(context, 14f, CraftColors.CREAM, bold = false)
        name.text = label
        addView(name, LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT))

        val seek = SeekBar(context).apply {
            max = 20
            progress = (initial * 20f).toInt()
            progressDrawable = progressDrawable(CraftColors.EMERALD)
            thumb = thumbDrawable()
        }
        valueText = CraftType.create(context, 13f, CraftColors.GOLD)
        valueText.text = percent(initial)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = progress / 20f
                valueText.text = percent(v)
                onChangeCb(v)
            }
            override fun onStartTrackingTouch(s: SeekBar?) = Unit
            override fun onStopTrackingTouch(s: SeekBar?) = Unit
        })
        addView(seek, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(valueText, LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
    }

    private fun percent(v: Float) = "${(v * 100).toInt()}%"
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun progressDrawable(fill: Int): android.graphics.drawable.LayerDrawable {
        val track = android.graphics.drawable.GradientDrawable().apply {
            setColor(0xFF3A3D45.toInt())
            cornerRadius = dp(2).toFloat()
        }
        val progress = android.graphics.drawable.GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(2).toFloat()
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(track, progress)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
            setLayerInset(1, 0, dp(6), 0, dp(6))
        }
    }

    private fun thumbDrawable(): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(CraftColors.GOLD)
            setStroke(dp(2), 0xFF7A5B1E.toInt())
            cornerRadius = dp(2).toFloat()
            setSize(dp(18), dp(18))
        }
}

/** One selectable difficulty row with title + description. */
class DifficultyRow(
    context: Context,
    title: String,
    description: String,
    selected: Boolean,
    onSelect: () -> Unit,
) : LinearLayout(context) {

    private var selectedRow = selected

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        setPadding(dp(12), dp(10), dp(12), dp(10))
        minimumHeight = dp(56)
        val radio = RadioDot(context, selected)
        addView(radio, LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(12) })
        val column = LinearLayout(context).apply { orientation = VERTICAL }
        column.addView(CraftType.create(context, 15f, if (selected) CraftColors.GOLD else CraftColors.CREAM).apply { text = title })
        column.addView(CraftType.create(context, 11f, 0xFFB9B3A4.toInt(), bold = false).apply { text = description })
        addView(column, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        setOnClickListener { onSelect() }
        background = makeBackground(selected)
    }

    fun setChecked(value: Boolean) {
        selectedRow = value
        background = makeBackground(value)
        (getChildAt(0) as RadioDot).setDotSelected(value)
        val col = getChildAt(1) as LinearLayout
        (col.getChildAt(0) as TextView).setTextColor(if (value) CraftColors.GOLD else CraftColors.CREAM)
        invalidate()
    }

    private fun makeBackground(selected: Boolean): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(if (selected) 0xFF2E3A2E.toInt() else 0xFF232529.toInt())
            cornerRadius = dp(4).toFloat()
            setStroke(dp(2), if (selected) CraftColors.EMERALD else 0xFF34363C.toInt())
        }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private class RadioDot(context: Context, selected: Boolean) : View(context) {
        private var isSelected = selected
        private val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2E9D8.toInt() }
        private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CraftColors.EMERALD }
        init { setWillNotDraw(false) }
        fun setDotSelected(value: Boolean) { isSelected = value; invalidate() }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width / 2f - 1f
            canvas.drawCircle(cx, cy, r, outer)
            canvas.drawCircle(cx, cy, r - 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF232529.toInt() })
            if (isSelected) canvas.drawCircle(cx, cy, r - 8f, inner)
        }
    }
}
