package com.nafwave.app.ui

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

private val waveNames = listOf("Ombak", "Batang", "Ganda", "Komet", "Gelembung", "Detak", "DNA", "Titik", "Pelangi", "Kembang Api")
private const val TAU = 6.2831855f

private fun clock(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

/** Fase animasi 0..1000 detik. Hanya berjalan saat diputar, jadi diam = tanpa beban. */
@Composable
private fun wavePhase(playing: Boolean): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = 0L
        while (playing) withFrameNanos { now ->
            if (last != 0L) phase.floatValue = (phase.floatValue + (now - last) / 1e9f) % 1000f
            last = now
        }
    }
    return phase
}

/** Bar progres bergelombang: geser atau ketuk untuk pindah, ketuk nama gaya untuk ganti animasi. */
@Composable
fun WaveSeekBar(position: () -> Long, duration: Long, playing: Boolean, onSeek: (Long) -> Unit) {
    val accent = LocalAccent.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("wave", Context.MODE_PRIVATE) }
    var style by remember { mutableIntStateOf(prefs.getInt("style", 0)) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val length by rememberUpdatedState(duration)
    val seek by rememberUpdatedState(onSeek)
    val phase = wavePhase(playing)
    // Gelombang membesar saat diputar, merata halus saat jeda.
    val energy = animateFloatAsState(if (playing) 1f else .18f, spring(.6f, 120f), label = "energy")
    val thumb = animateFloatAsState(if (drag != null) 13f else 8f, spring(.45f, 520f), label = "thumb")
    val path = remember { Path() }
    fun fraction() = drag ?: if (length > 0) (position().toFloat() / length).coerceIn(0f, 1f) else 0f
    val shownSecond by remember {
        derivedStateOf { (drag?.let { (it * length).toLong() } ?: position()) / 1000 }
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(46.dp)
                .pointerInput(Unit) {
                    detectTapGestures { if (length > 0) seek((it.x / size.width * length).toLong()) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { drag?.let { seek((it * length).toLong()) }; drag = null },
                        onDragCancel = { drag = null }
                    ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
                }
        ) {
            val x = size.width * fraction()
            val t = phase.value
            val e = energy.value
            val empty = Color.White.copy(.18f)
            when {
                ThemePrefs.sliderStyle == "standard" -> flat(x, accent, empty, 6.dp.toPx())
                ThemePrefs.sliderStyle == "thin" -> flat(x, accent, empty, 2.dp.toPx())
                else -> when (style % waveNames.size) {
                1 -> bars(x, t, e, accent, empty)
                2 -> {
                    rest(x, empty)
                    wave(path, x, t * 1.3f + .5f, 9.dp.toPx() * e, 46.dp.toPx(), accent.copy(.4f), 3.dp.toPx())
                    wave(path, x, -t * 1.8f, 7.dp.toPx() * e, 30.dp.toPx(), accent, 3.dp.toPx())
                }
                3 -> comet(x, t, e, accent, empty)
                4 -> bubbles(x, t, e, accent, empty)
                5 -> pulse(path, x, t, e, accent, empty)
                6 -> helix(x, t, e, accent, empty)
                7 -> beads(x, t, e, accent, empty)
                8 -> rainbow(path, x, t, e, empty)
                9 -> sparks(x, t, e, accent, empty)
                else -> {
                    rest(x, empty)
                    wave(path, x, t * 1.6f, 6.dp.toPx() * e, 34.dp.toPx(), accent, 5.dp.toPx())
                }
                }
            }
            val r = (if (ThemePrefs.sliderStyle == "thin") thumb.value * .6f else thumb.value).dp.toPx()
            val beat = 1f + e * .25f * abs(sin(t * 4f))
            drawCircle(accent.copy(.22f), r * 1.8f * beat, Offset(x, center.y))
            drawCircle(Color.White, r, Offset(x, center.y))
            drawCircle(accent, r * .4f, Offset(x, center.y))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(clock(shownSecond * 1000), color = Muted, fontSize = 13.sp)
            if (ThemePrefs.sliderStyle == "wave") Text(
                waveNames[style % waveNames.size], color = accent, fontSize = 11.sp,
                modifier = Modifier.clip(CircleShape).background(accent.copy(.14f)).clickable {
                    style = (style + 1) % waveNames.size
                    prefs.edit().putInt("style", style).apply()
                }.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            Text(clock(duration), color = Muted, fontSize = 13.sp)
        }
    }
}

/** Garis progres bergelombang tipis untuk pemutar mini. */
@Composable
fun MiniWave(position: () -> Long, duration: () -> Long, playing: Boolean, color: Color, modifier: Modifier) {
    var at by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        do {
            val total = duration()
            at = if (total > 0) (position().toFloat() / total).coerceIn(0f, 1f) else 0f
            kotlinx.coroutines.delay(250)
        } while (true)
    }
    val phase = wavePhase(playing)
    val path = remember { Path() }
    Canvas(modifier.height(10.dp)) {
        val x = size.width * at
        rest(x, Color.White.copy(.16f))
        wave(path, x, phase.value * 1.6f, if (playing) 3.dp.toPx() else 0f, 22.dp.toPx(), color, 2.5.dp.toPx())
    }
}

