package com.nafwave.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.nafwave.app.playback.Settings
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.cos
import kotlin.math.sin

val Green = Color(0xFF5CF2A6)
val Blue = Color(0xFF3DA9FF)
val Ink = Color(0xFF07090F)
val Snow = Color(0xFFF2F7FF)
val Muted = Color(0xFF93A0B5)

@Composable
fun NafWaveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Green, secondary = Blue, onPrimary = Ink,
            background = Ink, surface = Ink, onBackground = Snow, onSurface = Snow
        ),
        content = content
    )
}

/** Gradien kecil di pinggir layar yang terus bergerak. Fase dibaca hanya saat menggambar. */
@Composable
fun Modifier.livingEdges(): Modifier {
    if (!Settings.livingEdges) return drawBehind { drawRect(Ink) }
    val phase = rememberInfiniteTransition(label = "edge").animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "phase"
    )
    return drawBehind {
        drawRect(Ink)
        val p = phase.value
        val r = size.width * 0.65f
        fun glow(color: Color, center: Offset) =
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .28f), Color.Transparent), center, r), r, center)
        glow(Green, Offset(0f, size.height * (.25f + .18f * sin(p))))
        glow(Blue, Offset(size.width, size.height * (.65f + .18f * cos(p))))
        glow(Blue, Offset(size.width * (.5f + .4f * cos(p)), 0f))
    }
}

fun Modifier.liquidGlass(haze: HazeState, shape: Shape): Modifier = this
    .clip(shape)
    .hazeEffect(haze, HazeStyle(backgroundColor = Ink, blurRadius = 24.dp, tint = HazeTint(Color.White.copy(alpha = .08f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(.35f), Color.White.copy(.06f))), shape)
