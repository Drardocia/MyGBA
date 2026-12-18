package app.freegba

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Build
import android.view.Surface
import android.view.SurfaceHolder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Draws the latest emulated 240x160 frame with the user's scaling/filter settings.
 *
 * Battery notes: it only draws when the emulator says the picture changed, it has no depth buffer, it asks
 * the system for 60 Hz on high-refresh phones, and "Video quality" lowers the number of pixels drawn.
 */
class GbaGlView(context: Context) : GLSurfaceView(context) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(false)               // 8-bit colour, no depth buffer (not needed for a flat picture)
        setRenderer(GbaRenderer())
        renderMode = RENDERMODE_WHEN_DIRTY
        preserveEGLContextOnPause = true
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) = hint60(h)
            override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hgt: Int) = hint60(h)
            override fun surfaceDestroyed(h: SurfaceHolder) {}
        })
    }

    /** The GBA runs at ~60 fps: tell the phone not to run its screen faster for us (saves power, evens out pacing). */
    private fun hint60(h: SurfaceHolder) {
        if (Build.VERSION.SDK_INT >= 30) {
            runCatching { h.surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE) }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyQuality()
    }

    /**
     * Video quality = how many pixels we draw. The system then stretches that smaller picture to the view,
     * which gives a softer, more "handheld" look and saves GPU power. 100% draws at the full screen resolution.
     */
    fun applyQuality() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val q = Settings.videoQuality.value.coerceIn(20, 100)
        if (q >= 100) {
            holder.setSizeFromLayout()
        } else {
            val fw = (w * q / 100).coerceAtLeast(minOf(w, 240))
            val fh = (h * q / 100).coerceAtLeast(minOf(h, 160))
            holder.setFixedSize(fw, fh)
        }
    }
}

private class GbaRenderer : GLSurfaceView.Renderer {
    private class Prog(val id: Int, val pos: Int, val uv: Int, val scale: Int)

    private val frame: ByteBuffer = ByteBuffer.allocateDirect(240 * 160 * 4).order(ByteOrder.nativeOrder())
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f)); position(0)
    }
    private var plain: Prog? = null
    private var sharp: Prog? = null
    private var tex = 0
    private var sw = 1
    private var sh = 1
    private var lastFilter = -1

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { GLES20.glDeleteShader(s); return 0 }
        return s
    }

    /** Returns null if the shader doesn't compile or link on this phone (we then fall back to the plain one). */
    private fun build(vsSrc: String, fsSrc: String): Prog? {
        val vs = compile(GLES20.GL_VERTEX_SHADER, vsSrc)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        if (vs == 0 || fs == 0) return null
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vs); GLES20.glAttachShader(p, fs); GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) { GLES20.glDeleteProgram(p); return null }
        return Prog(p, GLES20.glGetAttribLocation(p, "aPos"), GLES20.glGetAttribLocation(p, "aUV"), GLES20.glGetUniformLocation(p, "uScale"))
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val vs = "attribute vec2 aPos; attribute vec2 aUV; varying vec2 vUV; void main(){ gl_Position=vec4(aPos,0.0,1.0); vUV=aUV; }"
        plain = build(vs,
            "precision mediump float; varying vec2 vUV; uniform sampler2D uTex; void main(){ gl_FragColor=vec4(texture2D(uTex,vUV).rgb,1.0); }")
        // "Sharp": pixels stay crisp but every pixel gets the same width at any zoom, so scrolling doesn't shimmer.
        sharp = build(vs,
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
            "varying vec2 vUV; uniform sampler2D uTex; uniform vec2 uScale;\n" +
            "const vec2 SIZE = vec2(240.0, 160.0);\n" +
            "void main(){\n" +
            "  vec2 texel = vUV * SIZE;\n" +
            "  vec2 range = 0.5 - 0.5 / uScale;\n" +
            "  vec2 dist = fract(texel) - 0.5;\n" +
            "  vec2 f = (dist - clamp(dist, -range, range)) * uScale + 0.5;\n" +
            "  gl_FragColor = vec4(texture2D(uTex, (floor(texel) + f) / SIZE).rgb, 1.0);\n" +
            "}\n")
        lastFilter = -1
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

        val smooth = Settings.smooth.value
        val useSharp = !smooth && sharp != null
        val prog = (if (useSharp) sharp else plain) ?: return
        val linear = smooth || useSharp
        val filter = if (linear) GLES20.GL_LINEAR else GLES20.GL_NEAREST
        if (filter != lastFilter) {
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, filter)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, filter)
            lastFilter = filter
        }
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 240, 160, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, frame)

        // The view itself is sized/stretched by the layout editor, so by default we fill it completely.
        var w = sw; var h = sh
        if (Settings.scaleMode.value == 1) {          // integer scaling: sharpest, centred inside the view
            var scale = minOf(sw / 240f, sh / 160f)
            if (scale >= 1f) scale = Math.floor(scale.toDouble()).toFloat()
            w = (240 * scale).toInt().coerceAtLeast(1); h = (160 * scale).toInt().coerceAtLeast(1)
        }
        GLES20.glViewport((sw - w) / 2, (sh - h) / 2, w, h)

        GLES20.glUseProgram(prog.id)
        if (useSharp) GLES20.glUniform2f(prog.scale, maxOf(1f, w / 240f), maxOf(1f, h / 160f))
        quad.position(0)
        GLES20.glVertexAttribPointer(prog.pos, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(prog.pos)
        quad.position(2)
        GLES20.glVertexAttribPointer(prog.uv, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(prog.uv)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }
}
