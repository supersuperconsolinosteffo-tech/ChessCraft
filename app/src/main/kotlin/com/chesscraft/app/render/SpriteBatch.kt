package com.chesscraft.app.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Minimal textured-quad batch renderer: every sprite in a frame is appended to one
 * dynamic vertex stream and drawn from the single atlas texture in one call.
 * Vertices: x, y, u, v, r, g, b, a (8 floats). Triangles via a static index buffer.
 */
class SpriteBatch(private val maxSprites: Int = 1024) {

    private val vertexFloats = maxSprites * 4 * 8
    private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(vertexFloats * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val indexBuffer: java.nio.ShortBuffer

    private var program = 0
    private var aPos = 0
    private var aUv = 0
    private var aColor = 0
    private var uMatrix = 0
    private var uTexture = 0

    private var vertexCount = 0
    private var spriteCount = 0

    init {
        val indices = ShortArray(maxSprites * 6)
        var i = 0
        var v = 0
        while (i < indices.size) {
            indices[i] = v.toShort()
            indices[i + 1] = (v + 1).toShort()
            indices[i + 2] = (v + 2).toShort()
            indices[i + 3] = v.toShort()
            indices[i + 4] = (v + 2).toShort()
            indices[i + 5] = (v + 3).toShort()
            i += 6
            v += 4
        }
        indexBuffer = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        indexBuffer.put(indices).position(0)
    }

    fun compile() {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        check(linkStatus[0] == GLES20.GL_TRUE) { "Program link failed: ${GLES20.glGetProgramInfoLog(program)}" }
        aPos = GLES20.glGetAttribLocation(program, "a_pos")
        aUv = GLES20.glGetAttribLocation(program, "a_uv")
        aColor = GLES20.glGetAttribLocation(program, "a_color")
        uMatrix = GLES20.glGetUniformLocation(program, "u_matrix")
        uTexture = GLES20.glGetUniformLocation(program, "u_texture")
    }

    fun begin(matrix: FloatArray) {
        vertexCount = 0
        spriteCount = 0
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(uMatrix, 1, false, matrix, 0)
        GLES20.glUniform1i(uTexture, 0)
    }

    fun drawSprite(
        cx: Float, cy: Float, w: Float, h: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        rotationDegrees: Float, flipX: Boolean,
        r: Float, g: Float, b: Float, a: Float,
    ) {
        if (spriteCount >= maxSprites) return
        val rad = Math.toRadians(rotationDegrees.toDouble())
        val cos = kotlin.math.cos(rad).toFloat()
        val sin = kotlin.math.sin(rad).toFloat()
        val hw = w * 0.5f
        val hh = h * 0.5f
        val left = if (flipX) u1 else u0
        val right = if (flipX) u0 else u1

        // local corners: TL, TR, BR, BL  (uv origin top-left)
        val lx = floatArrayOf(-hw, hw, hw, -hw)
        val ly = floatArrayOf(-hh, -hh, hh, hh)
        val lu = floatArrayOf(left, right, right, left)
        val lv = floatArrayOf(v0, v0, v1, v1)

        for (i in 0 until 4) {
            val rx = lx[i] * cos - ly[i] * sin + cx
            val ry = lx[i] * sin + ly[i] * cos + cy
            vertexBuffer.put(rx); vertexBuffer.put(ry)
            vertexBuffer.put(lu[i]); vertexBuffer.put(lv[i])
            vertexBuffer.put(r); vertexBuffer.put(g); vertexBuffer.put(b); vertexBuffer.put(a)
        }
        vertexCount += 4
        spriteCount++
    }

    fun end() {
        if (spriteCount == 0) return
        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 32, vertexBuffer)
        vertexBuffer.position(2)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 32, vertexBuffer)
        vertexBuffer.position(4)
        GLES20.glEnableVertexAttribArray(aColor)
        GLES20.glVertexAttribPointer(aColor, 4, GLES20.GL_FLOAT, false, 32, vertexBuffer)
        vertexBuffer.position(0)
        indexBuffer.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, spriteCount * 6, GLES20.GL_UNSIGNED_SHORT, indexBuffer)
        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aUv)
        GLES20.glDisableVertexAttribArray(aColor)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}" }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec2 a_pos;
            attribute vec2 a_uv;
            attribute vec4 a_color;
            uniform mat4 u_matrix;
            varying vec2 v_uv;
            varying vec4 v_color;
            void main() {
                gl_Position = u_matrix * vec4(a_pos, 0.0, 1.0);
                v_uv = a_uv;
                v_color = a_color;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D u_texture;
            varying vec2 v_uv;
            varying vec4 v_color;
            void main() {
                gl_FragColor = texture2D(u_texture, v_uv) * v_color;
            }
        """
    }
}
