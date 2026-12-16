package app.freegba.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.freegba.Cheat
import app.freegba.Engine

@Composable
fun CheatsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val cheats: SnapshotStateList<Cheat> = remember { mutableStateListOf<Cheat>().also { it.addAll(Engine.loadCheats()) } }
    var editing by remember { mutableStateOf<Int?>(null) }   // index, or -1 for new
    fun persist() = Engine.saveCheats(cheats.toList())

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Cheats", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Button(onClick = { editing = -1 }) { Text("Add") }
        }
        Text(
            Engine.title,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
        )
        if (cheats.isEmpty()) {
            Text(
                "No cheats for this game. Tap Add and enter a GameShark, Action Replay, CodeBreaker or VBA code " +
                    "(one line per code line, e.g. 82003210 0001). The type is detected automatically.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(cheats) { i, c ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleSmall)
                            Text(c.code.lines().firstOrNull().orEmpty(), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                        Switch(checked = c.enabled, onCheckedChange = { cheats[i] = c.copy(enabled = it); persist() })
                        IconButton(onClick = { editing = i }) { Icon(Icons.Default.Edit, "Edit") }
                        IconButton(onClick = { cheats.removeAt(i); persist() }) { Icon(Icons.Default.Delete, "Delete") }
                    }
                }
            }
        }
    }

    editing?.let { idx ->
        val initial = cheats.getOrNull(idx)
        var name by remember { mutableStateOf(initial?.name ?: "") }
        var code by remember { mutableStateOf(initial?.code ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (initial == null) "Add cheat" else "Edit cheat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(
                        code, { code = it }, label = { Text("Code (one line per row)") },
                        minLines = 3, textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && code.isNotBlank(),
                    onClick = {
                        val c = Cheat(name.trim(), code.trim(), initial?.enabled ?: true)
                        if (initial == null) cheats.add(c) else cheats[idx] = c
                        persist(); editing = null
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}
