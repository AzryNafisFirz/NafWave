package com.nafwave.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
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
val Lime = Color(0xFFE1FFA6)
val Violet = Color(0xFF8B5CFF)

/** Warna aksen pemutar; mengikuti rona sampul lagu yang sedang diputar (bawaan: [Lime]). */
val LocalAccent = compositionLocalOf { Lime }

/** Warna dengan rona yang sama seperti [accent] tetapi saturasi [s] dan kecerahan [v] (0..1). */
fun tone(accent: Color, s: Float, v: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], s, v)))
}

private fun hueShift(base: Color, degrees: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgb(), hsv)
    return Color(android.graphics.Color.HSVToColor(floatArrayOf((hsv[0] + degrees + 360f) % 360f, .7f, .9f)))
}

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

/**
 * Gradien hidup: 4 gumpalan cahaya bergerak jelas di seluruh layar. Kuas dibuat sekali dan fase hanya
 * dibaca saat menggambar, jadi tidak ada recomposition per frame (tetap ringan).
 */
@Composable
fun Modifier.livingEdges(background: Color = Ink, strength: Float = .5f, tint: Color? = null): Modifier {
    if (!Settings.livingEdges) return drawBehind { drawRect(background) }
    // Mode hemat: gumpalan cahaya diam, tanpa animasi per frame.
    if (Settings.saver) return drawBehind {
        drawRect(background)
        val r = size.width * .95f
        translate(size.width * .2f, size.height * .2f) {
            drawCircle(Brush.radialGradient(listOf((tint ?: Green).copy(alpha = strength), Color.Transparent), Offset.Zero, r), r, Offset.Zero)
        }
        translate(size.width * .85f, size.height * .75f) {
            drawCircle(Brush.radialGradient(listOf((tint?.let { hueShift(it, 26f) } ?: Blue).copy(alpha = strength), Color.Transparent), Offset.Zero, r), r, Offset.Zero)
        }
    }
    val phase = rememberInfiniteTransition(label = "edge").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(11000, easing = LinearEasing)), label = "phase"
    )
    return drawWithCache {
        val r = size.width * .95f
        fun brush(color: Color) =
            Brush.radialGradient(listOf(color.copy(alpha = strength), Color.Transparent), Offset.Zero, r)
        // Dengan [tint] semua gumpalan memakai rona yang sama (bergeser sedikit), bukan palet hijau-biru bawaan.
        val green = brush(if (tint != null) hueShift(tint, 0f) else Green)
        val blue = brush(if (tint != null) hueShift(tint, 26f) else Blue)
        val teal = brush(if (tint != null) hueShift(tint, -26f) else Color(0xFF2DE2E6))
        val violet = brush(if (tint != null) hueShift(tint, 13f) else Violet)
        onDrawBehind {
            drawRect(background)
            val p = phase.value
            fun glow(b: Brush, x: Float, y: Float) =
                translate(size.width * x, size.height * y) { drawCircle(b, r, Offset.Zero) }
            glow(green, .2f + .55f * cos(p), .22f + .3f * sin(p))
            glow(blue, .8f + .5f * sin(p), .6f + .32f * cos(p))
            glow(teal, .5f + .6f * sin(p + 2f), .95f + .2f * cos(p * 2f))
            glow(violet, .1f + .7f * cos(p + 4f), .55f + .35f * sin(p * 2f + 1f))
        }
    }
}

/** Efek tekan: mengecil dengan pegas lalu memantul kembali. Skala dibaca di layer, tanpa recomposition. */
fun Modifier.bounceClick(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .93f else 1f, spring(dampingRatio = .45f, stiffness = 600f), label = "bounce"
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}
