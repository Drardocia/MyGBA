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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.freegba.ui.*
import java.io.File

class MainActivity : ComponentActivity() {

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) RomRepo.setFolder(uri)
    }
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importAndPlay(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Settings.init(this)
        LayoutStore.init()
        RomRepo.init(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false

        setContent {
            MyGbaTheme {
                Surface(
                    Modifier.fillMaxSize().background(AppBackground),
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        when (Nav.screen) {
                            Screen.LIBRARY -> LibraryScreen(
                                onPickFolder = { pickFolder.launch(null) },
                                onOpenFile = { pickFile.launch(arrayOf("*/*")) },
                                onPlay = ::play,
                            )
                            Screen.GAME -> GameScreen(onLoadRom = { pickFile.launch(arrayOf("*/*")) }, onQuit = ::quitToLibrary)
                            Screen.CHEATS -> CheatsScreen(onBack = { Nav.screen = Screen.GAME })
                            Screen.SETTINGS -> SettingsScreen(
                                onBack = {
                                    Nav.screen = if (Nav.settingsReturn == Screen.GAME && !Engine.loaded) Screen.LIBRARY else Nav.settingsReturn
                                },
                                onPickFolder = { pickFolder.launch(null) },
                            )
                            Screen.LAYOUT -> LayoutEditorScreen(onDone = {
                                Nav.screen = if (Nav.layoutReturn == Screen.GAME && !Engine.loaded) Screen.LIBRARY else Nav.layoutReturn
                            })
                        }
                        if (Nav.loading) {
                            Box(Modifier.fillMaxSize().background(Color(0xCC0B0919)), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(Modifier.size(44.dp))
                                    Text("Loading game…", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "game.gba"
    }

    /** "Open a single file": copies it into app storage (no storage permission needed), then starts it. */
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
                val dest = File(Engine.importsDir, "$base.gba")
                contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { input.copyTo(it) }
                } ?: run { Engine.toast("Couldn't open that file"); return@Thread }
                if (dest.length() < 1024 || dest.length() > 40L * 1024 * 1024) {
                    dest.delete(); Engine.toast("That doesn't look like a GBA ROM"); return@Thread
                }
                RomRepo.rescan()
                start(dest)
            } finally {
                Nav.loading = false
            }
        }.start()
    }

    private fun play(rom: RomRepo.Rom) {
        Nav.loading = true
        Thread {
            try {
                val f = RomRepo.resolve(rom)
                if (f == null) Engine.toast("Couldn't read that game. Try rescanning the folder.") else start(f)
            } finally {
                Nav.loading = false
            }
        }.start()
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
