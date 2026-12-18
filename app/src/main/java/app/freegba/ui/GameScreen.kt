package app.freegba.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.freegba.Engine
import app.freegba.GbaGlView
import app.freegba.Settings

@Composable
fun GlSurface(modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { c -> GbaGlView(c).also { Engine.glView = it } },
        // Re-runs when the "Video quality" setting changes (it reads the setting's state).
        update = { it.applyQuality() },
        onRelease = { if (Engine.glView === it) Engine.glView = null },
    )
}

@Composable
fun GameScreen(onLoadRom: () -> Unit, onQuit: () -> Unit) {
    ImmersiveMode(Settings.keepScreenOn.value)
    // Pausing the engine while the menu is open also lets the CPU and audio hardware go idle.
    LaunchedEffect(Nav.menuOpen) { if (Nav.menuOpen) Engine.pause() else Engine.resume() }
    DisposableEffect(Unit) { onDispose { Nav.menuOpen = false } }
    BackHandler { Nav.menuOpen = !Nav.menuOpen }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        GameLayout(
            modifier = Modifier.fillMaxSize().displayCutoutPadding(),
            editing = false,
            selected = null,
            onSelect = {},
            screen = { m -> GlSurface(m) },
        )
        if (Settings.showFps.value) FpsText(Modifier.align(Alignment.TopStart).displayCutoutPadding().padding(8.dp))
        if (Nav.menuOpen) GameMenu(onLoadRom = onLoadRom, onQuit = onQuit)
    }
}

/** Own composable so the once-per-second FPS update only redraws this tiny label. */
@Composable
private fun FpsText(modifier: Modifier) {
    Text("${Engine.fps} fps", modifier, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
}
