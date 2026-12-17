package app.freegba.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp

val Violet = Color(0xFF8B7BFF)
val Teal = Color(0xFF37E6C7)
val Pink = Color(0xFFFF5C9A)
val Ink = Color(0xFF0B0919)
val Panel = Color(0xFF1A1633)
val PanelHi = Color(0xFF262050)
val TextMain = Color(0xFFEDEAFF)
val TextDim = Color(0xFFB9B2E6)

val AppBackground = Brush.verticalGradient(listOf(Color(0xFF1B1442), Color(0xFF0F0B26), Color(0xFF0B0919)))

@Composable
fun MyGbaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Violet, onPrimary = Color(0xFF12082E),
            secondary = Teal, onSecondary = Ink,
            tertiary = Pink,
            background = Ink, onBackground = TextMain,
            surface = Panel, onSurface = TextMain,
            surfaceVariant = PanelHi, onSurfaceVariant = TextDim,
            outline = Color(0xFF5A5290),
        ),
        content = content,
    )
}

/** The app logo: a little handheld on a violet tile. Same artwork as the launcher icon. */
@Composable
fun GbaLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 108f
        fun o(x: Float, y: Float) = Offset(x * k, y * k)
        fun sz(w: Float, h: Float) = Size(w * k, h * k)
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF8E63FF), Color(0xFF1B0B52)), start = Offset.Zero, end = Offset(this.size.width, this.size.height)),
            Offset.Zero, this.size, CornerRadius(26f * k),
        )
        drawRoundRect(Color.Black.copy(alpha = 0.25f), o(28f, 40f), sz(52f, 32f), CornerRadius(9f * k))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color.White, Color(0xFFD9D3FF)), startY = 38f * k, endY = 70f * k),
            o(28f, 38f), sz(52f, 32f), CornerRadius(9f * k),
        )
        drawRoundRect(Color(0xFF14092F), o(42f, 42f), sz(24f, 17f), CornerRadius(2.5f * k))
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF2B1C6B), Color(0xFF0F4A55)), start = o(43f, 43f), end = o(65f, 58f)),
            o(43.5f, 43.5f), sz(21f, 14f), CornerRadius(1.5f * k),
        )
        val tri = Path().apply { moveTo(51.5f * k, 46.5f * k); lineTo(51.5f * k, 54.5f * k); lineTo(58f * k, 50.5f * k); close() }
        drawPath(tri, Color.White)
        drawRoundRect(Color(0xFF5B4FA8), o(31f, 52.5f), sz(8f, 3f), CornerRadius(1f * k))
        drawRoundRect(Color(0xFF5B4FA8), o(33.5f, 50f), sz(3f, 8f), CornerRadius(1f * k))
        drawCircle(Pink, 2.7f * k, o(73f, 51f))
        drawCircle(Teal, 2.7f * k, o(69f, 57f))
    }
}
