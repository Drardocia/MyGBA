package app.freegba.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.freegba.Action
import app.freegba.Engine
import app.freegba.LayoutStore
import app.freegba.Pref
import app.freegba.RomRepo
import app.freegba.Settings

private class Cat(val key: String, val icon: ImageVector, val summary: String)

private val cats = listOf(
    Cat("Video", Icons.Filled.Tv, "Filter, scaling, FPS counter"),
    Cat("Audio", Icons.AutoMirrored.Filled.VolumeUp, "Volume, fast-forward sound, battery"),
    Cat("Input", Icons.Filled.Gamepad, "Controller mapping, haptics"),
    Cat("Layouts", Icons.Filled.Dashboard, "Move & resize buttons and screen"),
    Cat("Misc", Icons.Filled.Tune, "Fast-forward, auto-save, ROM folder"),
    Cat("Advanced", Icons.Filled.Build, "Performance and maintenance"),
    Cat("About", Icons.Filled.Info, "Version and credits"),
)

@Composable
fun SettingsScreen(onBack: () -> Unit, onPickFolder: () -> Unit) {
    val page = Nav.settingsPage
    BackHandler { if (page != null) Nav.settingsPage = null else onBack() }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (page != null) Nav.settingsPage = null else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Text(page ?: "Settings", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (page) {
                null -> cats.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B1740))
                            .clickable { Nav.settingsPage = c.key }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF2E2570)), contentAlignment = Alignment.Center) {
                            Icon(c.icon, null, tint = Teal)
                        }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(c.key, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(c.summary, color = TextDim, fontSize = 12.sp)
                        }
                    }
                }
                "Video" -> VideoPage()
                "Audio" -> AudioPage()
                "Input" -> InputPage()
                "Layouts" -> LayoutsPage()
                "Misc" -> MiscPage(onPickFolder)
                "Advanced" -> AdvancedPage()
                "About" -> AboutPage()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------- building blocks ----------
@Composable
private fun Section(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B1740)).padding(16.dp)) {
        if (title != null) Text(title, color = Teal, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun SwitchRow(title: String, pref: Pref<Boolean>, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = Color.White)
            if (subtitle != null) Hint(subtitle)
        }
        Switch(checked = pref.value, onCheckedChange = { pref.set(it) })
    }
}

@Composable
private fun SliderRow(title: String, pref: Pref<Float>, range: ClosedFloatingPointRange<Float>, format: (Float) -> String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("$title: ${format(pref.value)}", color = Color.White)
        Slider(value = pref.value, onValueChange = { pref.set(it) }, valueRange = range)
    }
}

@Composable
private fun IntSliderRow(title: String, pref: Pref<Int>, range: IntRange, format: (Int) -> String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("$title: ${format(pref.value)}", color = Color.White)
        Slider(
            value = pref.value.toFloat(), onValueChange = { pref.set(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
private fun <T : Any> ChoiceRow(title: String, pref: Pref<T>, options: List<Pair<T, String>>, subtitle: String? = null) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(title, color = Color.White)
        if (subtitle != null) Hint(subtitle)
        Spacer(Modifier.height(8.dp))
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
    Section("PICTURE") {
        ChoiceRow("Pixel filter", Settings.smooth, listOf(false to "Sharp", true to "Smooth"), "Sharp keeps crisp pixels. Smooth blends them.")
        ChoiceRow("Scaling inside the screen area", Settings.scaleMode, listOf(0 to "Fill", 1 to "Integer"), "Integer gives the sharpest picture but may leave borders.")
    }
    Section("INFO") {
        SwitchRow("Show FPS", Settings.showFps, "Emulated frames per second (about 60 at 1x).")
        Hint("Want the picture bigger, smaller or stretched? Use Layouts > Edit layout.")
    }
}

@Composable
private fun AudioPage() {
    Section("SOUND") {
        IntSliderRow("Volume", Settings.volume, 0..200) { "$it%" }
        SwitchRow("Mute", Settings.mute)
    }
    Section("FAST-FORWARD") {
        ChoiceRow(
            "Fast-forward audio", Settings.ffAudio, listOf(0 to "Normal pitch", 1 to "Muted"),
            "Normal pitch keeps music natural and smooth at 2x, 4x, 8x and 16x.",
        )
    }
    Section("PERFORMANCE") {
        ChoiceRow(
            "Audio mode", Settings.latencyMs, listOf(60 to "Low latency", 100 to "Balanced", 200 to "Battery saver"),
            "Battery saver uses a deeper buffer so the audio hardware wakes up less. Raise it if you hear crackling. Applies when the game resumes.",
        )
    }
}

@Composable
private fun InputPage() {
    var capturing by remember { mutableStateOf<Action?>(null) }
    Section("TOUCH") { SwitchRow("Haptic feedback", Settings.haptics, "Vibrate on on-screen button presses.") }
    Section("CONTROLLER / KEYBOARD") {
        Action.values().forEach { a ->
            val pref = Settings.keyMap.getValue(a)
            Row(Modifier.fillMaxWidth().clickable { capturing = a }.padding(vertical = 12.dp)) {
                Text(a.label, Modifier.weight(1f), color = Color.White)
                Text(KeyEvent.keyCodeToString(pref.value).removePrefix("KEYCODE_"), color = Teal)
            }
        }
        TextButton(onClick = { Settings.keyMap.values.forEach { it.reset() } }) { Text("Reset mapping") }
    }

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
    Section("EDITOR") {
        Text("Move and resize every button and the game screen. Stretch the picture as wide or tall as you like. Portrait and landscape have their own layouts.", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { Nav.openLayoutEditor(Screen.SETTINGS) }, Modifier.fillMaxWidth()) { Text("Edit layout") }
    }
    Section("APPEARANCE") {
        SwitchRow("Show on-screen controls", Settings.showControls, "Turn off when using a controller. Menu and fast-forward stay visible.")
        SliderRow("Control opacity", Settings.controlAlpha, 0.2f..1f) { "${(it * 100).toInt()}%" }
        ChoiceRow("Button style", Settings.buttonStyle, listOf(0 to "Glass", 1 to "Classic GBA", 2 to "Outline"))
    }
    Section("RESET") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { LayoutStore.reset(false) }) { Text("Portrait") }
            OutlinedButton(onClick = { LayoutStore.reset(true) }) { Text("Landscape") }
        }
        Hint("Restores the default positions and sizes.")
    }
}

