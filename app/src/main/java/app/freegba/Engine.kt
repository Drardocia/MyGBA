package app.freegba

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Owns the emulation thread. The AudioTrack's blocking write is the clock, so video and game speed
 * follow the audio. At Nx fast-forward the core runs N frames per tick and the native code hands back
 * exactly one tick (~1/60 s) of audio every time, so every tick lasts the same time and the picture
 * stays evenly paced (uneven ticks were what made fast-forward look blurry).
 *
 * Battery: while paused (menu / app in background) the thread sleeps on a lock (no polling) and the
 * audio device is released completely.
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
    private val lk = ReentrantLock()
    private val cond = lk.newCondition()
    private val thumbBuf: ByteBuffer = ByteBuffer.allocateDirect(240 * 160 * 4).order(ByteOrder.nativeOrder())

    var gameId: String? = null
        private set

    fun init(c: Context) { ctx = c.applicationContext }

    private fun dir(name: String) = File(ctx.filesDir, name).apply { mkdirs() }
    /** Cached copies of games played from the ROM folder (safe to delete; re-copied on demand). */
    val romsDir get() = dir("roms")
    /** Games added with "Open a single file" (kept until the user removes them). */
    val importsDir get() = dir("imports")
    private val savesDir get() = dir("saves")
    private val statesDir get() = dir("states")
    private val cheatsDir get() = dir("cheats")

    fun stateFile(id: String, slot: Int) = File(statesDir, "$id.ss$slot")
    fun thumbFile(id: String, slot: Int) = File(statesDir, "$id.ss$slot.jpg")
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
    fun resume() { paused = false; wake() }
    private fun wake() = lk.withLock { cond.signalAll() }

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
        RomRepo.markPlayed(id)
        paused = false
        startThread()
        return true
    }

    @Synchronized fun closeGame() {
        if (!loaded) return
        stopThread()
        if (Settings.autoSave.value) gameId?.let { saveStateNow(it, 0) }
        NativeBridge.nativeUnload()
        loaded = false
        gameId = null
    }

    /** Persist an auto-state when the app goes to the background (runs on the emulation thread). */
    fun autoSaveNow() {
        if (!loaded || !Settings.autoSave.value) return
        val id = gameId ?: return
        post { saveStateNow(id, 0) }
    }

    fun post(task: () -> Unit) { tasks.add(task); wake() }

    /** Saves the state plus a small screenshot used by the slot picker and the home screen. */
    private fun saveStateNow(id: String, slot: Int): Boolean {
        val ok = NativeBridge.nativeSaveState(stateFile(id, slot).path)
        if (ok) try {
            NativeBridge.nativeCopyFrame(thumbBuf)
            thumbBuf.rewind()
            val bmp = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(thumbBuf)
            thumbFile(id, slot).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bmp.recycle()
        } catch (e: Exception) { /* thumbnail is optional */ }
        return ok
    }

    fun saveState(slot: Int) {
        val id = gameId ?: return
        runOnEngine { toast(if (saveStateNow(id, slot)) "Saved to slot $slot" else "Save failed") }
    }

    fun loadState(slot: Int) {
        val id = gameId ?: return
        runOnEngine {
            val f = stateFile(id, slot)
            val ok = f.exists() && NativeBridge.nativeLoadState(f.path)
            toast(if (ok) (if (slot == 0) "Auto-save loaded" else "Loaded slot $slot") else "No state in slot $slot")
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

    private fun runOnEngine(task: () -> Unit) { if (running) post(task) else task() }

    // ---- thread ----
    private fun startThread() {
        running = true
        thread = Thread(::loop, "emulator").also { it.start() }
    }

    private fun stopThread() {
        running = false
        wake()
        thread?.join(3000)
        thread = null
        tasks.clear()
    }

    private fun buildTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val ms = Settings.latencyMs.value
        val bytes = maxOf(minBuf, RATE * 4 * ms / 1000)
        // Low latency = fast mixer (more power); Battery saver = deep buffer, fewer wake-ups.
        val mode = when {
            ms <= 60 -> AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
            ms >= 200 -> AudioTrack.PERFORMANCE_MODE_POWER_SAVING
            else -> AudioTrack.PERFORMANCE_MODE_NONE
        }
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
            .setPerformanceMode(mode)
            .build()
    }

    private fun loop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
        var track: AudioTrack? = null
        var audioFailed = false
        val out = ShortArray(65536)
        var lastVol = -1
        var windowStart = System.nanoTime()
        var emulated = 0

        fun releaseTrack() {
            track?.let { t -> runCatching { t.pause(); t.flush(); t.stop() }; t.release() }
            track = null
        }

        try {
            while (running) {
                while (true) { (tasks.poll() ?: break).invoke() }

                if (paused) {
                    releaseTrack()
                    lk.withLock { while (paused && running && tasks.isEmpty()) cond.await() }
                    windowStart = System.nanoTime(); emulated = 0
                    continue
                }

                if (track == null && !audioFailed) {
                    track = try {
                        val t = buildTrack()
                        if (t.state != AudioTrack.STATE_INITIALIZED) { t.release(); null } else { t.play(); t }
                    } catch (e: Exception) { null }
                    if (track == null) audioFailed = true
                }

                val vol = if (Settings.mute.value) 0 else Settings.volume.value
                if (vol != lastVol) { NativeBridge.nativeSetVolume(vol); lastVol = vol }

                val n = speedN
                val got = NativeBridge.nativeStep(n, keys, out, Settings.ffAudio.value, Settings.skipRenderFF.value)
                if (got < 0) { Thread.sleep(50); continue }
                // Only ask the GPU to draw when the picture actually changed (static screens cost nothing).
                if (NativeBridge.nativeFrameChanged()) glView?.requestRender()
                emulated += n

                val t = track
                if (t != null) {
                    if (got > 0) {
                        val w = t.write(out, 0, got * 2, AudioTrack.WRITE_BLOCKING)
                        if (w < 0) releaseTrack()   // device went away: rebuild next tick
                    } else Thread.sleep(2)          // never spin: the audio clock is what paces the game
                } else {
                    Thread.sleep(16)                // no audio device: coarse timer keeps the speed sane
                }

                val now = System.nanoTime()
                if (now - windowStart >= 1_000_000_000L) { fps = emulated; emulated = 0; windowStart = now }
            }
        } finally {
            releaseTrack()
        }
    }
}
