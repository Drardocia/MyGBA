package app.freegba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.freegba.El
import app.freegba.LayoutStore
import app.freegba.Settings

/**
 * Lays out the game screen and every on-screen control from [LayoutStore].
 * Used by the game (editing = false, controls work) and by the layout editor (editing = true,
 * elements can be dragged and are only drawn).
 */
@Composable
fun GameLayout(
    modifier: Modifier,
    editing: Boolean,
    selected: El?,
    onSelect: (El) -> Unit,
    screen: @Composable (Modifier) -> Unit,
    overlay: @Composable BoxScope.(Boolean, Float, Float) -> Unit = { _, _, _ -> },
) {
    BoxWithConstraints(modifier) {
        val cw = maxWidth.value
        val ch = maxHeight.value
        val land = cw > ch
        val places = LayoutStore.get(land, cw, ch)
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val showPad = Settings.showControls.value || editing
        val hidden = LayoutStore.hidden(land)

        El.values().forEach { el ->
            val alwaysVisible = el == El.SCREEN || el == El.MENU
            if (!showPad && !alwaysVisible) return@forEach
            if (el in hidden) return@forEach          // removed in the layout editor

            // The screen is never wider than the play area and always stays fully inside it.
            val p = places.getValue(el).let { if (el == El.SCREEN) LayoutStore.clamp(el, it.copy(s = it.s.coerceAtMost(1f)), cw, ch) else it }
            val w: Dp
            val h: Dp
            if (el == El.SCREEN) {
                w = maxWidth * p.s
                h = w * (2f / 3f) * p.sy
            } else {
                val b = LayoutStore.baseSize(el)
                w = b.first.dp * p.s
                h = b.second.dp * p.s
            }
            var mod: Modifier = Modifier.offset(maxWidth * p.x - w / 2, maxHeight * p.y - h / 2).size(w, h)

            if (editing) {
                mod = mod
                    .pointerInput(el) { detectTapGestures(onTap = { onSelect(el) }) }
                    .pointerInput(el, land, wPx, hPx) {
                        // Track the finger separately from the (snapped, clamped) position so snapping never makes it sticky.
                        var rx = 0f
                        var ry = 0f
                        detectDragGestures(
                            onDragStart = {
                                onSelect(el)
                                val c = LayoutStore.get(land, cw, ch).getValue(el)
                                rx = c.x; ry = c.y
                            },
                            onDragEnd = { LayoutStore.persist(land) },
                            onDragCancel = { LayoutStore.persist(land) },
                        ) { change, drag ->
                            change.consume()
                            rx = (rx + drag.x / wPx).coerceIn(0f, 1f)
                            ry = (ry + drag.y / hPx).coerceIn(0f, 1f)
                            val cur = LayoutStore.get(land, cw, ch).getValue(el)
                            LayoutStore.update(land, cw, ch, el, LayoutStore.clamp(el, cur.copy(x = LayoutStore.snapX(rx), y = ry), cw, ch))
                        }
                    }
                if (selected == el) mod = mod.border(2.dp, Teal, RoundedCornerShape(14.dp))
            }

            val live = !editing
            when (el) {
                El.SCREEN -> screen(mod)
                El.DPAD -> DPadView(mod, live)
                El.A -> RoundButton("A", 0, mod, live)
                El.B -> RoundButton("B", 1, mod, live)
                El.L -> KeyPill("L", 9, mod, live, shoulder = true)
                El.R -> KeyPill("R", 8, mod, live, shoulder = true)
                El.SELECT -> KeyPill("SELECT", 2, mod, live)
                El.START -> KeyPill("START", 3, mod, live)
                El.MENU -> MenuPill(mod, live) { Nav.menuOpen = true }
            }
        }
        overlay(land, cw, ch)
    }
}

/** Stand-in for the game picture inside the layout editor. */
@Composable
fun ScreenPlaceholder(modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(6.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF2B2160), Color(0xFF0F3A44)))),
        contentAlignment = Alignment.Center,
    ) {
        Text("GAME SCREEN", color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}
