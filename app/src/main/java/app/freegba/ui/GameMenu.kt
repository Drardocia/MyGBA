package app.freegba.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.freegba.Engine
import app.freegba.Settings
import java.text.DateFormat
import java.util.Date

private enum class Sec { HOME, FF, SAVE, LOAD }

private class Tile(val icon: ImageVector, val label: String, val hint: String? = null, val action: () -> Unit)

/** In-game menu: big tiles in the style of classic handheld emulators. */
@Composable
fun GameMenu(onLoadRom: () -> Unit, onQuit: () -> Unit) {
    var sec by remember { mutableStateOf(Sec.HOME) }
    var confirmReset by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    BackHandler(enabled = sec != Sec.HOME) { sec = Sec.HOME }

    Box(
        Modifier.fillMaxSize().background(Color(0xF0080614)).clickable(enabled = false) {}.systemBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            // ---- header ----
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sec != Sec.HOME) {
                    IconButton(onClick = { sec = Sec.HOME }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                }
                Column(Modifier.weight(1f).padding(start = if (sec == Sec.HOME) 4.dp else 0.dp)) {
                    Text(
                        when (sec) { Sec.HOME -> Engine.title; Sec.FF -> "Fast-forward"; Sec.SAVE -> "Save state"; Sec.LOAD -> "Load state" },
                        color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    )
                    Text(if (sec == Sec.HOME) "Paused" else Engine.title, color = TextDim, fontSize = 13.sp, maxLines = 1)
                }
                IconButton(onClick = { Nav.menuOpen = false }) { Icon(Icons.Filled.Close, "Close menu", tint = Color.White) }
            }
            Spacer(Modifier.height(10.dp))

            when (sec) {
                Sec.HOME -> HomeGrid(
                    listOf(
                        Tile(Icons.Filled.FastForward, "Fast-forward", "${Settings.ffSpeed.value}x") { sec = Sec.FF },
                        Tile(Icons.Filled.Save, "Save state") { sec = Sec.SAVE },
                        Tile(Icons.Filled.Restore, "Load state") { sec = Sec.LOAD },
                        Tile(Icons.Filled.Code, "Cheats") { Nav.screen = Screen.CHEATS },
                        Tile(Icons.Filled.OpenWith, "Edit layout", "move & resize") { Nav.openLayoutEditor(Screen.GAME) },
                        Tile(Icons.Filled.SettingsIcon, "Settings") { Nav.openSettings(Screen.GAME) },
                        Tile(Icons.Filled.FolderOpen, "Load game") { onLoadRom() },
                        Tile(Icons.Filled.RestartAlt, "Reset") { confirmReset = true },
                        Tile(Icons.Filled.PowerSettingsNew, "Exit game", "auto-saves") { onQuit() },
                    ),
                )
                Sec.FF -> FfPanel()
                Sec.SAVE -> SlotGrid(save = true, refresh = refresh) { slot -> Engine.saveState(slot); refresh++; Nav.menuOpen = false }
                Sec.LOAD -> SlotGrid(save = false, refresh = refresh) { slot -> Engine.loadState(slot); Nav.menuOpen = false }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset the game?") },
            text = { Text("Unsaved progress is lost. Your in-game saves are kept.") },
            confirmButton = { TextButton(onClick = { confirmReset = false; Engine.reset(); Nav.menuOpen = false }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HomeGrid(tiles: List<Tile>) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(22.dp))
                    .background(Brush.horizontalGradient(listOf(Violet, Color(0xFFB06CFF))))
                    .clickable { Nav.menuOpen = false }.padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color(0xFF12082E), modifier = Modifier.size(34.dp))
                Text("  Resume", color = Color(0xFF12082E), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        items(tiles) { t ->
            Column(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B1740)).clickable { t.action() }
                    .padding(vertical = 18.dp, horizontal = 12.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF3B2F8F), Color(0xFF2A1F63)))),
                    contentAlignment = Alignment.Center,
                ) { Icon(t.icon, null, tint = Teal, modifier = Modifier.size(28.dp)) }
                Spacer(Modifier.height(10.dp))
                Text(t.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
                Text(t.hint ?: " ", color = TextDim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun FfPanel() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Pick a speed. The game's sound keeps its normal pitch and stays smooth at every speed.",
            color = TextDim, fontSize = 14.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(1, 2, 4, 8, 16).forEach { n ->
                val sel = Engine.speedUi == n
                Box(
                    Modifier.weight(1f).height(78.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (sel) Brush.verticalGradient(listOf(Violet, Color(0xFF6C5CE7))) else Brush.verticalGradient(listOf(Color(0xFF211B4A), Color(0xFF1B1740))))
                        .clickable {
                            Engine.setSpeed(n)
                            if (n > 1) Settings.ffSpeed.set(n)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${n}x", color = if (sel) Color(0xFF12082E) else Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        Text("Fast-forward button behaviour", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Tap to toggle", !Settings.ffHold.value) { Settings.ffHold.set(false) }
            Chip("Hold to speed up", Settings.ffHold.value) { Settings.ffHold.set(true) }
        }
        Text("Resume the game to start fast-forwarding at the selected speed.", color = TextDim, fontSize = 13.sp)
    }
}

@Composable
private fun SlotGrid(save: Boolean, refresh: Int, onPick: (Int) -> Unit) {
    val id = Engine.gameId ?: return
    val slots = if (save) (1..9).toList() else (listOf(0) + (1..9))
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(slots) { slot ->
            val file = Engine.stateFile(id, slot)
            val exists = remember(refresh, slot) { file.exists() }
            val thumb = remember(refresh, slot) { loadThumb(Engine.thumbFile(id, slot)) }
            val enabled = save || exists
            Column(
                Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B1740))
                    .clickable(enabled = enabled) { onPick(slot) }.padding(8.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0E0B26)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Text(if (exists) "Saved" else "Empty", color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (slot == 0) "Auto-save" else "Slot $slot",
                    color = if (enabled) Color.White else Color.White.copy(alpha = 0.4f), fontWeight = FontWeight.Bold, fontSize = 14.sp,
                )
                Text(
                    if (exists) DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(file.lastModified())) else "—",
                    color = TextDim, fontSize = 11.sp, maxLines = 1,
                )
            }
        }
    }
}
