package app.freegba.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.freegba.El
import app.freegba.LayoutStore

/** Drag any element to move it; use the sliders to resize it. The game screen can be stretched in width and height. */
@Composable
fun LayoutEditorScreen(onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    ImmersiveMode(keepScreenOn = true)
    var selected by remember { mutableStateOf(El.SCREEN) }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B0919))) {
        GameLayout(
            modifier = Modifier.fillMaxSize().displayCutoutPadding(),
            editing = true,
            selected = selected,
            onSelect = { selected = it },
            screen = { m -> ScreenPlaceholder(m) },
        ) { land, cw, ch ->
            EditorPanel(land, cw, ch, selected, { selected = it }, onDone)
        }
    }
}

@Composable
private fun BoxScope.EditorPanel(land: Boolean, cw: Float, ch: Float, selected: El, onSelect: (El) -> Unit, onDone: () -> Unit) {
    val places = LayoutStore.get(land, cw, ch)
    val p = places.getValue(selected)
    val atBottom = p.y < 0.55f   // keep the panel out of the way of what you are editing

    Card(
        Modifier.align(if (atBottom) Alignment.BottomCenter else Alignment.TopCenter)
            .widthIn(max = 560.dp).fillMaxWidth().padding(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xF01A1633)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (land) "Editing LANDSCAPE layout (rotate to edit portrait)" else "Editing PORTRAIT layout (rotate to edit landscape)",
                color = Teal, fontWeight = FontWeight.Bold,
            )
            Text("Drag anything to move it. Tap a name below to pick small items.", color = TextDim)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                El.values().forEach { e -> Chip(e.label, e == selected) { onSelect(e) } }
            }

            if (selected == El.SCREEN) {
                Text("Width: ${(p.s * 100).toInt()}%", color = TextMain)
                Slider(
                    value = p.s, valueRange = 0.25f..1.6f,
                    onValueChange = { LayoutStore.update(land, cw, ch, selected, p.copy(s = it)) },
                    onValueChangeFinished = { LayoutStore.persist(land) },
                )
                Text("Height stretch: ${(p.sy * 100).toInt()}%  (100% = real GBA shape)", color = TextMain)
                Slider(
                    value = p.sy, valueRange = 0.5f..2.2f,
                    onValueChange = { LayoutStore.update(land, cw, ch, selected, p.copy(sy = it)) },
                    onValueChangeFinished = { LayoutStore.persist(land) },
                )
            } else {
                Text("${selected.label} size: ${(p.s * 100).toInt()}%", color = TextMain)
                Slider(
                    value = p.s, valueRange = 0.5f..2.2f,
                    onValueChange = { LayoutStore.update(land, cw, ch, selected, p.copy(s = it)) },
                    onValueChangeFinished = { LayoutStore.persist(land) },
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    LayoutStore.defaults(land, cw, ch)[selected]?.let { LayoutStore.update(land, cw, ch, selected, it) }
                    LayoutStore.persist(land)
                }) { Text("Reset ${selected.label}") }
                TextButton(onClick = { LayoutStore.reset(land) }) { Text("Reset all") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDone) { Text("Done") }
            }
        }
    }
}
