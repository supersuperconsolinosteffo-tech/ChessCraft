package com.chesscraft.app.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.chesscraft.app.MainActivity
import com.chesscraft.app.SettingsManager
import com.chesscraft.core.ai.BotDifficulty

/**
 * All chesscraft options on one scrollable page: audio mix, animation tuning,
 * board theme, hints and the default BOT difficulty.
 */
class SettingsScreen(context: Context) : ScrollView(context) {

    private val activity = context as MainActivity
    private val settings: SettingsManager = activity.settings()

    init {
        setBackgroundColor(0xFF0D140D.toInt())
        isFillViewport = true
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(30))
        }
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // header
        val topRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = SpriteButton(context, "< BACK", SpriteButton.Panel.STONE, 0xFF202020.toInt()) { activity.showMenu() }
        topRow.addView(back, LinearLayout.LayoutParams(dp(150), dp(48)))
        val title = CraftType.create(context, 17f, CraftColors.GOLD)
        title.text = "SETTINGS"
        title.gravity = Gravity.CENTER
        topRow.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(View(context), LinearLayout.LayoutParams(dp(150), dp(1)))
        column.addView(topRow)

        // ---------------- audio
        column.addView(SectionHeader(context, "Audio"))
        column.addView(VolumeSliderRow(context, "Master", settings.masterVolume()) { settings.setMasterVolume(it) })
        column.addView(VolumeSliderRow(context, "Music", settings.musicVolume()) {
            settings.setMusicVolume(it); activity.audio().applyVolumes()
        })
        column.addView(VolumeSliderRow(context, "SFX", settings.sfxVolume()) {
            settings.setSfxVolume(it)
            activity.audio().playSfx("ui_click")
        })
        column.addView(PixelToggle(context, "Mute all sound", settings.masterMuted()) {
            settings.setMasterMuted(it); activity.audio().applyVolumes()
        })
        column.addView(PixelToggle(context, "Mute music only", settings.musicMuted()) {
            settings.setMusicMuted(it); activity.audio().applyVolumes()
        })
        column.addView(PixelToggle(context, "Mute SFX only", settings.sfxMuted()) { settings.setSfxMuted(it) })

        // ---------------- animation
        column.addView(SectionHeader(context, "Animation"))
        column.addView(SegmentSelector(
            context,
            "Playback speed",
            SettingsManager.AnimationSpeed.entries.map { it.label },
            settings.animationSpeed().ordinal,
        ) { index -> settings.setAnimationSpeed(SettingsManager.AnimationSpeed.fromIndex(index)) })
        column.addView(SegmentSelector(
            context,
            "Particle quality",
            SettingsManager.AnimationQuality.entries.map { it.label },
            settings.animationQuality().ordinal,
        ) { index -> settings.setAnimationQuality(SettingsManager.AnimationQuality.fromIndex(index)) })
        column.addView(PixelToggle(context, "Skip move animations", settings.skipAnimations()) { settings.setSkipAnimations(it) })
        column.addView(PixelToggle(context, "Screen shake on heavy hits", settings.screenShakeEnabled()) { settings.setScreenShakeEnabled(it) })
        column.addView(PixelToggle(context, "Particles", settings.particlesEnabled()) { settings.setParticlesEnabled(it) })
        column.addView(PixelToggle(context, "Show legal move hints", settings.moveHints()) { settings.setMoveHints(it) })

        // ---------------- theme
        column.addView(SectionHeader(context, "Board theme"))
        column.addView(SegmentSelector(
            context,
            "World",
            SettingsManager.Theme.entries.map { it.label },
            settings.theme().ordinal,
        ) { index -> settings.setTheme(SettingsManager.Theme.fromIndex(index)) })

        // ---------------- bot
        column.addView(SectionHeader(context, "Default bot difficulty"))
        val difficultyRows = ArrayList<DifficultyRow>()
        for (level in BotDifficulty.entries) {
            val row = DifficultyRow(context, level.displayName, level.description, level == settings.botDifficulty()) {
                settings.setBotDifficulty(level)
                difficultyRows.forEachIndexed { index, r -> r.setChecked(BotDifficulty.entries[index] == level) }
                activity.playClick()
            }
            difficultyRows.add(row)
            column.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(3), 0, dp(3)) })
        }

        // ---------------- reset
        val reset = SpriteButton(context, "RESET TO DEFAULTS", SpriteButton.Panel.CRIMSON, 0xFFFFF2F2.toInt()) {
            settings.resetAll()
            activity.audio().applyVolumes()
            activity.showSettings() // rebuild this page with default values
        }
        column.addView(reset, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)).apply { setMargins(0, dp(18), 0, 0) })
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Label + mutually exclusive segment buttons. */
    private class SegmentSelector(
        context: Context,
        label: String,
        options: List<String>,
        selectedIndex: Int,
        onSelect: (Int) -> Unit,
    ) : LinearLayout(context) {

        private val buttons = ArrayList<TextView>()

        init {
            orientation = VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(6))
            addView(CraftType.create(context, 14f, CraftColors.CREAM, bold = false).apply {
                text = label
                setPadding(0, dp(2), 0, dp(4))
            })
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            options.forEachIndexed { index, option ->
                val button = TextView(context).apply {
                    text = option
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(CraftColors.CREAM)
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    isClickable = true
                    setOnClickListener {
                        setSelectedIndex(index)
                        onSelect(index)
                    }
                }
                buttons.add(button)
                row.addView(button, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
            }
            addView(row)
            setSelectedIndex(selectedIndex)
        }

        private fun setSelectedIndex(index: Int) {
            buttons.forEachIndexed { i, button ->
                val selected = i == index
                button.setTextColor(if (selected) 0xFF20301F.toInt() else CraftColors.CREAM)
                button.background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (selected) CraftColors.GOLD else 0xFF2B2D33.toInt())
                    cornerRadius = dp(3).toFloat()
                    setStroke(dp(2), if (selected) 0xFF7A5B1E.toInt() else 0xFF3A3D45.toInt())
                }
            }
        }

        private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    }
}
