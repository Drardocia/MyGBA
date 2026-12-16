package app.freegba.ui

import android.app.Activity
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import app.freegba.Engine
import app.freegba.GbaGlView
import app.freegba.Settings

@Composable
fun GlSurface(modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { c -> GbaGlView(c).also { Engine.glView = it } },
        onRelease = { if (Engine.glView === it) Engine.glView = null },
    )
}

@Composable
fun GameScreen(onLoadRom: () -> Unit, onQuit: () -> Unit) {
    val view = LocalView.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Immersive mode + keep-screen-on while playing
    DisposableEffect(Settings.keepScreenOn.value) {
        val window = (view.context as Activity).window
        val ctl = WindowCompat.getInsetsController(window, view)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = Settings.keepScreenOn.value
        onDispose { ctl.show(WindowInsetsCompat.Type.systemBars()); view.keepScreenOn = false }
    }
    LaunchedEffect(Nav.menuOpen) { if (Nav.menuOpen) Engine.pause() else Engine.resume() }
    DisposableEffect(Unit) { onDispose { Nav.menuOpen = false } }
    BackHandler { Nav.menuOpen = !Nav.menuOpen }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (landscape) {
            GlSurface(Modifier.fillMaxSize())
            if (Settings.showControls.value) ControlsOverlay(Modifier.fillMaxSize().displayCutoutPadding())
            TopBar(Modifier.align(Alignment.TopCenter).padding(top = 4.dp))
        } else {
            Column(Modifier.fillMaxSize().displayCutoutPadding()) {
                GlSurface(Modifier.fillMaxWidth().aspectRatio(240f / 160f))
                TopBar(Modifier.fillMaxWidth().padding(vertical = 4.dp))
                if (Settings.showControls.value) ControlsOverlay(Modifier.weight(1f).fillMaxWidth())
                else Spacer(Modifier.weight(1f))
            }
        }
        if (Nav.menuOpen) GameMenu(onLoadRom = onLoadRom, onQuit = onQuit)
    }
}

/** Menu button, fast-forward button and optional FPS readout. */
@Composable
private fun TopBar(modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Chip("Menu", false) { Nav.menuOpen = true }
        Spacer(Modifier.width(12.dp))
        val ffOn = Engine.speedUi > 1
        val hold = Settings.ffHold.value
        val label = if (ffOn) "${Engine.speedUi}x" else "FF ${Settings.ffSpeed.value}x"
        // FF button: tap to toggle, or press-and-hold when "hold" mode is on.
        Box(
            Modifier.clip(RoundedCornerShape(20.dp))
                .background(if (ffOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(hold) {
                    awaitEachGesture {
                        awaitFirstDown()
                        if (hold) {
                            Engine.setSpeed(Settings.ffSpeed.value)
                            waitForUpOrCancellation()
                            Engine.setSpeed(1)
                        } else {
                            val up = waitForUpOrCancellation()
                            if (up != null) Engine.toggleFf()
                        }
                    }
                }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (ffOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
        if (Settings.showFps.value) {
            Spacer(Modifier.width(12.dp))
            Text("${Engine.fps} fps", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun GameMenu(onLoadRom: () -> Unit, onQuit: () -> Unit) {
    var slotRefresh by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)).clickable { Nav.menuOpen = false }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(16.dp).heightIn(max = 640.dp)
                .clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(Engine.title, style = MaterialTheme.typography.titleLarge)
            Button(onClick = { Nav.menuOpen = false }, Modifier.fillMaxWidth()) { Text("Resume") }

            Text("Fast-forward (audio stays at normal pitch)", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 4, 8, 16).forEach { n ->
                    Chip("${n}x", Engine.speedUi == n) {
                        Engine.setSpeed(n)
                        if (n > 1) Settings.ffSpeed.set(n)
                    }
                }
            }

            Text("Save state", style = MaterialTheme.typography.labelLarge)
            SlotRow(enabledOnlyIfExists = false, refresh = slotRefresh) { Engine.saveState(it); slotRefresh++; Nav.menuOpen = false }
            Text("Load state", style = MaterialTheme.typography.labelLarge)
            SlotRow(enabledOnlyIfExists = true, refresh = slotRefresh) { Engine.loadState(it); Nav.menuOpen = false }

            HorizontalDivider()
            OutlinedButton(onClick = { Nav.menuOpen = false; onLoadRom() }, Modifier.fillMaxWidth()) { Text("Load another game") }
            OutlinedButton(onClick = { Nav.screen = Screen.CHEATS }, Modifier.fillMaxWidth()) { Text("Cheats") }
            OutlinedButton(onClick = { Nav.openSettings(Screen.GAME) }, Modifier.fillMaxWidth()) { Text("Settings") }
            OutlinedButton(onClick = { Engine.reset(); Nav.menuOpen = false }, Modifier.fillMaxWidth()) { Text("Reset game") }
            OutlinedButton(onClick = onQuit, Modifier.fillMaxWidth()) { Text("Quit to library") }
        }
    }
}

@Composable
private fun SlotRow(enabledOnlyIfExists: Boolean, refresh: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..9).forEach { slot ->
            val exists = remember(refresh, slot) { Engine.hasState(slot) }
            Chip(slot.toString(), exists, enabled = !enabledOnlyIfExists || exists) { onPick(slot) }
        }
    }
}
