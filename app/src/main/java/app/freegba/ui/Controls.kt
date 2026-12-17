package app.freegba.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Menu
import app.freegba.Engine
import app.freegba.Settings
import kotlin.math.abs

// ---------------------------------------------------------------- palette

private fun Color.al(f: Float) = copy(alpha = (alpha * f).coerceIn(0f, 1f))

private class Pal(val top: Color, val bottom: Color, val rim: Color, val label: Color)

/** kind: 0 = round face button, 1 = d-pad, 2 = pill / shoulder. */
private fun palette(kind: Int, pressed: Boolean, style: Int, a: Float): Pal {
    val ap = (a + 0.18f).coerceAtMost(1f)
    val k = if (pressed) ap else a
    return when (style) {
        1 -> when (kind) {   // Classic GBA
            0 -> if (pressed) Pal(Color(0xFFD27DEB).al(k), Color(0xFF8E3FAE).al(k), Color.White.al(0.6f * k), Color.White)
            else Pal(Color(0xFFB04FC8).al(k), Color(0xFF6E2A86).al(k), Color.White.al(0.35f * k), Color.White)
            1 -> if (pressed) Pal(Color(0xFF7C7C8E).al(k), Color(0xFF4A4A58).al(k), Color.White.al(0.55f * k), Color.White)
            else Pal(Color(0xFF55556A).al(k), Color(0xFF2A2A36).al(k), Color.White.al(0.30f * k), Color.White)
            else -> if (pressed) Pal(Color(0xFFB4B4C4).al(k), Color(0xFF7C7C8E).al(k), Color.White.al(0.6f * k), Color.White)
            else Pal(Color(0xFF8E8EA2).al(k), Color(0xFF55556A).al(k), Color.White.al(0.35f * k), Color.White)
        }
        2 -> {               // Minimal outline
            if (pressed) Pal(Color.White.al(0.38f * ap), Color.White.al(0.22f * ap), Color.White.al(0.95f * ap), Color.White)
            else Pal(Color.White.al(0.06f * a), Color.White.al(0.02f * a), Color.White.al(0.80f * a), Color.White.al(0.95f))
        }
        else -> {            // Glass
            if (pressed) Pal(Color(0xFFA897FF).al(k), Color(0xFF6C5CE7).al(k), Color.White.al(0.65f * k), Color.White)
            else Pal(Color(0xFF5E628F).al(k), Color(0xFF2B2E4D).al(k), Color.White.al(0.38f * k), Color.White)
        }
    }
}

// ---------------------------------------------------------------- touch plumbing

/** A box that reports press / release. When [interactive] is false it only draws (used by the layout editor). */
@Composable
private fun TouchBox(
    modifier: Modifier,
    interactive: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
    content: @Composable BoxScope.(Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var down by remember { mutableStateOf(false) }
    val downCb by rememberUpdatedState(onDown)
    val upCb by rememberUpdatedState(onUp)
    val m = if (!interactive) modifier else modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown()
            down = true
            downCb()
            if (Settings.haptics.value) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            waitForUpOrCancellation()
            down = false
            upCb()
        }
    }
    Box(m, contentAlignment = Alignment.Center) { content(down) }
}

// ---------------------------------------------------------------- round face buttons (A / B)

