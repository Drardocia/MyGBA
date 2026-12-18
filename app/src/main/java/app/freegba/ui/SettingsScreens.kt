package app.freegba.ui

import android.view.KeyEvent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.freegba.Action
import app.freegba.Engine
import app.freegba.LayoutStore
import app.freegba.Pref
import app.freegba.RomRepo
import app.freegba.SaveTransfer
import app.freegba.Settings

private val CardBg = Color(0xFF1B1740)
private val WellBg = Color(0xFF110E2C)

private class Cat(val key: String, val icon: ImageVector, val summary: String)

private val cats = listOf(
    Cat("Video", Icons.Filled.Tv, "Quality, filter, scaling, FPS counter"),
    Cat("Audio", Icons.AutoMirrored.Filled.VolumeUp, "Volume, fast-forward sound, battery"),
    Cat("Input", Icons.Filled.Gamepad, "Controller mapping, haptics"),
    Cat("Layouts", Icons.Filled.Dashboard, "Move & resize buttons and screen"),
    Cat("Misc", Icons.Filled.Tune, "Games, fast-forward, auto-save"),
    Cat("Advanced", Icons.Filled.Build, "Performance and maintenance"),
    Cat("About", Icons.Filled.Info, "Version and credits"),
)

/**
 * Phones (narrow): a list of categories, tap one to open its page.
 * Tablets / landscape (wide): categories stay on the left, the page is on the right.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onPickFolder: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        val wide = maxWidth >= 700.dp
        val page = Nav.settingsPage ?: if (wide) cats.first().key else null
        val goBack: () -> Unit = {
            if (!wide && Nav.settingsPage != null) {
                Nav.settingsPage = null
            } else {
                onBack()
            }
        }
        BackHandler { goBack() }

        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { goBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Text(if (wide) "Settings" else (page ?: "Settings"), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            if (wide) {
                Row(Modifier.weight(1f)) {
                    Column(
                        Modifier.width(260.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        cats.forEach { c -> CategoryRow(c, selected = c.key == page, chevron = false) { Nav.settingsPage = c.key } }
                    }
                    PageContent(page, onPickFolder, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                PageContent(page, onPickFolder, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CategoryRow(c: Cat, selected: Boolean, chevron: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (selected) Color(0xFF2E2570) else CardBg)
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(if (selected) Color(0xFF3B3190) else Color(0xFF2E2570)), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, tint = Teal)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(c.key, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (chevron) Text(c.summary, color = TextDim, fontSize = 12.sp)
        }
        if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextDim)
    }
}

@Composable
private fun PageContent(page: String?, onPickFolder: () -> Unit, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        key(page) {   // every page starts scrolled to the top
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (page) {
                    null -> cats.forEach { c -> CategoryRow(c, selected = false, chevron = true) { Nav.settingsPage = c.key } }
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
}

// ---------- building blocks ----------
@Composable
private fun Section(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardBg).padding(16.dp)) {
        if (title != null) Text(title, color = Teal, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }
}

/** Thin line between two settings inside one section. */
@Composable
private fun Divider() {
    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Color(0xFF2A2458)))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun SwitchRow(title: String, pref: Pref<Boolean>, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White)
            if (subtitle != null) Hint(subtitle)
        }
        Switch(checked = pref.value, onCheckedChange = { pref.set(it) })
    }
}

@Composable
private fun ValueChip(text: String) {
    Text(text, color = Teal, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(WellBg).padding(horizontal = 10.dp, vertical = 4.dp))
}

@Composable
private fun SliderRow(title: String, pref: Pref<Float>, range: ClosedFloatingPointRange<Float>, format: (Float) -> String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, modifier = Modifier.weight(1f))
            ValueChip(format(pref.value))
        }
        Slider(value = pref.value, onValueChange = { pref.set(it) }, valueRange = range)
    }
}

