package app.freegba.ui

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.freegba.Engine
import app.freegba.Settings
import kotlin.math.abs

@Composable
fun PadButton(label: String, bit: Int, size: Dp, modifier: Modifier = Modifier, shape: Shape = CircleShape, width: Dp = size) {
    val haptic = LocalHapticFeedback.current
    var down by remember { mutableStateOf(false) }
    val a = Settings.controlAlpha.value
    Box(
        modifier.size(width, size).clip(shape)
            .background(Color.White.copy(alpha = if (down) (a + 0.3f).coerceAtMost(0.95f) else a * 0.55f))
            .pointerInput(bit) {
                awaitEachGesture {
                    awaitFirstDown()
                    down = true
                    Engine.setKey(bit, true)
                    if (Settings.haptics.value) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    waitForUpOrCancellation()
                    down = false
                    Engine.setKey(bit, false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.Black.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = (size.value * 0.38f).coerceIn(10f, 26f).sp)
    }
}

@Composable
fun DPad(size: Dp, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    var dirs by remember { mutableIntStateOf(0) }
    val a = Settings.controlAlpha.value
    Canvas(
        modifier.size(size).pointerInput(Unit) {
            fun compute(p: Offset): Int {
                val cx = this.size.width / 2f; val cy = this.size.height / 2f
                val dx = p.x - cx; val dy = p.y - cy
                if (abs(dx) < this.size.width * 0.1f && abs(dy) < this.size.height * 0.1f) return 0
                var m = 0
                if (abs(dx) > abs(dy) * 0.5f) m = m or (if (dx > 0) 1 else 2)   // right / left
                if (abs(dy) > abs(dx) * 0.5f) m = m or (if (dy > 0) 8 else 4)   // down / up
                return m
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
                    if (d != last) { last = d; dirs = d; Engine.setDirs(d) }
                    ch.consume()
                }
                dirs = 0; Engine.setDirs(0)
            }
        }
    ) {
        val t = this.size.minDimension / 3f
        val r = CornerRadius(t * 0.3f)
        val idle = Color.White.copy(alpha = a * 0.55f)
        val hot = Color.White.copy(alpha = (a + 0.3f).coerceAtMost(0.95f))
        fun arm(x: Float, y: Float, bit: Int) =
            drawRoundRect(if (dirs and bit != 0) hot else idle, Offset(x, y), Size(t, t), r)
        drawRoundRect(idle, Offset(t, t), Size(t, t), r)
        arm(2 * t, t, 1); arm(0f, t, 2); arm(t, 0f, 4); arm(t, 2 * t, 8)
    }
}

/** On-screen GBA controls: D-pad, A/B, L/R, Start/Select. Multi-touch safe (each control tracks its own pointer). */
@Composable
fun ControlsOverlay(modifier: Modifier = Modifier) {
    val s = Settings.controlScale.value
    val lefty = Settings.leftHanded.value
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val pad = (if (landscape) 130 else 150).dp * s
    val btn = 58.dp * s
    val shoulderW = 90.dp * s
    val shoulderH = 40.dp * s
    val dpadAlign = if (lefty) Alignment.CenterEnd else Alignment.CenterStart
    val abAlign = if (lefty) Alignment.CenterStart else Alignment.CenterEnd

    Box(modifier.padding(12.dp)) {
        PadButton("L", 9, shoulderH, Modifier.align(Alignment.TopStart), RoundedCornerShape(12.dp), shoulderW)
        PadButton("R", 8, shoulderH, Modifier.align(Alignment.TopEnd), RoundedCornerShape(12.dp), shoulderW)
        DPad(pad, Modifier.align(dpadAlign).padding(top = shoulderH))
        Box(Modifier.align(abAlign).padding(top = shoulderH).size(btn * 2.4f)) {
            PadButton("B", 1, btn, Modifier.align(Alignment.BottomStart))
            PadButton("A", 0, btn, Modifier.align(Alignment.TopEnd))
        }
        Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PadButton("SELECT", 2, 32.dp * s, shape = RoundedCornerShape(16.dp), width = 78.dp * s)
            PadButton("START", 3, 32.dp * s, shape = RoundedCornerShape(16.dp), width = 78.dp * s)
        }
    }
}
