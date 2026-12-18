package app.freegba

import android.content.Context
import android.content.SharedPreferences
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One persisted, Compose-observable setting. */
class Pref<T : Any>(val key: String, val def: T) {
    var value by mutableStateOf(def)
        private set

    @Suppress("UNCHECKED_CAST")
    fun load(sp: SharedPreferences) {
        value = when (def) {
            is Int -> sp.getInt(key, def) as T
            is Boolean -> sp.getBoolean(key, def) as T
            is Float -> sp.getFloat(key, def) as T
            is String -> (sp.getString(key, def) ?: def) as T
            else -> def
        }
    }

    fun set(v: T) { value = v; Settings.write(key, v) }
    fun reset() { set(def) }
}

/** GBA buttons plus the fast-forward hotkey, each rebindable. */
enum class Action(val label: String, val bit: Int, val defaultKey: Int) {
    A("A", 0, KeyEvent.KEYCODE_BUTTON_A),
    B("B", 1, KeyEvent.KEYCODE_BUTTON_B),
    SELECT("Select", 2, KeyEvent.KEYCODE_BUTTON_SELECT),
    START("Start", 3, KeyEvent.KEYCODE_BUTTON_START),
    RIGHT("D-pad Right", 4, KeyEvent.KEYCODE_DPAD_RIGHT),
    LEFT("D-pad Left", 5, KeyEvent.KEYCODE_DPAD_LEFT),
    UP("D-pad Up", 6, KeyEvent.KEYCODE_DPAD_UP),
    DOWN("D-pad Down", 7, KeyEvent.KEYCODE_DPAD_DOWN),
    R("R shoulder", 8, KeyEvent.KEYCODE_BUTTON_R1),
    L("L shoulder", 9, KeyEvent.KEYCODE_BUTTON_L1),
    FF("Fast-forward", -1, KeyEvent.KEYCODE_BUTTON_R2),
}

object Settings {
    private lateinit var sp: SharedPreferences

    // Video
    val scaleMode = Pref("v_scale2", 0)           // 0 fill the screen area (use Layouts to stretch), 1 integer scaling
    val smooth = Pref("v_smooth", false)          // false = sharp pixels, true = bilinear
    val showFps = Pref("v_fps", false)
    val videoQuality = Pref("v_quality", 100)     // % of the screen's pixels we draw (100 = full, lower = softer + less battery)
    // Audio
    val volume = Pref("a_volume", 100)            // percent
    val mute = Pref("a_mute", false)
    val latencyMs = Pref("a_latency", 100)
    val ffAudio = Pref("a_ff", 0)                 // 0 normal-speed sound, 1 muted, 2 sped-up (smooth) while fast-forwarding
    // Input
    val haptics = Pref("i_haptics", true)
    val keyMap: Map<Action, Pref<Int>> = Action.values().associateWith { Pref("k_${it.name}", it.defaultKey) }
    // Layouts
    val showControls = Pref("l_show", true)
    val controlAlpha = Pref("l_alpha2", 0.8f)
    val buttonStyle = Pref("l_style", 0)          // 0 flat (MyBoy-like), 1 classic GBA, 2 minimal outline
    val layoutPortrait = Pref("lay_p", "")        // JSON, edited in the layout editor
    val layoutLandscape = Pref("lay_l", "")
    val hiddenPortrait = Pref("lay_hp", "")       // names of removed buttons (comma separated)
    val hiddenLandscape = Pref("lay_hl", "")
    // Misc
    val autoSave = Pref("m_autosave", true)
    val autoLoad = Pref("m_autoload", true)
    val keepScreenOn = Pref("m_screen", true)
    val ffSpeed = Pref("m_ffspeed", 4)            // 2, 4, 8 or 16
    val ffHold = Pref("m_ffhold", false)          // false = toggle, true = hold
    // Advanced
    val idleMode = Pref("x_idle", 1)              // 0 ignore, 1 remove, 2 detect
    val skipRenderFF = Pref("x_skip", true)
    val allowOpposing = Pref("x_opposing", false)
    // Library
    val romFolder = Pref("lib_folder", "")
    val recentJson = Pref("lib_recent", "{}")

    private val all: List<Pref<*>> = listOf(
        scaleMode, smooth, showFps, videoQuality, volume, mute, latencyMs, ffAudio, haptics,
        showControls, controlAlpha, buttonStyle, layoutPortrait, layoutLandscape, hiddenPortrait, hiddenLandscape,
        autoSave, autoLoad, keepScreenOn, ffSpeed, ffHold, idleMode, skipRenderFF, allowOpposing,
        romFolder, recentJson,
    ) + keyMap.values

    /** Things "Reset all settings" must NOT wipe: the user's library and layouts (they have their own reset). */
    private val keep: Set<Pref<*>> = setOf(romFolder, recentJson, layoutPortrait, layoutLandscape, hiddenPortrait, hiddenLandscape)

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("freegba", Context.MODE_PRIVATE)
        all.forEach { it.load(sp) }
    }

    fun write(key: String, v: Any) {
        val e = sp.edit()
        when (v) {
            is Int -> e.putInt(key, v)
            is Boolean -> e.putBoolean(key, v)
            is Float -> e.putFloat(key, v)
            is String -> e.putString(key, v)
        }
        e.apply()
    }

    fun resetAll() { all.filter { it !in keep }.forEach { it.reset() } }
}