@Composable
private fun IntSliderRow(title: String, pref: Pref<Int>, range: IntRange, format: (Int) -> String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, modifier = Modifier.weight(1f))
            ValueChip(format(pref.value))
        }
        Slider(
            value = pref.value.toFloat(), onValueChange = { pref.set(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

/** A few short options show as one segmented bar, long ones fall back to wrapping chips. */
@Composable
private fun <T : Any> ChoiceRow(title: String, pref: Pref<T>, options: List<Pair<T, String>>, subtitle: String? = null) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(title, color = Color.White)
        if (subtitle != null) Hint(subtitle)
        Spacer(Modifier.height(10.dp))
        val fits = options.size <= 5 && options.all { it.second.length <= 13 } && options.sumOf { it.second.length } <= 36
        if (fits) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WellBg).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                options.forEach { (v, label) ->
                    val sel = pref.value == v
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                            .background(if (sel) Violet else Color.Transparent)
                            .clickable { pref.set(v) }.padding(vertical = 10.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, color = if (sel) Ink else TextDim, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            FlowRowCompat { options.forEach { (v, label) -> Chip(label, pref.value == v) { pref.set(v) } } }
        }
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
    Section("Picture") {
        ChoiceRow(
            "Video quality", Settings.videoQuality, listOf(100 to "100%", 75 to "75%", 50 to "50%", 35 to "35%", 25 to "25%"),
            "Lower quality draws fewer pixels: a softer, more handheld look, and less battery use. Applies right away.",
        )
        Divider()
        ChoiceRow("Pixel filter", Settings.smooth, listOf(false to "Sharp", true to "Smooth"), "Sharp keeps crisp pixels that stay even while scrolling. Smooth blends them.")
        Divider()
        ChoiceRow("Scaling inside the screen area", Settings.scaleMode, listOf(0 to "Fill", 1 to "Integer"), "Integer gives the sharpest picture but may leave borders.")
    }
    Section("Info") {
        SwitchRow("Show FPS", Settings.showFps, "Emulated frames per second (about 60 at 1x).")
        Divider()
        Hint("Want the picture bigger, smaller or stretched? Use Layouts > Edit layout.")
    }
}

@Composable
private fun AudioPage() {
    Section("Sound") {
        IntSliderRow("Volume", Settings.volume, 0..200) { "$it%" }
        Divider()
        SwitchRow("Mute", Settings.mute)
    }
    Section("Fast-forward") {
        ChoiceRow(
            "Fast-forward sound", Settings.ffAudio, listOf(0 to "Normal speed", 1 to "Muted", 2 to "Sped up"),
            "Normal speed plays the game's sound at its real pitch and tempo, in clips of about 3/4 of a second, and skips ahead between them, so it sounds like you didn't fast-forward. Sped up plays all of it faster, with natural pitch.",
        )
    }
    Section("Performance") {
        ChoiceRow(
            "Audio mode", Settings.latencyMs, listOf(60 to "Low latency", 100 to "Balanced", 200 to "Battery saver"),
            "Battery saver uses a deeper buffer so the audio hardware wakes up less. Raise it if you hear crackling. Applies when the game resumes.",
        )
    }
}

@Composable
private fun InputPage() {
    var capturing by remember { mutableStateOf<Action?>(null) }
    Section("Touch") { SwitchRow("Haptic feedback", Settings.haptics, "Vibrate on on-screen button presses.") }
    Section("Controller / keyboard") {
        Action.values().forEach { a ->
            val pref = Settings.keyMap.getValue(a)
            Row(Modifier.fillMaxWidth().clickable { capturing = a }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(a.label, Modifier.weight(1f), color = Color.White)
                ValueChip(KeyEvent.keyCodeToString(pref.value).removePrefix("KEYCODE_"))
            }
        }
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = { Settings.keyMap.values.forEach { it.reset() } }) { Text("Reset mapping") }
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
    Section("Editor") {
        Text("Move and resize every button and the game screen. Stretch the picture as wide or tall as you like. Portrait and landscape have their own layouts.", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { Nav.openLayoutEditor(Screen.SETTINGS) }, Modifier.fillMaxWidth()) { Text("Edit layout") }
    }
    Section("Appearance") {
        SwitchRow("Show on-screen controls", Settings.showControls, "Turn off when using a controller. Menu and fast-forward stay visible.")
        Divider()
        SliderRow("Control opacity", Settings.controlAlpha, 0.2f..1f) { "${(it * 100).toInt()}%" }
        Divider()
        ChoiceRow("Button style", Settings.buttonStyle, listOf(0 to "Flat", 1 to "Classic GBA", 2 to "Outline"))
    }
    Section("Reset") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { LayoutStore.reset(false) }) { Text("Portrait") }
            OutlinedButton(onClick = { LayoutStore.reset(true) }) { Text("Landscape") }
        }
        Hint("Restores the default positions and sizes.")
    }
}

