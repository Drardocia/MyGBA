package app.freegba.ui

import android.text.format.DateUtils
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.freegba.Engine
import app.freegba.RomRepo
import app.freegba.Settings
import kotlin.math.abs

@Composable
fun LibraryScreen(onPickFolder: () -> Unit, onOpenFile: () -> Unit, onPlay: (RomRepo.Rom) -> Unit) {
    var query by remember { mutableStateOf("") }
    val played = remember(Settings.recentJson.value) { RomRepo.playedMap(Settings.recentJson.value) }
    val all = RomRepo.roms.sortedBy { it.name.lowercase() }
    val filtered = if (query.isBlank()) all else all.filter { it.name.contains(query.trim(), ignoreCase = true) }
    val recents = all.filter { played.containsKey(it.id) }.sortedByDescending { played[it.id] ?: 0L }
    val cont = recents.firstOrNull()

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Header()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { FolderCard(onPickFolder, onOpenFile) }

            if (cont != null && query.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) { ContinueCard(cont, played[cont.id] ?: 0L) { onPlay(cont) } }
            }
            if (recents.size > 1 && query.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        SectionTitle("Recently played")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(recents.drop(1).take(8), key = { it.name }) { r ->
                                Box(Modifier.width(150.dp)) { GameTile(r, played[r.id] != null) { onPlay(r) } }
                            }
                        }
                    }
                }
            }
            if (all.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        SectionTitle("All games  ·  ${all.size}")
                        if (all.size > 6) {
                            OutlinedTextField(
                                value = query, onValueChange = { query = it }, singleLine = true,
                                placeholder = { Text("Search games") },
                                leadingIcon = { Icon(Icons.Filled.Search, null) },
                                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                items(filtered, key = { it.name }) { r -> GameTile(r, played[r.id] != null) { onPlay(r) } }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) { EmptyState(onPickFolder) }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GbaLogo(44.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("MyGBA", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text("Game Boy Advance", fontSize = 12.sp, color = Teal, letterSpacing = 1.sp)
        }
        IconButton(onClick = { Nav.openSettings(Screen.LIBRARY) }) { Icon(Icons.Filled.SettingsIcon, "Settings", tint = Color.White) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 10.dp, top = 2.dp))
}

@Composable
private fun FolderCard(onPickFolder: () -> Unit, onOpenFile: () -> Unit) {
    val label = RomRepo.folderLabel()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF1B1740)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF2E2570)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Folder, null, tint = Teal)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("ROM folder", color = TextDim, fontSize = 12.sp)
                Text(label ?: "Not selected", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (label != null) {
                if (RomRepo.scanning) CircularProgressIndicator(Modifier.size(24.dp).padding(2.dp), strokeWidth = 2.5.dp)
                else IconButton(onClick = { RomRepo.rescan() }) { Icon(Icons.Filled.Refresh, "Rescan", tint = Color.White) }
                TextButton(onClick = onPickFolder) { Text("Change") }
            }
        }
        if (label == null) {
            Spacer(Modifier.height(12.dp))
            Text("Choose the folder where your .gba games are. MyGBA will list every game inside it automatically.", color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onPickFolder, Modifier.fillMaxWidth()) { Text("Choose ROM folder") }
        }
        TextButton(onClick = onOpenFile) { Text("Or open a single file…", color = TextDim) }
    }
}

@Composable
private fun ContinueCard(rom: RomRepo.Rom, lastPlayed: Long, onClick: () -> Unit) {
    val thumb = remember(rom.id, Nav.screen) { loadThumb(Engine.thumbFile(rom.id, 0)) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF5B3FD9), Color(0xFFB0408E))))
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(rom, thumb, Modifier.width(124.dp).clip(RoundedCornerShape(14.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("CONTINUE PLAYING", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
            Text(rom.id, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (lastPlayed > 0) {
                Text(
                    DateUtils.getRelativeTimeSpanString(lastPlayed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                    color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                )
            }
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, "Play", tint = Color(0xFF5B3FD9), modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
private fun GameTile(rom: RomRepo.Rom, played: Boolean, onClick: () -> Unit) {
    val thumb = remember(rom.id, Nav.screen, played) { loadThumb(Engine.thumbFile(rom.id, 0)) }
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B1740)).clickable(onClick = onClick).padding(8.dp)) {
        Cover(rom, thumb, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
        Text(
            rom.id, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), lineHeight = 17.sp,
        )
    }
}

/** Cover art: the last save-state screenshot if there is one, otherwise a colourful tile with initials. */
@Composable
private fun Cover(rom: RomRepo.Rom, thumb: androidx.compose.ui.graphics.ImageBitmap?, modifier: Modifier) {
    Box(modifier.aspectRatio(1.5f), contentAlignment = Alignment.Center) {
        if (thumb != null) {
            Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            val hue = (abs(rom.id.hashCode()) % 360).toFloat()
            Box(
                Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.hsv(hue, 0.55f, 0.62f), Color.hsv((hue + 50f) % 360f, 0.65f, 0.34f)))),
                contentAlignment = Alignment.Center,
            ) {
                val initials = rom.id.split(' ', '_', '-', '.').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
                Text(initials.ifBlank { "GBA" }, color = Color.White.copy(alpha = 0.92f), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun EmptyState(onPickFolder: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.SportsEsports, null, tint = Violet, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(10.dp))
        Text("No games yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(
            "Select the folder that holds your games and they all appear here. MyGBA includes no games and needs no BIOS.",
            color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (RomRepo.folderLabel() != null) {
            Spacer(Modifier.height(10.dp))
            Text("No .gba files found in that folder (sub-folders are searched too).", color = Pink, fontSize = 13.sp)
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = onPickFolder) { Text("Choose ROM folder") }
    }
}
