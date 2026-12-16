package app.freegba

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Owns the emulation thread. The AudioTrack's blocking write is the clock, so video and game speed
 * follow the audio. At Nx fast-forward the core runs N frames per tick and the native time-stretcher
 * squeezes the N frames of audio into one tick of normal-pitch audio.
 */
object Engine {
    private const val RATE = 48000

    private lateinit var ctx: Context
    private val main = Handler(Looper.getMainLooper())

    @Volatile var glView: GLSurfaceView? = null

    // UI-observable state
    var loaded by mutableStateOf(false)
    var title by mutableStateOf("")
    var speedUi by mutableIntStateOf(1)
    var fps by mutableIntStateOf(0)

    @Volatile private var speedN = 1
    @Volatile private var keys = 0
    @Volatile private var running = false
    @Volatile private var paused = false
    private var thread: Thread? = null
    private val tasks = ConcurrentLinkedQueue<() -> Unit>()
    var gameId: String? = null
        private set

    fun init(c: Context) { ctx = c.applicationContext }

    private fun dir(name: String) = File(ctx.filesDir, name).apply { mkdirs() }
    val romsDir get() = dir("roms")
    private val savesDir get() = dir("saves")
    private val statesDir get() = dir("states")
    private val cheatsDir get() = dir("cheats")

    fun stateFile(id: String, slot: Int) = File(statesDir, "$id.ss$slot")
    fun hasState(slot: Int): Boolean = gameId?.let { stateFile(it, slot).exists() } ?: false
    private fun cheatFile(id: String) = File(cheatsDir, "$id.json")

    fun toast(msg: String) = main.post { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }

    // ---- input ----
    @Synchronized fun setKey(bit: Int, down: Boolean) {
        var k = keys
        if (down) {
            k = k or (1 shl bit)
            if (!Settings.allowOpposing.value) {
                if (bit == 4) k = k and (1 shl 5).inv()
                if (bit == 5) k = k and (1 shl 4).inv()
                if (bit == 6) k = k and (1 shl 7).inv()
                if (bit == 7) k = k and (1 shl 6).inv()
            }
        } else k = k and (1 shl bit).inv()
        keys = k
    }

    @Synchronized fun setDirs(mask: Int) { keys = (keys and (0xF shl 4).inv()) or ((mask and 0xF) shl 4) }

    // ---- speed ----
    fun setSpeed(n: Int) { speedN = n; speedUi = n }
    fun toggleFf() = setSpeed(if (speedN == 1) Settings.ffSpeed.value else 1)

    // ---- lifecycle ----
    fun pause() { paused = true }
    fun resume() { paused = false }

    @Synchronized fun load(rom: File): Boolean {
        if (loaded) closeGame() else stopThread()
        val id = rom.nameWithoutExtension
        val ok = NativeBridge.nativeLoad(rom.path, File(savesDir, "$id.sav").path, Settings.idleMode.value)
        if (!ok) { loaded = false; gameId = null; return false }
        gameId = id
        loaded = true
        title = NativeBridge.nativeGameTitle().ifBlank { id }
        keys = 0
        setSpeed(1)
        applyCheatsNow(loadCheats())
        if (Settings.autoLoad.value) {
            val f = stateFile(id, 0)
            if (f.exists()) NativeBridge.nativeLoadState(f.path)
        }
        rom.setLastModified(System.currentTimeMillis())
        paused = false
        startThread()
        return true
    }

    @Synchronized fun closeGame() {
        if (!loaded) return
        stopThread()
        if (Settings.autoSave.value) gameId?.let { NativeBridge.nativeSaveState(stateFile(it, 0).path) }
        NativeBridge.nativeUnload()
        loaded = false
        gameId = null
    }

    /** Persist an auto-state when the app goes to the background (runs on the emulation thread). */
    fun autoSaveNow() {
        if (!loaded || !Settings.autoSave.value) return
        val id = gameId ?: return
        post { NativeBridge.nativeSaveState(stateFile(id, 0).path) }
    }

    fun post(task: () -> Unit) { tasks.add(task) }

    fun saveState(slot: Int) {
        val id = gameId ?: return
        runOnEngine {
            val ok = NativeBridge.nativeSaveState(stateFile(id, slot).path)
            toast(if (ok) "Saved to slot $slot" else "Save failed")
        }
    }

    fun loadState(slot: Int) {
        val id = gameId ?: return
        runOnEngine {
            val f = stateFile(id, slot)
            val ok = f.exists() && NativeBridge.nativeLoadState(f.path)
            toast(if (ok) "Loaded slot $slot" else "No state in slot $slot")
        }
    }

    fun reset() = runOnEngine { NativeBridge.nativeReset() }

    // ---- cheats ----
    fun loadCheats(): List<Cheat> = gameId?.let { CheatStore.load(cheatFile(it)) } ?: emptyList()

    fun saveCheats(list: List<Cheat>) {
        val id = gameId ?: return
        CheatStore.save(cheatFile(id), list)
        runOnEngine { applyCheatsNow(list) }
    }

    private fun applyCheatsNow(list: List<Cheat>) {
        NativeBridge.nativeClearCheats()
        list.forEach { NativeBridge.nativeAddCheat(it.name, it.code, it.enabled) }
    }

    // Runs now if the thread is stopped (e.g. paused menus still drain the queue, so this is safe either way).
    private fun runOnEngine(task: () -> Unit) {
        if (running) post(task) else task()
    }

    // ---- thread ----
    private fun startThread() {
        running = true
        thread = Thread(::loop, "emulator").also { it.priority = Thread.MAX_PRIORITY; it.start() }
    }

    private fun stopThread() {
        running = false
        thread?.join(3000)
        thread = null
        tasks.clear()
    }

    private fun buildTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val bytes = maxOf(minBuf, RATE * 4 * Settings.latencyMs.value / 1000)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            )
            .setBufferSizeInBytes(bytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
    }

    private fun loop() {
        val track = try { buildTrack() } catch (e: Exception) { null }
        val audioOk = track != null && track.state == AudioTrack.STATE_INITIALIZED
        var playing = false
        val out = ShortArray(65536)
        var lastVol = -1
        var windowStart = System.nanoTime()
        var emulated = 0

        while (running) {
            while (true) { (tasks.poll() ?: break).invoke() }

            if (paused) {
                if (playing) { track?.pause(); track?.flush(); playing = false }
                Thread.sleep(16)
                continue
            }
            if (!playing && audioOk) { track!!.play(); playing = true }

            val vol = if (Settings.mute.value) 0 else Settings.volume.value
            if (vol != lastVol) { NativeBridge.nativeSetVolume(vol); lastVol = vol }

            val n = speedN
            val got = NativeBridge.nativeStep(n, keys, out, Settings.ffAudio.value, Settings.skipRenderFF.value)
            glView?.requestRender()
            emulated += n

            if (got > 0 && audioOk) track!!.write(out, 0, got * 2, AudioTrack.WRITE_BLOCKING)
            else if (!audioOk) Thread.sleep(16)  // no audio device: fall back to a coarse timer

            val now = System.nanoTime()
            if (now - windowStart >= 1_000_000_000L) {
                fps = emulated; emulated = 0; windowStart = now
            }
        }
        track?.let { runCatching { it.stop() }; it.release() }
    }
}
