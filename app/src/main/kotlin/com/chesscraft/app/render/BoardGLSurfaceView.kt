package com.chesscraft.app.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ViewConfiguration

/**
 * Board view wired to [ChessRenderer]. Translates touches into board-square taps
 * and notifies the controller. Rendering runs continuously at vsync; all game logic
 * stays on the main thread via [com.chesscraft.app.GameController].
 */
class BoardGLSurfaceView(context: Context) : GLSurfaceView(context) {

    val renderer = ChessRenderer(context)

    /** Called with the tapped square index (rank*8 + file). */
    var onSquareTap: (Int) -> Unit = {}

    private val camera = BoardCamera()
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private val tapSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun publishScene(scene: SceneState) {
        renderer.scene = scene
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        camera.setViewport(w, h)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downTime = System.currentTimeMillis()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (dx * dx + dy * dy <= tapSlop * tapSlop && System.currentTimeMillis() - downTime < 600) {
                    val world = camera.screenToWorld(event.x, event.y)
                    val file = world.first.toInt()
                    val worldRow = world.second.toInt() // 0 at top
                    if (file in 0..7 && worldRow in 0..7) {
                        val rank = 7 - worldRow
                        onSquareTap(rank * 8 + file)
                    }
                }
                return true
            }
        }
        return true
    }
}