/** Gaya Standar dan Tipis: jalur lurus tanpa animasi. */
private fun DrawScope.flat(x: Float, accent: Color, empty: Color, width: Float) {
    drawLine(empty, Offset(0f, center.y), Offset(size.width, center.y), width, StrokeCap.Round)
    drawLine(accent, Offset(0f, center.y), Offset(x, center.y), width, StrokeCap.Round)
}

private fun DrawScope.rest(x: Float, color: Color) =
    drawLine(color, Offset(x, center.y), Offset(size.width, center.y), 4.dp.toPx(), StrokeCap.Round)

private fun DrawScope.wave(path: Path, end: Float, t: Float, amp: Float, length: Float, color: Color, width: Float) {
    path.rewind()
    path.moveTo(0f, center.y)
    val step = 4.dp.toPx()
    var x = 0f
    while (x < end) {
        x = minOf(x + step, end)
        // Kedua ujung diredam supaya menyatu dengan tombol geser.
        val fade = (minOf(x, end - x) / (length * .6f)).coerceIn(0f, 1f)
        path.lineTo(x, center.y + sin((x / length - t) * TAU) * amp * fade)
    }
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round))
}

private fun DrawScope.bars(x: Float, t: Float, e: Float, accent: Color, empty: Color) {
    val gap = 6.dp.toPx()
    val w = 3.5.dp.toPx()
    val count = (size.width / gap).toInt()
    for (i in 0 until count) {
        val left = i * gap
        val shape = abs(sin(i * .71f) * sin(i * .23f + 1f))
        val move = 1f - e * .5f + e * .5f * abs(sin(t * 3f + i * .9f))
        val h = 5.dp.toPx() + shape * 34.dp.toPx() * move
        drawRoundRect(if (left <= x) accent else empty, Offset(left, center.y - h / 2), Size(w, h), CornerRadius(w / 2))
    }
}

private fun DrawScope.comet(x: Float, t: Float, e: Float, accent: Color, empty: Color) {
    rest(x, empty)
    drawLine(accent, Offset(0f, center.y), Offset(x, center.y), 4.dp.toPx(), StrokeCap.Round)
    for (i in 0 until 22) {
        val age = (t * .9f + i * .137f) % 1f
        val px = x - age * 90.dp.toPx()
        if (px < 0f) continue
        val py = center.y + sin(i * 2.4f + t * 2f) * age * 18.dp.toPx() * e
        drawCircle(accent.copy((1f - age) * e), (1f - age) * 3.5.dp.toPx() + 1f, Offset(px, py))
    }
}

private fun DrawScope.line(x: Float, color: Color) =
    drawLine(color, Offset(0f, center.y), Offset(x, center.y), 4.dp.toPx(), StrokeCap.Round)