@Composable
fun RoundButton(label: String, bit: Int, modifier: Modifier, interactive: Boolean) {
    val a = Settings.controlAlpha.value
    val style = Settings.buttonStyle.value
    TouchBox(modifier, interactive, { Engine.setKey(bit, true) }, { Engine.setKey(bit, false) }) { pressed ->
        val pal = palette(0, pressed, style, a)
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f * (if (pressed) 0.92f else 0.98f)
            val c = center
            if (style != 2) drawCircle(Color.Black.al(0.32f * a), r, c + Offset(0f, r * 0.07f))
            drawCircle(Brush.verticalGradient(listOf(pal.top, pal.bottom), startY = c.y - r, endY = c.y + r), r, c)
            drawCircle(pal.rim, r - 1.2.dp.toPx(), c, style = Stroke(width = 2.2.dp.toPx()))
            if (style != 2) {
                drawOval(
                    Brush.verticalGradient(listOf(Color.White.al(0.30f * a), Color.Transparent), startY = c.y - r * 0.92f, endY = c.y),
                    Offset(c.x - r * 0.68f, c.y - r * 0.9f), Size(r * 1.36f, r * 0.85f),
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(label, color = pal.label, fontWeight = FontWeight.ExtraBold, fontSize = (minOf(maxWidth, maxHeight).value * 0.42f).sp)
        }
    }
}

// ---------------------------------------------------------------- pills (L, R, Start, Select, Menu, FF)

@Composable
fun PillButton(
    modifier: Modifier,
    interactive: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
    cornerFraction: Float = 0.5f,
    active: Boolean = false,
    content: @Composable (Color, Float) -> Unit,
) {
    val a = Settings.controlAlpha.value
    val style = Settings.buttonStyle.value
    TouchBox(modifier, interactive, onDown, onUp) { pressed ->
        val pal = palette(2, pressed || active, style, a)
        Canvas(Modifier.fillMaxSize()) {
            val inset = if (pressed) 1.5.dp.toPx() else 0f
            val tl = Offset(inset, inset)
            val sz = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val cr = CornerRadius(sz.height * cornerFraction)
            if (style != 2) drawRoundRect(Color.Black.al(0.30f * a), tl + Offset(0f, 2.dp.toPx()), sz, cr)
            drawRoundRect(Brush.verticalGradient(listOf(pal.top, pal.bottom), startY = tl.y, endY = tl.y + sz.height), tl, sz, cr)
            drawRoundRect(pal.rim, tl + Offset(1.dp.toPx(), 1.dp.toPx()), Size(sz.width - 2.dp.toPx(), sz.height - 2.dp.toPx()), cr, style = Stroke(width = 1.6.dp.toPx()))
            if (style != 2) {
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.al(0.26f * a), Color.Transparent), startY = tl.y, endY = tl.y + sz.height * 0.55f),
                    tl + Offset(sz.height * 0.25f, 2.dp.toPx()), Size(sz.width - sz.height * 0.5f, sz.height * 0.42f), CornerRadius(sz.height * 0.2f),
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content(pal.label, maxHeight.value * 0.36f)
        }
    }
}

/** L / R / Start / Select: pills bound to a GBA key. */
@Composable
fun KeyPill(label: String, bit: Int, modifier: Modifier, interactive: Boolean, shoulder: Boolean = false) {
    PillButton(
        modifier, interactive, { Engine.setKey(bit, true) }, { Engine.setKey(bit, false) },
        cornerFraction = if (shoulder) 0.38f else 0.5f,
    ) { c, fs -> Text(label, color = c, fontWeight = FontWeight.ExtraBold, fontSize = fs.sp, letterSpacing = if (shoulder) 1.sp else 0.6.sp) }
}

@Composable
fun MenuPill(modifier: Modifier, interactive: Boolean, onOpen: () -> Unit) {
    PillButton(modifier, interactive, {}, onOpen) { c, fs ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Menu, null, tint = c, modifier = Modifier.size((fs * 1.5f).dp))
            Text("  Menu", color = c, fontWeight = FontWeight.Bold, fontSize = fs.sp)
        }
    }
}

@Composable
fun FfPill(modifier: Modifier, interactive: Boolean) {
    val on = Engine.speedUi > 1
    PillButton(
        modifier, interactive,
        onDown = { if (Settings.ffHold.value) Engine.setSpeed(Settings.ffSpeed.value) },
        onUp = { if (Settings.ffHold.value) Engine.setSpeed(1) else Engine.toggleFf() },
        active = on,
    ) { c, fs ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.FastForward, null, tint = c, modifier = Modifier.size((fs * 1.5f).dp))
            Text(" ${if (on) Engine.speedUi else Settings.ffSpeed.value}x", color = c, fontWeight = FontWeight.Bold, fontSize = fs.sp)
        }
    }
}

