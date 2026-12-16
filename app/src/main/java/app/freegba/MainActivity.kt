package app.freegba

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import app.freegba.ui.*
import java.io.File

class MainActivity : ComponentActivity() {

    private val pickRom = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importAndPlay(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Settings.init(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    when (Nav.screen) {
                        Screen.LIBRARY -> LibraryScreen(onLoadRom = ::launchPicker, onPlay = ::playExisting)
                        Screen.GAME -> GameScreen(onLoadRom = ::launchPicker, onQuit = ::quitToLibrary)
                        Screen.CHEATS -> CheatsScreen(onBack = { Nav.screen = Screen.GAME })
                        Screen.SETTINGS -> SettingsScreen(onBack = {
                            Nav.screen = if (Nav.settingsReturn == Screen.GAME && !Engine.loaded) Screen.LIBRARY else Nav.settingsReturn
                        })
                    }
                }
            }
        }
    }

    private fun launchPicker() = pickRom.launch(arrayOf("*/*"))

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "game.gba"
    }

    /** Copies the chosen ROM into app storage (so no storage permission is ever needed), then starts it. */
    private fun importAndPlay(uri: Uri) {
        Nav.loading = true
        Thread {
            try {
                val name = displayName(uri)
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext == "zip" || ext == "7z" || ext == "rar") {
                    Engine.toast("Please extract the archive first and pick the .gba file"); return@Thread
                }
                val safe = name.replace(Regex("[^A-Za-z0-9._ \\-()\\[\\]]"), "_")
                val base = if (ext in listOf("gba", "agb", "bin")) safe.substringBeforeLast('.') else safe
                val dest = File(Engine.romsDir, "$base.gba")
                contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { input.copyTo(it) }
                } ?: run { Engine.toast("Couldn't open that file"); return@Thread }
                if (dest.length() < 1024 || dest.length() > 40L * 1024 * 1024) {
                    dest.delete(); Engine.toast("That doesn't look like a GBA ROM"); return@Thread
                }
                start(dest)
            } finally {
                Nav.loading = false
            }
        }.start()
    }

    private fun playExisting(rom: File) {
        Nav.loading = true
        Thread { try { start(rom) } finally { Nav.loading = false } }.start()
    }

    private fun start(rom: File) {
        if (Engine.load(rom)) {
            runOnUiThread { Nav.menuOpen = false; Nav.screen = Screen.GAME }
        } else Engine.toast("Couldn't start that game")
    }

    private fun quitToLibrary() {
        Nav.menuOpen = false
        Thread {
            Engine.closeGame()
            runOnUiThread { Nav.screen = Screen.LIBRARY }
        }.start()
    }

    // ---- lifecycle ----
    override fun onPause() {
        super.onPause()
        Engine.pause()
        Engine.autoSaveNow()
        Engine.glView?.onPause()
    }

    override fun onResume() {
        super.onResume()
        Engine.glView?.onResume()
        if (Nav.screen == Screen.GAME && !Nav.menuOpen && Engine.loaded) Engine.resume()
    }

    // ---- hardware input ----
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        Nav.captureKey?.let { cb ->
            if (e.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) cb(e.keyCode)
            return true
        }
        if (Nav.screen == Screen.GAME && Engine.loaded && !Nav.menuOpen) {
            val action = Action.values().firstOrNull { Settings.keyMap.getValue(it).value == e.keyCode }
            if (action != null) {
                val down = e.action == KeyEvent.ACTION_DOWN
                if (action == Action.FF) {
                    if (Settings.ffHold.value) Engine.setSpeed(if (down) Settings.ffSpeed.value else 1)
                    else if (down && e.repeatCount == 0) Engine.toggleFf()
                } else if (e.repeatCount == 0) Engine.setKey(action.bit, down)
                return true
            }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (Nav.screen == Screen.GAME && Engine.loaded && !Nav.menuOpen &&
            (e.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK && e.action == MotionEvent.ACTION_MOVE
        ) {
            var x = e.getAxisValue(MotionEvent.AXIS_HAT_X)
            var y = e.getAxisValue(MotionEvent.AXIS_HAT_Y)
            if (x == 0f) x = e.getAxisValue(MotionEvent.AXIS_X)
            if (y == 0f) y = e.getAxisValue(MotionEvent.AXIS_Y)
            var m = 0
            if (x > 0.5f) m = m or 1
            if (x < -0.5f) m = m or 2
            if (y < -0.5f) m = m or 4
            if (y > 0.5f) m = m or 8
            Engine.setDirs(m)
            return true
        }
        return super.onGenericMotionEvent(e)
    }
}
