package app.freegba

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** Draws the latest emulated 240x160 frame with the user's scaling/filter settings. */
class GbaGlView(context: Context) : GLSurfaceView(context) {
    init {
        setEGLContextClientVersion(2)
        setRenderer(GbaRenderer())
        renderMode = RENDERMODE_WHEN_DIRTY
        preserveEGLContextOnPause = true
    }
}

private class GbaRenderer : GLSurfaceView.Renderer {
    private val frame: ByteBuffer = ByteBuffer.allocateDirect(240 * 160 * 4).order(ByteOrder.nativeOrder())
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f)); position(0)
    }
    private var program = 0
    private var tex = 0
    private var sw = 1
    private var sh = 1
    private var posLoc = 0
    private var uvLoc = 0

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        return s
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val vs = compile(GLES20.GL_VERTEX_SHADER,
            "attribute vec2 aPos; attribute vec2 aUV; varying vec2 vUV; void main(){ gl_Position=vec4(aPos,0.0,1.0); vUV=aUV; }")
        val fs = compile(GLES20.GL_FRAGMENT_SHADER,
            "precision mediump float; varying vec2 vUV; uniform sampler2D uTex; void main(){ gl_FragColor=vec4(texture2D(uTex,vUV).rgb,1.0); }")
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs); GLES20.glAttachShader(program, fs); GLES20.glLinkProgram(program)
        posLoc = GLES20.glGetAttribLocation(program, "aPos")
        uvLoc = GLES20.glGetAttribLocation(program, "aUV")
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0); tex = t[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 240, 160, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { sw = width; sh = height }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        NativeBridge.nativeCopyFrame(frame)
        frame.position(0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        val filter = if (Settings.smooth.value) GLES20.GL_LINEAR else GLES20.GL_NEAREST
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, filter)
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 240, 160, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, frame)

        // The view itself is sized/stretched by the layout editor, so by default we fill it completely.
        var w = sw; var h = sh
        if (Settings.scaleMode.value == 1) {          // integer scaling: sharpest, centred inside the view
            var scale = minOf(sw / 240f, sh / 160f)
            if (scale >= 1f) scale = Math.floor(scale.toDouble()).toFloat()
            w = (240 * scale).toInt(); h = (160 * scale).toInt()
        }
        GLES20.glViewport((sw - w) / 2, (sh - h) / 2, w, h)

        GLES20.glUseProgram(program)
        quad.position(0)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(posLoc)
        quad.position(2)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }
}