// ---------------------------------------------------------------- D-pad

@Composable
fun DPadView(modifier: Modifier, interactive: Boolean) {
    val haptic = LocalHapticFeedback.current
    var dirs by remember { mutableIntStateOf(0) }
    val a = Settings.controlAlpha.value
    val style = Settings.buttonStyle.value
    val m = if (!interactive) modifier else modifier.pointerInput(Unit) {
        fun compute(p: Offset): Int {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val dx = p.x - cx
            val dy = p.y - cy
            if (abs(dx) < this.size.width * 0.09f && abs(dy) < this.size.height * 0.09f) return 0
            var r = 0
            if (abs(dx) > abs(dy) * 0.5f) r = r or (if (dx > 0) 1 else 2)   // right / left
            if (abs(dy) > abs(dx) * 0.5f) r = r or (if (dy > 0) 8 else 4)   // down / up
            return r
        }
        awaitEachGesture {
            val first = awaitFirstDown()
            var last = compute(first.position)
            dirs = last; Engine.setDirs(last)
            if (Settings.haptics.value) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull() ?: break
                if (!ch.pressed) break
                val d = compute(ch.position)
                if (d != last) {
                    last = d; dirs = d; Engine.setDirs(d)
                    if (Settings.haptics.value) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                ch.consume()
            }
            dirs = 0; Engine.setDirs(0)
        }
    }
    Canvas(m) {
        val t = this.size.minDimension / 3f
        val r = CornerRadius(t * 0.34f)
        val base = palette(1, false, style, a)
        val hot = palette(1, true, style, a)
        fun armBrush(pressed: Boolean, y0: Float, y1: Float): Brush {
            val p = if (pressed) hot else base
            return Brush.verticalGradient(listOf(p.top, p.bottom), startY = y0, endY = y1)
        }
        fun arm(x: Float, y: Float, bit: Int) {
            val pressed = dirs and bit != 0
            val p = if (pressed) hot else base
            drawRoundRect(armBrush(pressed, y, y + t), Offset(x, y), Size(t, t), r)
            drawRoundRect(p.rim, Offset(x + 1.dp.toPx(), y + 1.dp.toPx()), Size(t - 2.dp.toPx(), t - 2.dp.toPx()), r, style = Stroke(width = 1.6.dp.toPx()))
        }
        // drop shadow of the whole cross
        if (style != 2) {
            val sh = Color.Black.al(0.30f * a)
            val off = Offset(0f, 2.5.dp.toPx())
            drawRoundRect(sh, Offset(t, 0f) + off, Size(t, 3 * t), r)
            drawRoundRect(sh, Offset(0f, t) + off, Size(3 * t, t), r)
        }
        // centre block, then four arms
        drawRoundRect(armBrush(false, t, 2 * t), Offset(t, t), Size(t, t), CornerRadius(t * 0.2f))
        arm(2 * t, t, 1); arm(0f, t, 2); arm(t, 0f, 4); arm(t, 2 * t, 8)
        // arrows
        fun arrow(cx: Float, cy: Float, dx: Float, dy: Float, bit: Int) {
            val s = t * 0.22f
            val p = Path()
            if (dx != 0f) { p.moveTo(cx - dx * s, cy - s); p.lineTo(cx - dx * s, cy + s); p.lineTo(cx + dx * s, cy) }
            else { p.moveTo(cx - s, cy - dy * s); p.lineTo(cx + s, cy - dy * s); p.lineTo(cx, cy + dy * s) }
            p.close()
            drawPath(p, (if (dirs and bit != 0) hot else base).label.al(0.85f))
        }
        arrow(2.5f * t, 1.5f * t, 1f, 0f, 1); arrow(0.5f * t, 1.5f * t, -1f, 0f, 2)
        arrow(1.5f * t, 0.5f * t, 0f, -1f, 4); arrow(1.5f * t, 2.5f * t, 0f, 1f, 8)
        // centre dimple
        drawCircle(Color.Black.al(0.25f * a), t * 0.22f, Offset(1.5f * t, 1.5f * t))
    }
}
