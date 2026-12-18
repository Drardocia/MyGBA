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
import kotlin.math.hypot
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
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

/** style: 0 = Flat (MyBoy-like, default), 1 = Classic GBA, 2 = Outline. */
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
        else -> {            // Flat (MyBoy-like): one soft translucent grey for every control, lighter when pressed
            if (pressed) Pal(Color.White.al(0.62f * ap), Color(0xFFE6E6EE).al(0.52f * ap), Color.White.al(0.95f * ap), Color.White)
            else Pal(Color(0xFFD0D0D8).al(0.42f * a), Color(0xFFB4B4BE).al(0.34f * a), Color.White.al(0.60f * a), Color.White.al(0.55f + 0.45f * a))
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
            if (style == 1) drawCircle(Color.Black.al(0.32f * a), r, c + Offset(0f, r * 0.07f))
            if (style == 0) drawCircle(Color.Black.al(0.28f * a), r + 0.5.dp.toPx(), c, style = Stroke(width = 1.dp.toPx()))
            drawCircle(Brush.verticalGradient(listOf(pal.top, pal.bottom), startY = c.y - r, endY = c.y + r), r, c)
            drawCircle(pal.rim, r - 1.2.dp.toPx(), c, style = Stroke(width = 2.2.dp.toPx()))
            if (style == 1) {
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
            if (style == 1) drawRoundRect(Color.Black.al(0.30f * a), tl + Offset(0f, 2.dp.toPx()), sz, cr)
            if (style == 0) drawRoundRect(Color.Black.al(0.28f * a), tl - Offset(0.5.dp.toPx(), 0.5.dp.toPx()), Size(sz.width + 1.dp.toPx(), sz.height + 1.dp.toPx()), cr, style = Stroke(width = 1.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(pal.top, pal.bottom), startY = tl.y, endY = tl.y + sz.height), tl, sz, cr)
            drawRoundRect(pal.rim, tl + Offset(1.dp.toPx(), 1.dp.toPx()), Size(sz.width - 2.dp.toPx(), sz.height - 2.dp.toPx()), cr, style = Stroke(width = 1.6.dp.toPx()))
            if (style == 1) {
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

/** Icon only (no text). */
@Composable
fun MenuPill(modifier: Modifier, interactive: Boolean, onOpen: () -> Unit) {
    PillButton(modifier, interactive, {}, onOpen) { c, fs ->
        Icon(Icons.Filled.Menu, "Menu", tint = c, modifier = Modifier.size((fs * 1.8f).dp))
    }
}

// ---------------------------------------------------------------- D-pad

@Composable
fun DPadView(modifier: Modifier, interactive: Boolean) {
    val haptic = LocalHapticFeedback.current
    var dirs by remember { mutableIntStateOf(0) }
    val a = Settings.controlAlpha.value
    val style = Settings.buttonStyle.value
    // The whole box is the touch area (the cross is drawn a little smaller inside it), and the finger keeps
    // steering even when it slides past the edge, like a thumbstick: no need to lift, no dead gaps between arms.
    val touch = if (!interactive) modifier else modifier.pointerInput(Unit) {
        fun compute(p: Offset, prev: Int): Int {
            val dx = p.x - this.size.width / 2f
            val dy = p.y - this.size.height / 2f
            val half = minOf(this.size.width, this.size.height) / 2f
            val dead = half * (if (prev == 0) 0.16f else 0.10f)   // small centre where nothing is pressed
            if (hypot(dx, dy) < dead) return 0
            val ax = abs(dx)
            val ay = abs(dy)
            // A direction turns on when the finger leans enough that way, and needs less to stay on (no flicker on the borders).
            val onT = 0.42f
            val keepT = 0.30f
            var r = 0
            if (ax > ay * (if (prev and 3 != 0) keepT else onT)) r = r or (if (dx > 0) 1 else 2)    // right / left
            if (ay > ax * (if (prev and 12 != 0) keepT else onT)) r = r or (if (dy > 0) 8 else 4)   // down / up
            return r
        }
        awaitEachGesture {
            val first = awaitFirstDown()
            var last = compute(first.position, 0)
            dirs = last; Engine.setDirs(last)
            if (Settings.haptics.value) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            first.consume()
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == first.id } ?: break
                if (!ch.pressed) break
                val d = compute(ch.position, last)
                if (d != last) {
                    last = d; dirs = d; Engine.setDirs(d)
                    if (Settings.haptics.value) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                ch.consume()
            }
            dirs = 0; Engine.setDirs(0)
        }
    }
    Box(touch, contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize(0.84f)) {
        val t = this.size.minDimension / 3f
        val rad = CornerRadius(t * 0.32f)
        val base = palette(1, false, style, a)
        val hot = palette(1, true, style, a)
        // One cross-shaped piece (a union, so translucent fills don't double up where the arms meet).
        val plus = Path.combine(
            PathOperation.Union,
            Path().apply { addRoundRect(RoundRect(0f, t, 3 * t, 2 * t, rad)) },
            Path().apply { addRoundRect(RoundRect(t, 0f, 2 * t, 3 * t, rad)) },
        )
        if (style == 1) translate(0f, 2.5.dp.toPx()) { drawPath(plus, Color.Black.al(0.30f * a)) }
        if (style == 0) drawPath(plus, Color.Black.al(0.28f * a), style = Stroke(width = 3.dp.toPx()))
        drawPath(plus, Brush.verticalGradient(listOf(base.top, base.bottom), startY = 0f, endY = 3 * t))
        // pressed directions light up inside the cross
        clipPath(plus) {
            val hl = hot.top
            if (dirs and 1 != 0) drawRect(hl, Offset(1.5f * t, t), Size(1.5f * t, t))
            if (dirs and 2 != 0) drawRect(hl, Offset(0f, t), Size(1.5f * t, t))
            if (dirs and 4 != 0) drawRect(hl, Offset(t, 0f), Size(t, 1.5f * t))
            if (dirs and 8 != 0) drawRect(hl, Offset(t, 1.5f * t), Size(t, 1.5f * t))
        }
        drawPath(plus, base.rim, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))
        // centre ring + one chevron per direction
        drawCircle(base.rim.al(0.55f), t * 0.58f, Offset(1.5f * t, 1.5f * t), style = Stroke(width = 1.dp.toPx()))
        fun chevron(cx: Float, cy: Float, dx: Float, dy: Float, bit: Int) {
            val s = t * 0.2f
            val p = Path()
            if (dx != 0f) { p.moveTo(cx - dx * s * 0.5f, cy - s); p.lineTo(cx + dx * s * 0.5f, cy); p.lineTo(cx - dx * s * 0.5f, cy + s) }
            else { p.moveTo(cx - s, cy - dy * s * 0.5f); p.lineTo(cx, cy + dy * s * 0.5f); p.lineTo(cx + s, cy - dy * s * 0.5f) }
            drawPath(p, (if (dirs and bit != 0) hot else base).label.al(0.9f), style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        chevron(2.5f * t, 1.5f * t, 1f, 0f, 1); chevron(0.5f * t, 1.5f * t, -1f, 0f, 2)
        chevron(1.5f * t, 0.5f * t, 0f, -1f, 4); chevron(1.5f * t, 2.5f * t, 0f, 1f, 8)
    }
    }
}