/** Gelembung naik dari bagian yang sudah diputar. */
private fun DrawScope.bubbles(x: Float, t: Float, e: Float, accent: Color, empty: Color) {
    rest(x, empty)
    line(x, accent)
    for (i in 0 until 24) {
        val age = (t * .55f + i * .29f) % 1f
        val px = x * ((i * .618f) % 1f) + sin(age * TAU + i) * 3.dp.toPx()
        drawCircle(accent.copy((1f - age) * e), (1.5f + i % 3).dp.toPx(), Offset(px, center.y - age * 21.dp.toPx()))
    }
}

/** Garis denyut jantung yang berjalan. */
private fun DrawScope.pulse(path: Path, x: Float, t: Float, e: Float, accent: Color, empty: Color) {
    rest(x, empty)
    path.rewind()
    path.moveTo(0f, center.y)
    val step = 3.dp.toPx()
    val period = 70.dp.toPx()
    var px = 0f
    while (px < x) {
        px = minOf(px + step, x)
        val at = ((px / period - t * .9f) % 1f + 1f) % 1f
        val h = when {
            at < .40f -> 0f
            at < .48f -> -(at - .40f) / .08f
            at < .58f -> -1f + (at - .48f) / .10f * 1.7f
            at < .66f -> .7f - (at - .58f) / .08f * .7f
            else -> 0f
        }
        path.lineTo(px, center.y + h * 18.dp.toPx() * e)
    }
    drawPath(path, accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
}

/** Dua untai berpilin dengan anak tangga. */
private fun DrawScope.helix(x: Float, t: Float, e: Float, accent: Color, empty: Color) {
    rest(x, empty)
    val gap = 7.dp.toPx()
    var px = 0f
    var i = 0
    while (px <= x) {
        val a = i * .55f - t * 5f
        val dy = sin(a) * 13.dp.toPx() * e
        drawLine(accent.copy(.25f), Offset(px, center.y - dy), Offset(px, center.y + dy), 1.dp.toPx())
        drawCircle(accent, 2.5.dp.toPx(), Offset(px, center.y + dy))
        drawCircle(Color.White.copy(.7f), 2.dp.toPx(), Offset(px, center.y - dy))
        px += gap
        i++
    }
}

/** Deretan titik yang melompat bergiliran. */
private fun DrawScope.beads(x: Float, t: Float, e: Float, accent: Color, empty: Color) {
    val gap = 11.dp.toPx()
    for (i in 0..(size.width / gap).toInt()) {
        val px = i * gap
        val jump = maxOf(0f, sin(t * 5f - i * .5f))
        val played = px <= x
        val y = center.y - if (played) jump * 12.dp.toPx() * e else 0f
        drawCircle(if (played) accent else empty, (if (played) 3f + jump * e else 2.5f).dp.toPx(), Offset(px, y))
    }
}

/** Ombak warna-warni yang warnanya bergeser. */
private fun DrawScope.rainbow(path: Path, x: Float, t: Float, e: Float, empty: Color) {
    rest(x, empty)
    val colors = listOf(Color(0xFF5CF2A6), Color(0xFF4DD8FF), Color(0xFF8B5CFF), Color(0xFFD683AE))
    colors.forEachIndexed { i, color ->
        wave(path, x, t * (1f + i * .25f) + i * .22f, (10 - i * 1.5f).dp.toPx() * e, (60 - i * 8).dp.toPx(), color.copy(.85f), 2.5.dp.toPx())
    }
}

/** Percikan menyembur dari posisi putar. */
private fun DrawScope.sparks(x: Float, t: Float, e: Float, accent: Color, empty: Color) {
    rest(x, empty)
    line(x, accent)
    for (i in 0 until 18) {
        val age = (t * 1.2f + i * .173f) % 1f
        val dx = sin(i * 2.4f) * age * 34.dp.toPx()
        val dy = sin(i * 2.4f + 1.57f) * age * 22.dp.toPx()
        val color = if (i % 3 == 0) Color.White else accent
        drawLine(color.copy((1f - age) * e), Offset(x + dx * .7f, center.y + dy * .7f), Offset(x + dx, center.y + dy), 2.dp.toPx(), StrokeCap.Round)
    }
}