@Composable
private fun MiscPage(onPickFolder: () -> Unit) {
    var confirmFolder by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<RomRepo.Rom?>(null) }
    val folder = RomRepo.folderLabel()

    // ---- save import / export ----
    val ctx = LocalContext.current
    var pickMode by remember { mutableStateOf(0) }                 // 0 none, 1 choosing a game to import into, 2 choosing a game to export
    var target by remember { mutableStateOf<RomRepo.Rom?>(null) }
    var resultMsg by remember { mutableStateOf<String?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val rom = target; target = null
        if (uri != null && rom != null) resultMsg = SaveTransfer.importSave(ctx, rom.id, rom.name.substringBeforeLast('.'), uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val rom = target; target = null
        if (uri != null && rom != null) resultMsg = SaveTransfer.exportSave(ctx, rom.id, uri)
    }

    Section("Game library") {
        Text(folder ?: "No folder selected", color = Color.White, fontWeight = FontWeight.Bold)
        Hint(if (folder == null) "Pick the folder where your games are. MyGBA lists every .gba file in it." else "MyGBA lists every .gba file in this folder and its sub-folders.")
        Spacer(Modifier.height(10.dp))
        Button(onClick = onPickFolder, Modifier.fillMaxWidth()) { Text(if (folder == null) "Choose folder" else "Change folder") }
        if (folder != null) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { RomRepo.rescan() }, Modifier.weight(1f)) { Text("Rescan") }
                OutlinedButton(
                    onClick = { confirmFolder = true }, Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Pink),
                ) {
                    Icon(Icons.Filled.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Remove")
                }
            }
        }
    }

    val added = RomRepo.roms.filter { it.uri == null }
    if (added.isNotEmpty()) {
        Section("Added games") {
            Hint("Games you opened with “Open a single file”. Removing one deletes MyGBA's copy only; your saves and save states are kept.")
            added.forEach { r ->
                val playing = Engine.loaded && Engine.gameId == r.id
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(r.name.substringBeforeLast('.'), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (playing) "Playing now" else "${r.size / (1024 * 1024)} MB", color = TextDim, fontSize = 12.sp)
                    }
                    IconButton(onClick = { toRemove = r }, enabled = !playing) {
                        Icon(Icons.Filled.Delete, "Remove ${r.name}", tint = if (playing) TextDim.copy(alpha = 0.3f) else Pink)
                    }
                }
            }
        }
    }

    Section("Save files") {
        Hint("Move an in-game save (the normal Save inside a game, a .sav file) in or out of MyGBA, for example from MyBoy!. Save states can't be moved between apps.")
        Spacer(Modifier.height(10.dp))
        Button(onClick = { pickMode = 1 }, Modifier.fillMaxWidth()) { Text("Import a save file") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { pickMode = 2 }, Modifier.fillMaxWidth()) { Text("Export a save file") }
    }

    Section("Fast-forward") {
        ChoiceRow(
            "Fast-forward speed", Settings.ffSpeed, listOf(2 to "2x", 4 to "4x", 8 to "8x", 16 to "16x"),
            "Used by the Fast-forward tile in the in-game menu: tap it to speed up, tap again to go back to normal.",
        )
        Divider()
        ChoiceRow(
            "Controller fast-forward key", Settings.ffHold, listOf(false to "Toggle", true to "Hold"),
            "Only for a game controller's fast-forward button (assign it under Input).",
        )
    }
    Section("Saving") {
        SwitchRow("Auto-save on exit", Settings.autoSave, "Saves to the Auto-save slot when you leave a game or close the app.")
        Divider()
        SwitchRow("Auto-load on start", Settings.autoLoad, "Resume exactly where you left off.")
    }
    Section("Display") { SwitchRow("Keep screen on", Settings.keepScreenOn) }

    if (pickMode != 0) {
        val importing = pickMode == 1
        val games = RomRepo.roms.filter { importing || SaveTransfer.hasSave(it.id) }
        AlertDialog(
            onDismissRequest = { pickMode = 0 },
            title = { Text(if (importing) "Which game is this save for?" else "Export the save of which game?") },
            text = {
                if (games.isEmpty()) {
                    Text(if (importing) "Add your games first (choose your ROM folder), then come back." else "No game has a save file yet. Play and save inside a game first.")
                } else {
                    Box(Modifier.heightIn(max = 360.dp)) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            games.forEach { r ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    target = r; pickMode = 0
                                    if (importing) importLauncher.launch(arrayOf("*/*"))
                                    else exportLauncher.launch(r.name.substringBeforeLast('.') + ".sav")
                                }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(r.name.substringBeforeLast('.'), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (importing && SaveTransfer.hasSave(r.id)) Text("has a save", color = TextDim, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickMode = 0 }) { Text("Cancel") } },
        )
    }
    resultMsg?.let { m ->
        AlertDialog(
            onDismissRequest = { resultMsg = null },
            title = { Text("Save files") },
            text = { Text(m) },
            confirmButton = { TextButton(onClick = { resultMsg = null }) { Text("OK") } },
        )
    }

    if (confirmFolder) AlertDialog(
        onDismissRequest = { confirmFolder = false },
        title = { Text("Remove this folder?") },
        text = { Text("MyGBA will stop listing the games in it. The files stay where they are, and your saves and save states are kept.") },
        confirmButton = { TextButton(onClick = { RomRepo.forgetFolder(); confirmFolder = false }) { Text("Remove", color = Pink) } },
        dismissButton = { TextButton(onClick = { confirmFolder = false }) { Text("Cancel") } },
    )
    toRemove?.let { r ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Remove “${r.name.substringBeforeLast('.')}”?") },
            text = { Text("MyGBA's copy of the game is deleted. Your saves and save states are kept, so they are back if you add the game again.") },
            confirmButton = { TextButton(onClick = { RomRepo.removeImported(r); toRemove = null }) { Text("Remove", color = Pink) } },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AdvancedPage() {
    Section("Performance") {
        ChoiceRow("Idle-loop optimisation", Settings.idleMode, listOf(0 to "Off", 1 to "Remove", 2 to "Detect"), "Saves CPU and battery in games that wait for the screen. Applies on next game start.")
        SwitchRow("Skip drawing while fast-forwarding", Settings.skipRenderFF, "Big speed and battery win at 8x and 16x.")
        SwitchRow("Allow opposing D-pad directions", Settings.allowOpposing, "Left+Right / Up+Down at once. Can crash some games.")
    }
    var tick by remember { mutableStateOf(0) }
    val cacheMb = remember(tick) { (Engine.romsDir.listFiles()?.sumOf { it.length() } ?: 0L) / (1024 * 1024) }
    Section("Storage") {
        Text("Game copies cached: $cacheMb MB", color = Color.White)
        Hint("Games from your ROM folder are copied here the first time you play them. Deleting the cache never touches your saves or your folder.")
        OutlinedButton(onClick = { Engine.romsDir.listFiles()?.forEach { if (it.name != Engine.gameId + ".gba") it.delete() }; tick++ }) { Text("Clear cache") }
    }
    var confirm by remember { mutableStateOf(false) }
    Section("Reset") {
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
    Section("Credits") {
        Text("Powered by mGBA © Jeffrey Pfau and contributors, licensed under the Mozilla Public License 2.0. https://mgba.io", color = Color.White, fontSize = 13.sp)
    }
    Section("Legal") {
        Text("MyGBA contains no games and no BIOS. Only play games you own. It uses mGBA's built-in replacement BIOS.", color = Color.White, fontSize = 13.sp)
    }
}