@Composable
private fun MiscPage(onPickFolder: () -> Unit) {
    Section("GAME LIBRARY") {
        Text(RomRepo.folderLabel() ?: "No folder selected", color = Color.White, fontWeight = FontWeight.Bold)
        Row {
            TextButton(onClick = onPickFolder) { Text("Choose folder") }
            if (RomRepo.folderLabel() != null) TextButton(onClick = { RomRepo.rescan() }) { Text("Rescan") }
        }
    }
    Section("FAST-FORWARD") {
        ChoiceRow("Default speed", Settings.ffSpeed, listOf(2 to "2x", 4 to "4x", 8 to "8x", 16 to "16x"))
        ChoiceRow("Fast-forward button", Settings.ffHold, listOf(false to "Toggle", true to "Hold"))
    }
    Section("SAVING") {
        SwitchRow("Auto-save on exit", Settings.autoSave, "Saves to the Auto-save slot when you leave a game or close the app.")
        SwitchRow("Auto-load on start", Settings.autoLoad, "Resume exactly where you left off.")
    }
    Section("DISPLAY") { SwitchRow("Keep screen on", Settings.keepScreenOn) }
}

@Composable
private fun AdvancedPage() {
    Section("PERFORMANCE") {
        ChoiceRow("Idle-loop optimisation", Settings.idleMode, listOf(0 to "Off", 1 to "Remove", 2 to "Detect"), "Saves CPU and battery in games that wait for the screen. Applies on next game start.")
        SwitchRow("Skip drawing while fast-forwarding", Settings.skipRenderFF, "Big speed and battery win at 8x and 16x.")
        SwitchRow("Allow opposing D-pad directions", Settings.allowOpposing, "Left+Right / Up+Down at once. Can crash some games.")
    }
    var tick by remember { mutableStateOf(0) }
    val cacheMb = remember(tick) { (Engine.romsDir.listFiles()?.sumOf { it.length() } ?: 0L) / (1024 * 1024) }
    Section("STORAGE") {
        Text("Game copies cached: $cacheMb MB", color = Color.White)
        Hint("Games from your ROM folder are copied here the first time you play them. Deleting the cache never touches your saves or your folder.")
        TextButton(onClick = { Engine.romsDir.listFiles()?.forEach { if (it.name != Engine.gameId + ".gba") it.delete() }; tick++ }) { Text("Clear cache") }
    }
    var confirm by remember { mutableStateOf(false) }
    Section("RESET") {
        OutlinedButton(onClick = { confirm = true }) { Text("Reset all settings") }
        Hint("Your ROM folder, layouts and saves are kept.")
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Reset all settings?") },
        confirmButton = { TextButton(onClick = { Settings.resetAll(); confirm = false }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable
private fun AboutPage() {
    val ctx = LocalContext.current
    val version = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" } }
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GbaLogo(56.dp)
            Column(Modifier.padding(start = 14.dp)) {
                Text("MyGBA", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("Version $version", color = TextDim, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("A free Game Boy Advance emulator for Android.", color = Color.White)
    }
    Section("CREDITS") {
        Text("Powered by mGBA © Jeffrey Pfau and contributors, licensed under the Mozilla Public License 2.0. https://mgba.io", color = Color.White, fontSize = 13.sp)
    }
    Section("LEGAL") {
        Text("MyGBA contains no games and no BIOS. Only play games you own. It uses mGBA's built-in replacement BIOS.", color = Color.White, fontSize = 13.sp)
    }
}
