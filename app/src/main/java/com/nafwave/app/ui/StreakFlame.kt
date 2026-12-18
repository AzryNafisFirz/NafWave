package com.nafwave.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import kotlin.math.min
import kotlin.math.sin

private val FlameTop = Color(0xFFFF8A4C)
private val FlameBase = Color(0xFFE0B070)
private val FlameMid = Color(0xFFFFC76B)
private val FlameCore = Color(0xFFFFF1C9)

private class FlamePhase(
    val sway: State<Float>, val sway2: State<Float>, val flick: State<Float>, val glow: State<Float>, val rise: State<Float>
)

@Composable
private fun liveFlamePhase(): FlamePhase {
    val t = rememberInfiniteTransition(label = "flame")
    return FlamePhase(
        t.animateFloat(-1f, 1f, infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway"),
        t.animateFloat(-1f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway2"),
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(330, easing = LinearEasing), RepeatMode.Reverse), label = "flick"),
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow"),
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "rise")
    )
}

/** Bentuk api: ujung runcing yang bergoyang mengikuti [sway], dan sisi yang bergetar mengikuti [wobble]. */
private fun flamePath(w: Float, h: Float, sway: Float, wobble: Float): Path = Path().apply {
    val cx = w / 2f
    val tipX = cx + sway * w * .12f
    moveTo(tipX, 0f)
    cubicTo(cx + w * .30f + sway * w * .10f, h * .28f, w * .99f, h * .50f + wobble * h * .03f, w * .86f, h * .75f)
    cubicTo(w * .78f, h * .94f, cx + w * .22f, h, cx, h)
    cubicTo(cx - w * .22f, h, w * .22f, h * .94f, w * .14f, h * .75f)
    cubicTo(w * .01f, h * .50f - wobble * h * .03f, cx - w * .30f + sway * w * .10f, h * .28f, tipX, 0f)
    close()
}

/**
 * Api streak bergambar tiga lapis (luar, tengah, inti) yang bergoyang, berkedip, dan bernapas bersama cahayanya,
 * dengan percikan bara yang naik. Makin panjang streak, makin besar apinya dan makin banyak baranya.
 * Saat pertama tampil atau streak bertambah, api menyala dengan pantulan pegas. Tanpa streak, api padam dan diam.
 * [animate] = false menggambar api diam tanpa transisi tak berujung (hemat baterai).
 */
@Composable
internal fun StreakFlame(days: Int, animate: Boolean, height: Dp, modifier: Modifier = Modifier) {
    val lit = days > 0
    val live = animate && lit
    val power = .6f + .4f * (min(days, 30) / 30f)
    val embers = 3 + min(days / 7, 4)
    val ignite = remember { Animatable(0f) }
    LaunchedEffect(days) {
        ignite.snapTo(ignite.value.coerceAtMost(.78f))
        ignite.animateTo(1f, spring(dampingRatio = .42f, stiffness = 220f))
    }
    val phase = if (live) liveFlamePhase() else remember {
        FlamePhase(mutableStateOf(0f), mutableStateOf(0f), mutableStateOf(.5f), mutableStateOf(.5f), mutableStateOf(0f))
    }
    Box(modifier.size(height * .8f, height), Alignment.BottomCenter) {
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                val s = ignite.value * (.84f + .16f * power)
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(.5f, 1f)
            }
        ) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h * .64f)
            if (!lit) {
                drawPath(flamePath(w, h, 0f, 0f), Color.White.copy(alpha = .10f))
                scale(.55f, .55f, Offset(w / 2f, h)) { drawPath(flamePath(w, h, 0f, 0f), Color.White.copy(alpha = .08f)) }
                return@Canvas
            }
            val sway = phase.sway.value
            val flick = phase.flick.value
            val glowAlpha = (.16f + .14f * phase.glow.value) * power
            drawCircle(
                Brush.radialGradient(listOf(FlameBase.copy(alpha = glowAlpha), Color.Transparent), center, h * .95f),
                h * .95f, center
            )
            drawPath(flamePath(w, h, sway, flick), Brush.verticalGradient(listOf(FlameTop, FlameBase), startY = 0f, endY = h))
            scale(.70f, .70f, Offset(w / 2f, h)) {
                drawPath(flamePath(w, h, phase.sway2.value, 1f - flick), Brush.verticalGradient(listOf(FlameMid, FlameBase), startY = 0f, endY = h))
            }
            scale(.38f, .38f, Offset(w / 2f, h * .98f)) {
                drawPath(flamePath(w, h, sway * .6f, flick * .5f), FlameCore)
            }
            if (live) repeat(embers) { i ->
                val p = (phase.rise.value + i / embers.toFloat()) % 1f
                val x = w / 2f + sin(p * 8.7965f + i * 2.1f) * w * .30f
                val y = h * (.85f - 1.05f * p)
                val a = (1f - p) * min(1f, p * 7f) * .9f
                drawCircle(FlameMid.copy(alpha = a), w * .035f * (1f - .5f * p) + 1f, Offset(x, y))
            }
        }
    }
}
