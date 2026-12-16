package app.freegba.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import app.freegba.Action
import app.freegba.Pref
import app.freegba.Settings

private val pages = listOf("Video", "Audio", "Input", "Layouts", "Misc", "Advanced", "About")

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    var page by remember { mutableStateOf<String?>(null) }
    BackHandler { if (page != null) page = null else onBack() }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (page != null) page = null else onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text(page ?: "Settings", style = MaterialTheme.typography.headlineSmall)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
            when (page) {
                null -> pages.forEach { p ->
                    Text(p, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth().clickable { page = p }.padding(vertical = 16.dp))
                    HorizontalDivider()
                }
                "Video" -> VideoPage()
                "Audio" -> AudioPage()
                "Input" -> InputPage()
                "Layouts" -> LayoutsPage()
                "Misc" -> MiscPage()
                "Advanced" -> AdvancedPage()
                "About" -> AboutPage()
            }
        }
    }
}

// ---------- building blocks ----------
@Composable
private fun SwitchRow(title: String, pref: Pref<Boolean>, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = pref.value, onCheckedChange = { pref.set(it) })
    }
}

@Composable
private fun SliderRow(title: String, pref: Pref<Float>, range: ClosedFloatingPointRange<Float>, format: (Float) -> String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text("$title: ${format(pref.value)}")
        Slider(value = pref.value, onValueChange = { pref.set(it) }, valueRange = range)
    }
}

@Composable
private fun IntSliderRow(title: String, pref: Pref<Int>, range: IntRange, format: (Int) -> String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text("$title: ${format(pref.value)}")
        Slider(
            value = pref.value.toFloat(), onValueChange = { pref.set(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
private fun <T : Any> ChoiceRow(title: String, pref: Pref<T>, options: List<Pair<T, String>>, subtitle: String? = null) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(title)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        FlowRowCompat { options.forEach { (v, label) -> Chip(label, pref.value == v) { pref.set(v) } } }
    }
}

/** Simple wrapping row without needing experimental APIs. */
@Composable
private fun FlowRowCompat(content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        var x = 0; var y = 0; var rowH = 0
        val pos = ArrayList<Pair<Int, Int>>()
        placeables.forEach { p ->
            if (x + p.width > constraints.maxWidth && x > 0) { x = 0; y += rowH + gap; rowH = 0 }
            pos.add(x to y); x += p.width + gap; rowH = maxOf(rowH, p.height)
        }
        layout(constraints.maxWidth, y + rowH) { placeables.forEachIndexed { i, p -> p.place(pos[i].first, pos[i].second) } }
    }
}

// ---------- pages ----------
@Composable
private fun VideoPage() {
    ChoiceRow("Screen scaling", Settings.scaleMode, listOf(0 to "Fit (3:2)", 1 to "Integer", 2 to "Stretch"))
    ChoiceRow("Pixel filter", Settings.smooth, listOf(false to "Sharp", true to "Smooth"))
    SwitchRow("Show FPS", Settings.showFps, "Shows emulated frames per second (about 60 at 1x).")
}

@Composable
private fun AudioPage() {
    IntSliderRow("Volume", Settings.volume, 0..200) { "$it%" }
    SwitchRow("Mute", Settings.mute)
    ChoiceRow(
        "Fast-forward audio", Settings.ffAudio,
        listOf(0 to "Pitch-preserved", 1 to "Muted"),
        "Pitch-preserved keeps the music at its normal pitch and smooth at 2x, 4x, 8x and 16x.",
    )
    ChoiceRow(
        "Audio latency", Settings.latencyMs,
        listOf(60 to "Low", 100 to "Normal", 200 to "Safe"),
        "Applies the next time a game starts. Raise it if you hear crackling.",
    )
}

@Composable
private fun InputPage() {
    var capturing by remember { mutableStateOf<Action?>(null) }
    SwitchRow("Haptic feedback", Settings.haptics, "Vibrate on on-screen button presses.")
    Spacer(Modifier.height(8.dp))
    Text("Controller / keyboard mapping", style = MaterialTheme.typography.titleSmall)
    Action.values().forEach { a ->
        val pref = Settings.keyMap.getValue(a)
        Row(Modifier.fillMaxWidth().clickable { capturing = a }.padding(vertical = 12.dp)) {
            Text(a.label, Modifier.weight(1f))
            Text(KeyEvent.keyCodeToString(pref.value).removePrefix("KEYCODE_"), color = MaterialTheme.colorScheme.primary)
        }
    }
    TextButton(onClick = { Settings.keyMap.values.forEach { it.reset() } }) { Text("Reset mapping") }

    capturing?.let { a ->
        DisposableEffect(a) {
            Nav.captureKey = { code -> Settings.keyMap.getValue(a).set(code); capturing = null }
            onDispose { Nav.captureKey = null }
        }
        AlertDialog(
            onDismissRequest = { capturing = null },
            title = { Text("Press a button") },
            text = { Text("Press the key or controller button for “${a.label}”.") },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { capturing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun LayoutsPage() {
    SwitchRow("Show on-screen controls", Settings.showControls, "Turn off when using a controller.")
    SliderRow("Control size", Settings.controlScale, 0.6f..1.5f) { "${(it * 100).toInt()}%" }
    SliderRow("Control opacity", Settings.controlAlpha, 0.15f..1f) { "${(it * 100).toInt()}%" }
    SwitchRow("Left-handed layout", Settings.leftHanded, "Swaps the D-pad and the A/B buttons.")
}

@Composable
private fun MiscPage() {
    ChoiceRow("Default fast-forward speed", Settings.ffSpeed, listOf(2 to "2x", 4 to "4x", 8 to "8x", 16 to "16x"))
    ChoiceRow("Fast-forward button", Settings.ffHold, listOf(false to "Toggle", true to "Hold"))
    SwitchRow("Auto-save state on exit", Settings.autoSave, "Saves to slot 0 when you leave a game or close the app.")
    SwitchRow("Auto-load state on start", Settings.autoLoad, "Resume exactly where you left off.")
    SwitchRow("Keep screen on", Settings.keepScreenOn)
}

@Composable
private fun AdvancedPage() {
    ChoiceRow(
        "Idle-loop optimisation", Settings.idleMode,
        listOf(0 to "Off", 1 to "Remove", 2 to "Detect"),
        "Speeds up games that wait for the screen. Applies on next game start.",
    )
    SwitchRow("Skip rendering while fast-forwarding", Settings.skipRenderFF, "Big speed boost at 8x and 16x; the picture still updates every tick.")
    SwitchRow("Allow opposing D-pad directions", Settings.allowOpposing, "Left+Right / Up+Down at once. Can crash some games.")
    Spacer(Modifier.height(8.dp))
    var confirm by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { confirm = true }) { Text("Reset all settings") }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Reset all settings?") },
        confirmButton = { TextButton(onClick = { Settings.resetAll(); confirm = false }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable
private fun AboutPage() {
    Text("FreeGBA 0.1.0", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(8.dp))
    Text("A free Game Boy Advance emulator for Android.")
    Spacer(Modifier.height(16.dp))
    Text("Powered by mGBA (© Jeffrey Pfau and contributors), licensed under the Mozilla Public License 2.0. https://mgba.io", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(16.dp))
    Text(
        "FreeGBA contains no games and no BIOS. Only play ROMs of games you own. " +
            "It uses mGBA's built-in replacement BIOS.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(16.dp))
    Text("Fast-forward audio uses a WSOLA time-stretcher so pitch stays natural at 2x–16x.", style = MaterialTheme.typography.bodyMedium)
}
