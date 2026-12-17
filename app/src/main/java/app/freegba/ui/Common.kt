package app.freegba.ui

import android.app.Activity
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File

enum class Screen { LIBRARY, GAME, CHEATS, SETTINGS, LAYOUT }

/** Tiny navigation state shared by the activity and the screens. */
object Nav {
    var screen by mutableStateOf(Screen.LIBRARY)
    var settingsReturn by mutableStateOf(Screen.LIBRARY)
    var layoutReturn by mutableStateOf(Screen.SETTINGS)
    var settingsPage by mutableStateOf<String?>(null)
    var menuOpen by mutableStateOf(false)
    var loading by mutableStateOf(false)
    /** When set, the next key press is delivered here (used for rebinding buttons). */
    var captureKey: ((Int) -> Unit)? = null

    fun openSettings(from: Screen) { settingsReturn = from; settingsPage = null; screen = Screen.SETTINGS }
    fun openLayoutEditor(from: Screen) { layoutReturn = from; screen = Screen.LAYOUT }
}

/** Small selectable pill used for speed, slot and option pickers. */
@Composable
fun Chip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.clip(RoundedCornerShape(20.dp)).background(bg)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)), RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) fg else fg.copy(alpha = 0.35f), style = MaterialTheme.typography.labelLarge)
    }
}

/** Reads a saved screenshot (state slot thumbnail). Tiny files, so decoding on the UI thread is fine. */
fun loadThumb(f: File): ImageBitmap? = try {
    if (f.exists()) BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
} catch (e: Exception) { null }

/** Hides the system bars (immersive) while a game or the layout editor is on screen. */
@Composable
fun ImmersiveMode(keepScreenOn: Boolean) {
    val view = LocalView.current
    DisposableEffect(keepScreenOn) {
        val window = (view.context as Activity).window
        val ctl = WindowCompat.getInsetsController(window, view)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = keepScreenOn
        onDispose { ctl.show(WindowInsetsCompat.Type.systemBars()); view.keepScreenOn = false }
    }
}
