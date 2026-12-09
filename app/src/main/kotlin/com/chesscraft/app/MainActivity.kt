package com.chesscraft.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.content.ClipData
import android.content.ClipboardManager
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.chesscraft.app.ui.BotSetupScreen
import com.chesscraft.app.ui.GameScreen
import com.chesscraft.app.ui.MenuScreen
import com.chesscraft.app.ui.SettingsScreen
import com.chesscraft.core.ai.BotDifficulty
import com.chesscraft.core.chess.Color
import com.chesscraft.core.chess.PieceType

/**
 * Single-activity host for every ChessCraft screen. Screens are plain Views swapped
 * inside one FrameLayout; the game screen owns a GL board and its controller.
 */
class MainActivity : Activity() {

    private lateinit var container: FrameLayout
    private lateinit var saveManager: SaveManager
    private var gameController: GameController? = null
    private var gameScreen: GameScreen? = null
    private var lastMode: SaveManager.Mode = SaveManager.Mode.FRIEND
    private var lastPlayerColor: Color = Color.WHITE
    private var lastDifficulty: BotDifficulty = BotDifficulty.CASUAL
    private var isShowingGame = false

    private val app get() = applicationContext as ChessCraftApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        saveManager = SaveManager(this)
        container = FrameLayout(this).apply { setBackgroundColor(0xFF0D140D.toInt()) }
        setContentView(container)
        maybeShowCrashReport()
        if (savedInstanceState != null) {
            // State is persisted through the autosave; relaunch the match if one was in progress.
            val saved = saveManager.load()
            if (saved != null) {
                continueSavedGame()
                return
            }
        }
        showMenu()
    }

    // -------------------------------------------------------------- diagnostics

    /** If a fatal or recovered crash was recorded in a previous session, show it and offer to clear it. */
    private fun maybeShowCrashReport() {
        val report = CrashReporter.readLastCrash(this) ?: return
        val excerpt = if (report.length > 2600) report.take(2600) + "\n\n… (truncated; full report in chesscraft_crash.log)" else report
        val recovered = report.contains("RECOVERED")
        AlertDialog.Builder(this)
            .setTitle(if (recovered) "ChessCraft recovered from a problem" else "ChessCraft stopped unexpectedly")
            .setMessage(excerpt)
            .setPositiveButton("COPY REPORT") { _, _ ->
                try {
                    val clip = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                    clip.setPrimaryClip(ClipData.newPlainText("chesscraft-crash", report))
                } catch (_: Exception) { /* clipboard unavailable */ }
                CrashReporter.clear(this)
            }
            .setNegativeButton("CLEAR") { _, _ -> CrashReporter.clear(this) }
            .setCancelable(false)
            .show()
    }

    // -------------------------------------------------------------- helpers

    fun settings() = app.settings
    fun audio() = app.audioManager
    fun playClick() = app.audioManager.playSfx("ui_click")

    /** Promotion modal callback (forwarded to the live match controller). */
    fun onPromotionChosen(type: PieceType) = gameController?.onPromotionChosen(type) ?: Unit

    private fun swapTo(view: View) {
        gameController?.detach()
        gameController = null
        gameScreen = null
        isShowingGame = false
        container.removeAllViews()
        container.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    // -------------------------------------------------------------- screens

    fun showMenu() {
        swapTo(MenuScreen(this, saveManager.hasSave()))
    }

    fun showBotSetup() = swapTo(BotSetupScreen(this))

    fun showSettings() = swapTo(SettingsScreen(this))

    fun exitApp() {
        AlertDialog.Builder(this)
            .setTitle("Exit ChessCraft?")
            .setMessage("The match in progress is saved and can be resumed from the menu.")
            .setPositiveButton("EXIT") { _, _ -> finishAffinity() }
            .setNegativeButton("STAY", null)
            .show()
    }

    fun continueSavedGame() {
        val saved = saveManager.load()
        if (saved == null) {
            showMenu()
            return
        }
        lastMode = saved.mode
        lastPlayerColor = saved.playerColor
        lastDifficulty = saved.botDifficulty
        launchGame(saved.mode, saved.playerColor, saved.botDifficulty, saved)
    }

    fun startBotGame(color: Color, difficulty: BotDifficulty) {
        saveManager.clear()
        lastMode = SaveManager.Mode.BOT
        lastPlayerColor = color
        lastDifficulty = difficulty
        launchGame(SaveManager.Mode.BOT, color, difficulty, null)
    }

    fun startFriendGame() {
        saveManager.clear()
        lastMode = SaveManager.Mode.FRIEND
        lastPlayerColor = Color.WHITE
        lastDifficulty = BotDifficulty.CASUAL
        launchGame(SaveManager.Mode.FRIEND, Color.WHITE, BotDifficulty.CASUAL, null)
    }

    private fun launchGame(
        mode: SaveManager.Mode,
        playerColor: Color,
        difficulty: BotDifficulty,
        saved: SaveManager.SavedGame?,
    ) {
        val screen = GameScreen(
            this,
            mode,
            onRematch = {
                saveManager.clear()
                launchGame(lastMode, lastPlayerColor, lastDifficulty, null)
            },
            onExitToMenu = { confirmLeaveGame() },
        )
        swapTo(screen) // detaches any previous controller
        isShowingGame = true
        gameScreen = screen
        val controller = GameController(this, screen, mode, playerColor, difficulty)
        gameController = controller
        controller.start(saved)
    }

    // -------------------------------------------------------------- in-game actions

    fun resignGame() {
        val controller = gameController ?: return
        AlertDialog.Builder(this)
            .setTitle("Resign?")
            .setMessage(if (lastMode == SaveManager.Mode.BOT) "You will forfeit this match." else "The side to move concedes the match.")
            .setPositiveButton("RESIGN") { _, _ -> controller.resignHuman() }
            .setNegativeButton("KEEP PLAYING", null)
            .show()
    }

    fun restartGame() {
        AlertDialog.Builder(this)
            .setTitle("Restart match?")
            .setMessage("The current position will be abandoned and the board reset.")
            .setPositiveButton("RESTART") { _, _ ->
                saveManager.clear()
                gameController?.restartMatch()
            }
            .setNegativeButton("KEEP PLAYING", null)
            .show()
    }

    fun exitToMenu() = confirmLeaveGame()

    private fun confirmLeaveGame() {
        AlertDialog.Builder(this)
            .setTitle("Back to menu?")
            .setMessage("Your progress is saved. You can continue the match from the main menu.")
            .setPositiveButton("SAVE & EXIT") { _, _ -> showMenu() }
            .setNegativeButton("KEEP PLAYING", null)
            .show()
    }

    override fun onBackPressed() {
        when {
            isShowingGame -> confirmLeaveGame()
            container.childCount != 0 && !isMenuShowing() -> showMenu()
            else -> exitApp()
        }
    }

    private fun isMenuShowing(): Boolean = container.getChildAt(0) is MenuScreen

    override fun onPause() {
        super.onPause()
        app.audioManager.pauseMusic()
    }

    override fun onResume() {
        super.onResume()
        app.audioManager.resumeMusic()
    }
}
