package app.freegba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.freegba.Engine
import java.io.File

@Composable
fun LibraryScreen(onLoadRom: () -> Unit, onPlay: (File) -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    var toDelete by remember { mutableStateOf<File?>(null) }
    val roms = remember(refresh, Nav.screen) {
        (Engine.romsDir.listFiles()?.toList() ?: emptyList()).sortedByDescending { it.lastModified() }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("FreeGBA", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { Nav.openSettings(Screen.LIBRARY) }) { Icon(Icons.Default.Settings, "Settings") }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onLoadRom, Modifier.fillMaxWidth(), enabled = !Nav.loading) {
            Text(if (Nav.loading) "Loading…" else "Load game (.gba)")
        }
        Spacer(Modifier.height(16.dp))
        if (roms.isEmpty()) {
            Text(
                "No games yet. Tap “Load game” and pick a .gba file you own. FreeGBA includes no games and needs no BIOS.",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text("Recent", style = MaterialTheme.typography.titleSmall)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                items(roms, key = { it.name }) { f ->
                    Card(Modifier.fillMaxWidth().clickable { onPlay(f) }) {
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(f.nameWithoutExtension, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { toDelete = f }) { Icon(Icons.Default.Delete, "Remove") }
                        }
                    }
                }
            }
        }
    }

    toDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Remove game?") },
            text = { Text("This removes the app's copy of the ROM. Your save files are kept.") },
            confirmButton = { TextButton(onClick = { f.delete(); toDelete = null; refresh++ }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}
